package railway.model;

/**
 * Represents the current lifecycle status of a booking.
 * Conforms to Alliance University Course Code E1CSA25306 specifications.
 */
public enum BookingStatus {
    CONFIRMED("Confirmed"),
    WAITING_LIST("Waiting List"),
    CANCELLED("Cancelled");

    private final String displayName;

    BookingStatus(String displayName) {
        this.displayName = displayName;
    }

    /**
     * Returns a user-friendly display label for this booking status.
     */
    public String getDisplayName() {
        return displayName;
    }

    /**
     * Returns true if this status represents a terminal lifecycle state ({@code CANCELLED}).
     */
    public boolean isTerminal() {
        return this == CANCELLED;
    }

    /**
     * Returns true if this status represents an active booking ({@code CONFIRMED} or {@code WAITING_LIST}).
     */
    public boolean isActiveState() {
        return this != CANCELLED;
    }

    /**
     * Returns true if this status allows a user-initiated cancellation transition.
     */
    public boolean isCancellable() {
        return isActiveState();
    }

    /**
     * Returns the UI badge CSS class corresponding to this booking lifecycle state.
     */
    public String getBadgeCssClass() {
        switch (this) {
            case CONFIRMED:
                return "available";
            case WAITING_LIST:
                return "waiting";
            case CANCELLED:
            default:
                return "cancelled";
        }
    }

    /**
     * Parses a booking status from its enum name, display label, or shorthand alias (e.g., "WL").
     *
     * @param text status name or alias
     * @return matching BookingStatus, or null if blank or unrecognized
     */
    public static BookingStatus fromString(String text) {
        if (text == null || text.trim().isEmpty()) {
            return null;
        }
        String normalized = text.trim().toUpperCase().replace(' ', '_').replace('-', '_');
        if ("WL".equals(normalized) || "WAITLIST".equals(normalized)) {
            return WAITING_LIST;
        }
        for (BookingStatus status : values()) {
            if (status.name().equals(normalized) || status.displayName.equalsIgnoreCase(text.trim())) {
                return status;
            }
        }
        return null;
    }
}
