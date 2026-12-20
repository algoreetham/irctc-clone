package railway.model;

/**
 * Represents a senior citizen passenger eligible for demo concessions.
 * Demonstrates inheritance, constructor chaining with super, and method overriding.
 */
public class SeniorPassenger extends Passenger {
    public static final int MIN_SENIOR_AGE = 60;
    public static final double SENIOR_DISCOUNT_PERCENT = 40.0; // 40% demo concession

    public SeniorPassenger(String name, int age) {
        super(name, age);
        if (!isEligibleAge(age)) {
            throw new IllegalArgumentException("Senior passenger age must be at least " + MIN_SENIOR_AGE + ".");
        }
    }

    /**
     * Returns true if the given age satisfies the minimum Senior Citizen threshold (60+).
     */
    public static boolean isEligibleAge(int age) {
        return age >= MIN_SENIOR_AGE && age <= 120;
    }

    @Override
    public double getFareDiscountFactor() {
        return (100.0 - SENIOR_DISCOUNT_PERCENT) / 100.0; // 0.60
    }

    /**
     * Calculates the rupee concession savings on a positive base fare, rounded to two decimal places.
     */
    public double calculateConcessionSavings(double baseFare) {
        if (Double.isNaN(baseFare) || baseFare < 0) {
            throw new IllegalArgumentException("Base fare cannot be negative.");
        }
        double discounted = calculateDiscountedFare(baseFare);
        return Math.round(Math.max(0.0, baseFare - discounted) * 100.0) / 100.0;
    }

    /**
     * Returns a concise label describing the statutory senior citizen concession percentage.
     */
    public String getConcessionRateLabel() {
        return String.format("%.0f%% Senior Concession", SENIOR_DISCOUNT_PERCENT);
    }

    /**
     * Returns the preferred priority berth type allocated to senior citizens when available.
     */
    public BerthType getPriorityBerthPreference() {
        return BerthType.LOWER;
    }

    /**
     * Returns a human-readable age bracket label ({@code "Super Senior (75+)"} or {@code "Senior (60–74)"}).
     */
    public String getAgeBandLabel() {
        return getAge() >= 75 ? "Super Senior (75+)" : "Senior (60–74)";
    }

    @Override
    public String getCategory() {
        return "Senior Citizen (40% concession)";
    }
}
