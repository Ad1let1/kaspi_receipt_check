package kz.receiptcheck.web;

import jakarta.validation.ConstraintViolationException;
import java.util.List;
import kz.receiptcheck.exception.FileTooLargeException;
import kz.receiptcheck.exception.InvalidFileException;
import kz.receiptcheck.exception.PdfDownloadException;
import kz.receiptcheck.service.DuplicateReceiptException;
import kz.receiptcheck.web.dto.ErrorResponse;
import kz.receiptcheck.web.dto.VerificationStatus;
import kz.receiptcheck.web.dto.VerifyReceiptResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

/**
 * Maps protocol-level failures to HTTP error envelopes. Domain outcomes (unreadable PDF,
 * transient Kaspi error, not found, rejections) are returned as 200 by the service and do
 * not pass through here - the only domain case handled is the concurrent-duplicate race.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** A concurrent request registered the same receipt first; report it as a duplicate (200). */
    @ExceptionHandler(DuplicateReceiptException.class)
    public VerifyReceiptResponse handleDuplicate(DuplicateReceiptException ex) {
        return VerifyReceiptResponse.builder(VerificationStatus.DUPLICATE)
                .checkNumber(ex.getCheckNumber())
                .build();
    }

    @ExceptionHandler(InvalidFileException.class)
    public ResponseEntity<ErrorResponse> handleInvalidFile(InvalidFileException ex) {
        return error(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler({FileTooLargeException.class, MaxUploadSizeExceededException.class})
    public ResponseEntity<ErrorResponse> handleTooLarge(Exception ex) {
        return error(HttpStatus.PAYLOAD_TOO_LARGE, "File is too large.");
    }

    @ExceptionHandler(PdfDownloadException.class)
    public ResponseEntity<ErrorResponse> handleDownload(PdfDownloadException ex) {
        return error(HttpStatus.REQUEST_TIMEOUT, ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        List<String> details = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .toList();
        return ResponseEntity.badRequest()
                .body(ErrorResponse.of(HttpStatus.BAD_REQUEST.value(), "Validation failed.", details));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraint(ConstraintViolationException ex) {
        return error(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler({MissingServletRequestPartException.class,
            MissingServletRequestParameterException.class,
            HttpMessageNotReadableException.class})
    public ResponseEntity<ErrorResponse> handleBadRequest(Exception ex) {
        return error(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex) {
        log.error("Unexpected error handling request", ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error.");
    }

    private ResponseEntity<ErrorResponse> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(ErrorResponse.of(status.value(), message));
    }
}
