package kz.receiptcheck.web;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Base64;
import kz.receiptcheck.config.AppValidationProperties;
import kz.receiptcheck.exception.FileTooLargeException;
import kz.receiptcheck.exception.InvalidFileException;
import kz.receiptcheck.exception.PdfDownloadException;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * Turns any of the supported PDF sources (multipart upload, URL, base64) into validated
 * PDF bytes. Enforces the size limit and a {@code %PDF} magic-number check.
 */
@Component
public class ReceiptFileResolver {

    private static final byte[] PDF_MAGIC = {0x25, 0x50, 0x44, 0x46}; // %PDF

    private final AppValidationProperties properties;
    private final HttpClient httpClient;

    public ReceiptFileResolver(AppValidationProperties properties) {
        this.properties = properties;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.urlDownloadTimeout())
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    public byte[] fromMultipart(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidFileException("No file provided.");
        }
        try {
            return validate(file.getBytes());
        } catch (IOException ex) {
            throw new InvalidFileException("Could not read uploaded file.");
        }
    }

    public byte[] fromBase64(String base64) {
        try {
            String payload = stripDataUrlPrefix(base64);
            return validate(Base64.getDecoder().decode(payload));
        } catch (IllegalArgumentException ex) {
            throw new InvalidFileException("Invalid base64 file content.");
        }
    }

    public byte[] fromUrl(String url) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException ex) {
            throw new InvalidFileException("Invalid file URL.");
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw new InvalidFileException("Only HTTPS URLs are allowed for file download.");
        }
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(properties.urlDownloadTimeout())
                .GET()
                .build();
        try {
            HttpResponse<byte[]> response =
                    httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new PdfDownloadException(
                        "Failed to download PDF, status " + response.statusCode());
            }
            return validate(response.body());
        } catch (IOException ex) {
            throw new PdfDownloadException("Timeout or error downloading PDF from URL.", ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new PdfDownloadException("Interrupted while downloading PDF.", ex);
        }
    }

    private byte[] validate(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new InvalidFileException("Empty file.");
        }
        if (bytes.length > properties.maxFileSizeBytes()) {
            throw new FileTooLargeException(
                    "File exceeds the maximum allowed size of " + properties.maxFileSizeBytes() + " bytes.");
        }
        if (!startsWithPdfMagic(bytes)) {
            throw new InvalidFileException("Invalid file type. Only PDF files are allowed.");
        }
        return bytes;
    }

    private boolean startsWithPdfMagic(byte[] bytes) {
        if (bytes.length < PDF_MAGIC.length) {
            return false;
        }
        for (int i = 0; i < PDF_MAGIC.length; i++) {
            if (bytes[i] != PDF_MAGIC[i]) {
                return false;
            }
        }
        return true;
    }

    private String stripDataUrlPrefix(String base64) {
        if (base64 == null) {
            throw new InvalidFileException("Missing base64 content.");
        }
        String trimmed = base64.trim();
        int comma = trimmed.indexOf(',');
        if (trimmed.startsWith("data:") && comma > 0) {
            return trimmed.substring(comma + 1);
        }
        return trimmed;
    }
}
