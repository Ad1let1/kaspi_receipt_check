package kz.receiptcheck.parser;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.NotFoundException;
import com.google.zxing.Result;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import kz.receiptcheck.exception.ReceiptParseException;
import kz.receiptcheck.util.Amounts;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionURI;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Extracts the Kaspi verification path and check number from a receipt PDF.
 *
 * <p>Strategy, cheapest first:
 * <ol>
 *   <li>scan the PDF text layer for a {@code receipt.kaspi.kz} URL;</li>
 *   <li>scan link annotations for the same URL;</li>
 *   <li>render each page and decode the embedded QR code with ZXing.</li>
 * </ol>
 * Handles both URL formats Kaspi produces:
 * <ul>
 *   <li>old: {@code /web?extTranId=...&sale_date=...}</li>
 *   <li>new: {@code /web/fiscal?i=...&f=...&s=...&t=...}</li>
 * </ul>
 */
@Component
public class PdfReceiptParser {

    private static final Logger log = LoggerFactory.getLogger(PdfReceiptParser.class);

    private static final Pattern KASPI_URL = Pattern.compile(
            "https?://receipt\\.kaspi\\.kz(/\\S+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern EXT_TRAN_ID = Pattern.compile(
            "[?&]extTranId=([^&\\s]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern FISCAL_I = Pattern.compile(
            "[?&]i=([^&\\s]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern SALE_DATE = Pattern.compile(
            "[?&]sale_date=([^&\\s]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern TIMESTAMP_T = Pattern.compile(
            "[?&]t=([^&\\s]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern TEXT_CHECK_NUMBER = Pattern.compile(
            "№\\s*чека\\s+(\\S+)");
    private static final Pattern PDF_AMOUNT = Pattern.compile("([0-9][0-9.,\\s\\u00A0]*)\\s*₸");

    private static final float RENDER_DPI = 300f;

    public ParsedReceipt parse(byte[] pdfBytes) {
        if (pdfBytes == null || pdfBytes.length == 0) {
            throw new ReceiptParseException("Empty PDF content");
        }
        try (PDDocument document = Loader.loadPDF(pdfBytes)) {
            String text = extractText(document);
            String fullUrl = findUrlInText(text)
                    .or(() -> findUrlInAnnotations(document))
                    .or(() -> findUrlInQrCodes(document))
                    .orElseThrow(() -> new ReceiptParseException(
                            "Could not find a Kaspi verification URL in the PDF"));

            String kaspiPath = group(KASPI_URL, fullUrl)
                    .orElseThrow(() -> new ReceiptParseException("Could not extract path from Kaspi URL"));

            String checkNumber = findCheckNumberInText(text)
                    .or(() -> group(EXT_TRAN_ID, fullUrl).map(PdfReceiptParser::urlDecode))
                    .or(() -> group(FISCAL_I, fullUrl).map(PdfReceiptParser::urlDecode))
                    .orElse(kaspiPath);

            String rawDateTime = group(SALE_DATE, fullUrl)
                    .or(() -> group(TIMESTAMP_T, fullUrl))
                    .map(PdfReceiptParser::urlDecode)
                    .orElse(null);
            LocalDateTime saleDateTime = KaspiDateTimes.parseOrNull(rawDateTime);

            BigDecimal pdfAmount = extractPdfAmount(text);

            log.debug("Parsed receipt checkNumber={} path={}", checkNumber, kaspiPath);
            return new ParsedReceipt(checkNumber, kaspiPath, saleDateTime, pdfAmount);
        } catch (ReceiptParseException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new ReceiptParseException("Failed to read PDF document", ex);
        }
    }

    private String extractText(PDDocument document) throws IOException {
        return new PDFTextStripper().getText(document);
    }

    private Optional<String> findUrlInText(String text) {
        if (text == null) return Optional.empty();
        Matcher matcher = KASPI_URL.matcher(text);
        return matcher.find() ? Optional.of(matcher.group(0)) : Optional.empty();
    }

    private Optional<String> findUrlInAnnotations(PDDocument document) {
        try {
            for (var page : document.getPages()) {
                for (PDAnnotation annotation : page.getAnnotations()) {
                    if (annotation instanceof PDAnnotationLink link
                            && link.getAction() instanceof PDActionURI uri
                            && uri.getURI() != null) {
                        Matcher matcher = KASPI_URL.matcher(uri.getURI());
                        if (matcher.find()) {
                            return Optional.of(matcher.group(0));
                        }
                    }
                }
            }
        } catch (IOException ex) {
            log.debug("Failed reading PDF annotations: {}", ex.getMessage());
        }
        return Optional.empty();
    }

    private Optional<String> findUrlInQrCodes(PDDocument document) {
        PDFRenderer renderer = new PDFRenderer(document);
        Map<DecodeHintType, Object> hints = Map.of(
                DecodeHintType.TRY_HARDER, Boolean.TRUE,
                DecodeHintType.POSSIBLE_FORMATS, List.of(BarcodeFormat.QR_CODE));
        for (int page = 0; page < document.getNumberOfPages(); page++) {
            try {
                BufferedImage image = renderer.renderImageWithDPI(page, RENDER_DPI, ImageType.RGB);
                String decoded = decodeQr(image, hints);
                if (decoded != null) {
                    Matcher matcher = KASPI_URL.matcher(decoded);
                    if (matcher.find()) {
                        return Optional.of(matcher.group(0));
                    }
                }
            } catch (IOException ex) {
                log.debug("Failed rendering page {} for QR decode: {}", page, ex.getMessage());
            }
        }
        return Optional.empty();
    }

    private String decodeQr(BufferedImage image, Map<DecodeHintType, Object> hints) {
        var source = new BufferedImageLuminanceSource(image);
        var bitmap = new BinaryBitmap(new HybridBinarizer(source));
        try {
            Result result = new MultiFormatReader().decode(bitmap, hints);
            return result.getText();
        } catch (NotFoundException ex) {
            return null;
        }
    }

    private Optional<String> findCheckNumberInText(String text) {
        if (text == null) return Optional.empty();
        Matcher matcher = TEXT_CHECK_NUMBER.matcher(text);
        return matcher.find() ? Optional.of(matcher.group(1)) : Optional.empty();
    }

    private BigDecimal extractPdfAmount(String text) {
        if (text == null) return null;
        Matcher matcher = PDF_AMOUNT.matcher(text);
        BigDecimal last = null;
        while (matcher.find()) {
            BigDecimal amount = Amounts.normalize(matcher.group(1));
            if (amount != null) last = amount;
        }
        return last;
    }

    private static Optional<String> group(Pattern pattern, String input) {
        Matcher matcher = pattern.matcher(input);
        return matcher.find() ? Optional.of(matcher.group(1)) : Optional.empty();
    }

    private static String urlDecode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }
}
