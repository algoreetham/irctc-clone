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
