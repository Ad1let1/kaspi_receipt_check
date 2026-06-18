package kz.receiptcheck.web;

import jakarta.validation.Valid;
import java.math.BigDecimal;
import kz.receiptcheck.config.AppValidationProperties;
import kz.receiptcheck.service.ReceiptVerificationService;
import kz.receiptcheck.service.VerifyReceiptCommand;
import kz.receiptcheck.web.dto.VerifyReceiptRequest;
import kz.receiptcheck.web.dto.VerifyReceiptResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Receipt verification endpoint. The same logical operation is exposed for both a multipart
 * upload (PDF as a part) and a JSON body (PDF by URL or base64). All requests require a
 * valid {@code X-API-Key} header (enforced by the security filter).
 */
@RestController
@RequestMapping("/api/v1/receipts")
public class ReceiptController {

    private static final Logger log = LoggerFactory.getLogger(ReceiptController.class);

    private final ReceiptVerificationService verificationService;
    private final ReceiptFileResolver fileResolver;
    private final AppValidationProperties defaults;

    public ReceiptController(ReceiptVerificationService verificationService,
                            ReceiptFileResolver fileResolver,
                            AppValidationProperties defaults) {
        this.verificationService = verificationService;
        this.fileResolver = fileResolver;
        this.defaults = defaults;
    }

    @PostMapping(path = "/verify", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public VerifyReceiptResponse verifyMultipart(
            @RequestPart("file") MultipartFile file,
            @RequestParam("userId") String userId,
            @RequestParam(value = "price", required = false) BigDecimal price,
            @RequestParam(value = "iin", required = false) String iin,
            @RequestParam(value = "sellerName", required = false) String sellerName,
            @RequestParam(value = "useBalance", required = false) Boolean useBalance,
            @RequestParam(value = "maxAgeDays", required = false) Integer maxAgeDays,
            @RequestParam(value = "maxOverpay", required = false) BigDecimal maxOverpay) {

        log.info("Verify (multipart) request for user {}", userId);
        byte[] pdf = fileResolver.fromMultipart(file);
        VerifyReceiptCommand command = buildCommand(
                pdf, userId, price, iin, sellerName, useBalance, maxAgeDays, maxOverpay);
        return verificationService.verify(command);
    }

    @PostMapping(path = "/verify", consumes = MediaType.APPLICATION_JSON_VALUE)
    public VerifyReceiptResponse verifyJson(@Valid @RequestBody VerifyReceiptRequest request) {
        log.info("Verify (json) request for user {}", request.userId());
        byte[] pdf = request.fileUrl() != null && !request.fileUrl().isBlank()
                ? fileResolver.fromUrl(request.fileUrl())
                : fileResolver.fromBase64(request.fileBase64());
        VerifyReceiptCommand command = buildCommand(
                pdf, request.userId(), request.price(), request.iin(), request.sellerName(),
                request.useBalance(), request.maxAgeDays(), request.maxOverpay());
        return verificationService.verify(command);
    }

    private VerifyReceiptCommand buildCommand(byte[] pdf, String userId, BigDecimal price, String iin,
                                              String sellerName, Boolean useBalance, Integer maxAgeDays,
                                              BigDecimal maxOverpay) {
        return new VerifyReceiptCommand(
                pdf,
                userId,
                price != null ? price : defaults.defaultPrice(),
                iin,
                sellerName,
                useBalance == null || useBalance, // recommended default: true
                maxAgeDays != null ? maxAgeDays : defaults.defaultMaxAgeDays(),
                maxOverpay);
    }
}
