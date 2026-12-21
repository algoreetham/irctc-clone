package railway.model;

/**
 * Encapsulates passenger details with strict state validation.
 * Demonstrates encapsulation in OOP.
 */
public class Passenger {
    private String name;
    private int age;

    public Passenger(String name, int age) {
        setName(name);
        setAge(age);
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Passenger name cannot be blank.");
        }
        this.name = name.trim();
    }

    public int getAge() {
        return age;
    }

    public void setAge(int age) {
        if (age <= 0 || age > 120) {
            throw new IllegalArgumentException("Age must be between 1 and 120.");
        }
        this.age = age;
    }

    /**
     * Discount multiplier applied to base fare. Default is 1.0 (no concession).
     */
    public double getFareDiscountFactor() {
        return 1.0;
    }

    /**
     * Returns the concession discount percentage (0.0 to 100.0) applied to this passenger's fare.
     */
    public double getDiscountPercent() {
        return Math.round((1.0 - getFareDiscountFactor()) * 10000.0) / 100.0;
    }

    /**
     * Returns true if this passenger receives a concession below full fare.
     */
    public boolean hasConcession() {
        return getFareDiscountFactor() < 1.0;
    }

    /**
     * Returns true if the passenger is under 12 years old (child age bracket).
     */
    public boolean isChild() {
        return age < 12;
    }

    /**
     * Returns true if the passenger falls in the standard adult bracket (ages 12 to 59 inclusive).
     */
    public boolean isAdult() {
        return !isChild() && !isSeniorEligible();
    }

    /**
     * Applies this passenger's {@link #getFareDiscountFactor()} to a gross fare, rounded to 2 decimal places.
     *
     * @param grossFare gross fare in INR (must be non-negative and finite)
     * @return discounted fare rounded to 2 decimal places
     */
    public double calculateDiscountedFare(double grossFare) {
        if (Double.isNaN(grossFare) || Double.isInfinite(grossFare) || grossFare < 0.0) {
            throw new IllegalArgumentException("Gross fare must be a non-negative finite value.");
        }
        return Math.round(grossFare * getFareDiscountFactor() * 100.0) / 100.0;
    }

    public String getCategory() {
        return "Adult";
    }

    /**
     * Returns uppercase initials derived from the passenger's name (up to 2 characters, e.g., {@code "AR"}).
     */
    public String getInitials() {
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 0 || parts[0].isEmpty()) {
            return "";
        }
        if (parts.length == 1) {
            return parts[0].substring(0, 1).toUpperCase();
        }
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase();
    }

    /**
     * Returns a concise age-group classification label ("Child", "Senior Citizen", or "Adult").
     */
    public String getAgeGroupLabel() {
        if (isChild()) {
            return "Child";
        }
        if (isSeniorEligible()) {
            return "Senior Citizen";
        }
        return "Adult";
    }

    /**
     * Returns true if the passenger's age qualifies for Senior Citizen status (60+).
     */
    public boolean isSeniorEligible() {
        return age >= SeniorPassenger.MIN_SENIOR_AGE;
    }

    /**
     * Returns a formatted age and category label (e.g., {@code "32 yrs • Adult"}).
     */
    public String getFormattedAgeLabel() {
        return age + " yrs • " + getCategory();
    }

    @Override
    public String toString() {
        return name + " (" + age + " yrs, " + getCategory() + ")";
    }
}
