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
     * Returns true if this position represents a Chair Car / sitting seat ({@code WS} or {@code AS}).
     */
    public boolean isWindowOrAisle() {
        return this == WINDOW || this == AISLE;
    }

    /**
     * Returns true if this position represents a sleeper/AC sleeping berth rather than a sitting seat.
     */
    public boolean isBerth() {
        return this == LOWER || this == MIDDLE || this == UPPER
                || this == SIDE_LOWER || this == SIDE_UPPER;
    }

    /**
     * Returns true if this position is an upper-level sleeping berth ({@code UB} or {@code SU}).
     */
    public boolean isUpperLevel() {
        return this == UPPER || this == SIDE_UPPER;
    }

    /**
     * Returns true if this position is a side berth along the coach aisle ({@code SL} or {@code SU}).
     */
    public boolean isSideBerth() {
        return this == SIDE_LOWER || this == SIDE_UPPER;
    }

    /**
     * Returns true if this position is a middle berth or middle chair-car seat ({@code MB} or {@code MS}).
     */
    public boolean isMiddlePosition() {
        return this == MIDDLE || this == MIDDLE_SEAT;
    }

    /**
     * Returns true if this position represents any sitting seat ({@code WS}, {@code MS}, or {@code AS}).
     */
    public boolean isSittingSeat() {
        return this == WINDOW || this == MIDDLE_SEAT || this == AISLE;
    }

    /**
     * Returns true if this position is a main compartment sleeping berth ({@code LB}, {@code MB}, or {@code UB}).
     */
    public boolean isMainBerth() {
        return this == LOWER || this == MIDDLE || this == UPPER;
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
