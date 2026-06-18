package kz.receiptcheck.support;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

/**
 * Builds synthetic Kaspi-like receipt PDFs for parser tests. One variant embeds the
 * verification URL in the text layer, the other embeds it as a QR code image - exercising
 * both extraction strategies of {@link kz.receiptcheck.parser.PdfReceiptParser}.
 */
public final class TestPdfFactory {

    private TestPdfFactory() {
    }

    public static byte[] withTextUrl(String url, String amountLine) throws Exception {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(document, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 9);
                cs.newLineAtOffset(40, 720);
                cs.showText(amountLine);
                cs.newLineAtOffset(0, -20);
                cs.showText(url);
                cs.endText();
            }
            return toBytes(document);
        }
    }

    public static byte[] withQrCode(String url) throws Exception {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);
            BufferedImage qr = qrImage(url);
            PDImageXObject image = LosslessFactory.createFromImage(document, qr);
            try (PDPageContentStream cs = new PDPageContentStream(document, page)) {
                cs.drawImage(image, 40, 400, 300, 300);
            }
            return toBytes(document);
        }
    }

    /** A single-page, image-only PDF with a controllable producer - used for tamper-inspector tests. */
    public static byte[] imageOnlyWithProducer(String producer) throws Exception {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);
            BufferedImage img = qrImage("https://example.com/x");
            PDImageXObject image = LosslessFactory.createFromImage(document, img);
            try (PDPageContentStream cs = new PDPageContentStream(document, page)) {
                cs.drawImage(image, 40, 400, 300, 300);
            }
            document.getDocumentInformation().setProducer(producer);
            return toBytes(document);
        }
    }

    private static BufferedImage qrImage(String url) throws Exception {
        BitMatrix matrix = new QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, 400, 400);
        return MatrixToImageWriter.toBufferedImage(matrix);
    }

    private static byte[] toBytes(PDDocument document) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        document.save(out);
        return out.toByteArray();
    }
}
