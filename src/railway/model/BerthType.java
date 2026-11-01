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

    @Override
    public String toString() {
        return displayName + " (" + code + ")";
    }
}
