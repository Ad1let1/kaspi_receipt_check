package kz.receiptcheck.web.dto;

/**
 * Outcome of a receipt verification. The {@code persisted} flag mirrors the
 * reference service's rule: only accepted, balance and duplicate outcomes
 * register the receipt; every other result leaves it re-submittable.
 */
public enum VerificationStatus {

    VALID("Чек валиден и добавлен в базу данных.", true),
    DUPLICATE("Чек уже обработан ранее.", true),
    BALANCE_TOPPED_UP("Баланс пополнен.", true),

    REJECTED_UNDERPAY("Сумма чека меньше требуемой.", false),
    REJECTED_OVERPAY("Сумма чека превышает допустимый предел.", false),
    REJECTED_TOO_OLD("Чек слишком старый.", false),
    REJECTED_IIN_MISMATCH("ИИН/БИН не совпадает.", false),
    REJECTED_SELLER_MISMATCH("Чек не принадлежит указанному продавцу.", false),
    REJECTED_AMOUNT_MISMATCH("Сумма чека не совпадает с данными из Kaspi.", false),
    REJECTED_RECIPIENT_MISMATCH("Получатель перевода не совпадает с вашим счётом.", false),
    REJECTED_TAMPER_SUSPECTED("Чек не прошёл проверку на подлинность.", false),

    RECEIPT_NOT_FOUND("Чек не найден в системе Kaspi.", false),
    UNREADABLE_PDF("Не удалось распознать чек.", false),
    TRANSIENT_KASPI_ERROR("Нет связи с Kaspi. Попробуйте позже.", false),
    TRANSIENT_EXTRACTION_ERROR("Не удалось обработать чек. Попробуйте позже.", false);

    private final String defaultMessage;
    private final boolean persisted;

    VerificationStatus(String defaultMessage, boolean persisted) {
        this.defaultMessage = defaultMessage;
        this.persisted = persisted;
    }

    public String defaultMessage() {
        return defaultMessage;
    }

    public boolean isPersisted() {
        return persisted;
    }
}
