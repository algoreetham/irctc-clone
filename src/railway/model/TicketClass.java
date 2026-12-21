package railway.model;

/**
 * Represents demo ticket travel classes with distinct fare multipliers.
 */
public enum TicketClass {
    GENERAL("2S", "General (2S)", 1.0),
    SLEEPER("SL", "Sleeper (SL)", 1.5),
    THIRD_ECONOMY("3E", "AC 3-Tier Economy (3E)", 2.2),
    AC("3A", "AC Tier (3A)", 2.5),
    SECOND_AC("2A", "AC 2-Tier (2A)", 3.4),
    FIRST_AC("1A", "First AC (1A)", 4.8),
    CHAIR_CAR("CC", "AC Chair Car (CC)", 1.8),
    EXECUTIVE_CHAIR_CAR("EC", "Executive Chair Car (EC)", 3.2);

    private final String shortCode;
    private final String displayName;
    private final double fareMultiplier;

    TicketClass(String shortCode, String displayName, double fareMultiplier) {
        this.shortCode = shortCode;
        this.displayName = displayName;
        this.fareMultiplier = fareMultiplier;
    }

    public String getShortCode() {
        return shortCode;
    }

    public String getDisplayName() {
        return displayName;
    }

    public double getFareMultiplier() {
        return fareMultiplier;
    }

    /**
     * Returns true if this travel class is an air-conditioned class (subject to 5% GST).
     */
    public boolean isAcClass() {
        return this == AC || this == SECOND_AC || this == FIRST_AC
                || this == THIRD_ECONOMY || this == CHAIR_CAR || this == EXECUTIVE_CHAIR_CAR;
    }

    /**
     * Returns true if this travel class is a sitting Chair Car service ({@code CC} or {@code EC}).
     */
    public boolean isChairCarClass() {
        return this == CHAIR_CAR || this == EXECUTIVE_CHAIR_CAR;
    }

    /**
     * Returns true if this travel class provides overnight sleeping berths ({@code SL}, {@code 3E}, {@code 3A}, {@code 2A}, or {@code 1A}).
     */
    public boolean isSleeperBerthClass() {
        return this == SLEEPER || this == THIRD_ECONOMY || this == AC
                || this == SECOND_AC || this == FIRST_AC;
    }

    /**
     * Returns the statutory GST percentage applied to this class (5.0% for AC classes, 0.0% for Non-AC).
     */
    public double getGstRatePercent() {
        return isAcClass() ? 5.0 : 0.0;
    }

    /**
     * Returns true if lower-berth priority rules apply to this travel class (overnight berth classes).
     */
    public boolean supportsLowerBerthPriority() {
        return isSleeperBerthClass();
    }

    /**
     * Returns true if this class is a premium/upper AC tier ({@code 1A}, {@code 2A}, or {@code EC}).
     */
    public boolean isUpperAcTier() {
        return this == FIRST_AC || this == SECOND_AC || this == EXECUTIVE_CHAIR_CAR;
    }

    /**
     * Returns true if this class is a budget/non-upper tier ({@code 2S}, {@code SL}, or {@code 3E}).
     */
    public boolean isBudgetClass() {
        return this == GENERAL || this == SLEEPER || this == THIRD_ECONOMY;
    }

    /**
     * Returns the fare multiplier relative to base fare formatted as e.g. {@code "2.5x"}.
     */
    public String getMultiplierLabel() {
        return String.format(java.util.Locale.ROOT, "%.1fx", fareMultiplier);
    }

    /**
     * Returns a compact code-prefixed label (e.g., {@code "[3A] AC Tier (3A)"}).
     */
    public String getFormattedCodeLabel() {
        return "[" + shortCode + "] " + displayName;
    }

    /**
     * Returns the standard Indian Railways LHB/ICF coach prefix letter for this travel class.
     */
    public String getCoachPrefix() {
        switch (this) {
            case FIRST_AC: return "H";
            case SECOND_AC: return "A";
            case AC: return "B";
            case THIRD_ECONOMY: return "M";
            case CHAIR_CAR: return "C";
            case EXECUTIVE_CHAIR_CAR: return "E";
            case SLEEPER: return "S";
            case GENERAL:
            default: return "D";
        }
    }

    /**
     * Resolves a travel class from an Indian Railways coach ID or prefix (e.g. {@code "B1"} -> {@code AC},
     * {@code "H1"} -> {@code FIRST_AC}, {@code "S4"} -> {@code SLEEPER}), defaulting to {@code GENERAL}.
     */
    public static TicketClass fromCoachPrefix(String coachId) {
        if (coachId == null || coachId.trim().isEmpty()) {
            return GENERAL;
        }
        String prefix = String.valueOf(Character.toUpperCase(coachId.trim().charAt(0)));
        for (TicketClass tc : values()) {
            if (tc.getCoachPrefix().equals(prefix)) {
                return tc;
            }
        }
        return GENERAL;
    }

    /**
     * Parses a travel class from either its enum constant name or IRCTC short code (e.g. "3A", "SL", "CC").
     *
     * @param text input class name or code
     * @return matching TicketClass, or null if unrecognized or blank
     */
    public static TicketClass fromString(String text) {
        if (text == null || text.trim().isEmpty()) {
            return null;
        }
        String clean = text.trim().toUpperCase();
        for (TicketClass tc : values()) {
            if (tc.name().equalsIgnoreCase(clean) || tc.shortCode.equalsIgnoreCase(clean)) {
                return tc;
            }
        }
        return null;
    }

    @Override
    public String toString() {
        return displayName;
    }
}
