package kz.receiptcheck.client;

import com.fasterxml.jackson.annotation.JsonClassDescription;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;

/**
 * Structured-output schema for Claude vision extraction of a Kaspi transfer receipt.
 * All fields are strings (parsed/normalised afterwards) to keep the JSON schema simple
 * and the extraction robust. Field descriptions guide the model.
 */
@JsonClassDescription("Fields extracted from a Kaspi peer-to-peer money transfer receipt image.")
public record TransferReceiptExtraction(
        @JsonPropertyDescription("true only if this is a genuine Kaspi transfer or payment receipt; "
                + "false for any unrelated document")
        boolean isTransferReceipt,

        @JsonPropertyDescription("The receipt number - the digits shown next to 'No квитанции' / "
                + "'№ квитанции'. Digits only, no spaces.")
        String checkNumber,

        @JsonPropertyDescription("The transferred amount in tenge as plain digits, e.g. '2850'. "
                + "Strip spaces and the tenge symbol.")
        String amount,

        @JsonPropertyDescription("The recipient's name, shown at the top of the receipt and next to "
                + "'Перевод клиенту'. Empty string if not present.")
        String recipientName,

        @JsonPropertyDescription("The sender's name, shown next to 'Отправитель'. Empty string if absent.")
        String senderName,

        @JsonPropertyDescription("The funding source shown next to 'Откуда', e.g. 'Kaspi Gold'. "
                + "Empty string if absent.")
        String source,

        @JsonPropertyDescription("The date and time shown next to 'Дата и время', in the exact format "
                + "dd.MM.yyyy HH:mm, e.g. '17.06.2026 10:21'. Empty string if absent.")
        String dateTime) {
}
