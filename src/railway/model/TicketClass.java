package railway.model;

/**
 * Represents demo ticket travel classes with distinct fare multipliers.
 */
public enum TicketClass {
    GENERAL("2S", "General (2S)", 1.0),
    SLEEPER("SL", "Sleeper (SL)", 1.5),
    AC("3A", "AC Tier (3A)", 2.5),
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
