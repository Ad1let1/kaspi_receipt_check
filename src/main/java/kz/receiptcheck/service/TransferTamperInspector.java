package kz.receiptcheck.service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.text.PDFTextStripper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Best-effort tamper heuristics for transfer-receipt PDFs. A genuine Kaspi transfer receipt is a
 * single-page, image-only document produced by Kaspi (its metadata names "Kaspi.kz"). Re-saving
 * through an image editor or PDF tool to alter an amount typically changes the producer, adds a
 * text layer, drops the image, or changes the page count. None of these is proof of fraud - this
 * raises suspicion for review, it does not authenticate.
 */
@Component
public class TransferTamperInspector {

    private static final Logger log = LoggerFactory.getLogger(TransferTamperInspector.class);

    /** A real Kaspi receipt's text layer is empty/tiny; more than this suggests re-generation. */
    private static final int TEXT_LAYER_SUSPICION_THRESHOLD = 40;

    public record TamperInspection(boolean suspicious, List<String> reasons) {
    }

    public TamperInspection inspect(byte[] pdfBytes) {
        List<String> reasons = new ArrayList<>();
        try (PDDocument document = Loader.loadPDF(pdfBytes)) {
            if (document.getNumberOfPages() != 1) {
                reasons.add("unexpected page count: " + document.getNumberOfPages());
            }

            String producer = nullToEmpty(document.getDocumentInformation().getProducer());
            String creator = nullToEmpty(document.getDocumentInformation().getCreator());
            String metadata = (producer + " " + creator).toLowerCase(Locale.ROOT);
            if (!metadata.isBlank() && !metadata.contains("kaspi")) {
                reasons.add("PDF producer/creator does not identify Kaspi: '" + producer + "' / '" + creator + "'");
            }

            if (!hasImage(document)) {
                reasons.add("no embedded image (genuine receipts are rendered as an image)");
            }

            String text = new PDFTextStripper().getText(document).trim();
            if (text.length() > TEXT_LAYER_SUSPICION_THRESHOLD) {
                reasons.add("unexpected text layer (" + text.length() + " chars) on an image receipt");
            }
        } catch (IOException ex) {
            log.warn("Tamper inspection could not read the PDF: {}", ex.getMessage());
            reasons.add("PDF could not be parsed for inspection");
        }
        return new TamperInspection(!reasons.isEmpty(), List.copyOf(reasons));
    }

    private boolean hasImage(PDDocument document) throws IOException {
        for (var page : document.getPages()) {
            PDResources resources = page.getResources();
            if (resources == null) {
                continue;
            }
            for (COSName name : resources.getXObjectNames()) {
                if (resources.isImageXObject(name)) {
                    return true;
                }
            }
        }
        return false;
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
