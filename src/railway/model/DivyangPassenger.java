package railway.model;

/**
 * Concrete passenger class for Divyangjan (Physically Challenged) travelers.
 * Demonstrates:
 * - Inheritance & Polymorphism (CO-2, PrO-3)
 * - 50% statutory fare concession
 * - Certificate / ID card validation encapsulation
 */
public class DivyangPassenger extends Passenger {
    public static final double DIVYANG_DISCOUNT_FACTOR = 0.50; // 50% concession
    private final String disabilityCardNumber;

    public DivyangPassenger(String name, int age, String disabilityCardNumber) {
        super(name, age);
        if (disabilityCardNumber == null || disabilityCardNumber.trim().isEmpty()) {
            throw new IllegalArgumentException("Divyangjan certificate / UDID card number cannot be blank.");
        }
        this.disabilityCardNumber = disabilityCardNumber.trim().toUpperCase();
    }

    public String getDisabilityCardNumber() {
        return disabilityCardNumber;
    }

    /**
     * Returns a privacy-masked UDID / certificate number keeping only the trailing 4 characters visible.
     */
    public String getMaskedDisabilityCardNumber() {
        if (disabilityCardNumber.length() <= 4) {
            return disabilityCardNumber;
        }
        int maskedLen = disabilityCardNumber.length() - 4;
        return "*".repeat(maskedLen) + disabilityCardNumber.substring(maskedLen);
    }

    /**
     * Returns true if the given reservation quota permits the Divyangjan statutory concession.
     */
    public boolean isConcessionEligibleForQuota(Quota quota) {
        return quota == null || quota.isConcessionAllowed();
    }

    /**
     * Validates that a raw UDID / disability certificate string has at least 4 alphanumeric or hyphen characters.
     */
    public static boolean isValidUdidFormat(String cardNumber) {
        if (cardNumber == null) {
            return false;
        }
        String trimmed = cardNumber.trim();
        return trimmed.length() >= 4 && trimmed.matches("[A-Za-z0-9-]+");
    }

    /**
     * Returns a concise concession label with the masked UDID card number.
     */
    public String getConcessionSummaryLabel() {
        return "50% Divyangjan Concession (UDID: " + getMaskedDisabilityCardNumber() + ")";
    }

    /**
     * Returns the trailing 4 characters of the normalized UDID / disability card number.
     */
    public String getCardSuffix() {
        if (disabilityCardNumber.length() <= 4) {
            return disabilityCardNumber;
        }
        return disabilityCardNumber.substring(disabilityCardNumber.length() - 4);
    }

    /**
     * Calculates the monetary concession savings for a given gross fare before discount.
     */
    public double calculateConcessionSavings(double grossFare) {
        if (Double.isNaN(grossFare) || grossFare < 0) {
            throw new IllegalArgumentException("Gross fare cannot be negative or NaN.");
        }
        return Math.round(grossFare * (1.0 - DIVYANG_DISCOUNT_FACTOR) * 100.0) / 100.0;
    }

    /**
     * Calculates the effective discounted fare after applying the 50% Divyangjan statutory concession.
     */
    public double getEffectiveFare(double grossFare) {
        return calculateDiscountedFare(grossFare);
    }

    /**
     * Returns true when this Divyangjan passenger qualifies for priority lower-berth allocation under {@code quota}.
     */
    public boolean isEligibleForLowerBerthPriority(Quota quota) {
        return isConcessionEligibleForQuota(quota);
    }

    @Override
    public double getFareDiscountFactor() {
        return DIVYANG_DISCOUNT_FACTOR;
    }

    @Override
    public String getCategory() {
        return "Divyangjan (Concession)";
    }

    @Override
    public String toString() {
        return super.toString() + " [UDID: " + disabilityCardNumber + "]";
    }
}
