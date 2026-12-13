package railway.model;

/**
 * Represents the berth layout and seating positions in Indian Railways coaches.
 */
public enum BerthType {
    LOWER("LB", "Lower Berth"),
    MIDDLE("MB", "Middle Berth"),
    UPPER("UB", "Upper Berth"),
    SIDE_LOWER("SL", "Side Lower Berth"),
    SIDE_UPPER("SU", "Side Upper Berth"),
    WINDOW("WS", "Window Seat"),
    MIDDLE_SEAT("MS", "Middle Seat"),
    AISLE("AS", "Aisle Seat");

    private final String code;
    private final String displayName;

    BerthType(String code, String displayName) {
        this.code = code;
        this.displayName = displayName;
    }

    public String getCode() {
        return code;
    }

    public String getDisplayName() {
        return displayName;
    }

    /**
     * Returns true if this berth is a lower-level berth ({@code LB} or {@code SL}).
     */
    public boolean isLowerLevel() {
        return this == LOWER || this == SIDE_LOWER;
    }

    /**
     * Parses a berth type from either its enum constant name or IRCTC short code (e.g. "LB", "SL", "WS").
     *
     * @param text berth code or enum name
     * @return matching BerthType, or null if blank or unrecognized
     */
    public static BerthType fromString(String text) {
        if (text == null || text.trim().isEmpty()) {
            return null;
        }
        String clean = text.trim().toUpperCase();
        for (BerthType bt : values()) {
            if (bt.name().equalsIgnoreCase(clean) || bt.code.equalsIgnoreCase(clean)) {
                return bt;
            }
        }
        return null;
    }

    @Override
    public String toString() {
        return displayName + " (" + code + ")";
    }
}
