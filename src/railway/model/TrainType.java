package railway.model;

/**
 * Categorizes trains running on the Indian Railways network.
 * Supports specialized dynamic pricing, premium amenities, and speed profiles.
 */
public enum TrainType {
    VANDE_BHARAT("Vande Bharat Express", 1.4, "⚡"),
    RAJDHANI("Rajdhani Express", 1.3, "👑"),
    SHATABDI("Shatabdi Express", 1.25, "⚡"),
    MAIL_EXPRESS("Mail / Express", 1.0, "🚆");

    private final String displayName;
    private final double speedFactor;
    private final String badge;

    TrainType(String displayName, double speedFactor, String badge) {
        this.displayName = displayName;
        this.speedFactor = speedFactor;
        this.badge = badge;
    }

    public String getDisplayName() {
        return displayName;
    }

    public double getSpeedFactor() {
        return speedFactor;
    }

    public String getBadge() {
        return badge;
    }

    /**
     * Returns true if this train type primarily operates chair-car seating ({@code VANDE_BHARAT} or {@code SHATABDI}).
     */
    public boolean isChairCarService() {
        return this == VANDE_BHARAT || this == SHATABDI;
    }

    /**
     * Returns true if this train type is a flagship premium rail service ({@code VANDE_BHARAT}, {@code RAJDHANI}, or {@code SHATABDI}).
     */
    public boolean isPremiumService() {
        return this == VANDE_BHARAT || this == RAJDHANI || this == SHATABDI;
    }

    /**
     * Returns a concise fare tier label ({@code "Dynamic Premium"}, {@code "Superfast Premium"}, or {@code "Standard"}).
     */
    public String getFareTierLabel() {
        if (this == VANDE_BHARAT) {
            return "Dynamic Premium";
        }
        return isPremiumService() ? "Superfast Premium" : "Standard";
    }

    /**
     * Returns the estimated cruising speed in km/h derived from the 65 km/h baseline and {@link #getSpeedFactor()}.
     */
    public double getEstimatedSpeedKmh() {
        return Math.round(65.0 * speedFactor * 10.0) / 10.0;
    }

    /**
     * Estimates journey duration in minutes for a route of {@code distanceKm} based on a 65 km/h baseline scaled by {@link #getSpeedFactor()}.
     */
    public int estimateDurationMinutes(int distanceKm) {
        if (distanceKm <= 0) {
            return 0;
        }
        double effectiveKmh = 65.0 * speedFactor;
        return (int) Math.max(1, Math.round((distanceKm / effectiveKmh) * 60.0));
    }

    /**
     * Returns a formatted duration estimate (e.g., {@code "3h 55m"} or {@code "45m"}) for {@code distanceKm}.
     */
    public String formatEstimatedDuration(int distanceKm) {
        int mins = estimateDurationMinutes(distanceKm);
        if (mins <= 0) {
            return "0m";
        }
        int hours = mins / 60;
        int rem = mins % 60;
        return hours > 0 ? (hours + "h " + rem + "m") : (rem + "m");
    }

    /**
     * Parses a train type from its enum name or display label (case-insensitive, spaces or underscores accepted).
     *
     * @param text train type identifier or display label
     * @return matching TrainType, or null if blank or unrecognized
     */
    public static TrainType fromString(String text) {
        if (text == null || text.trim().isEmpty()) {
            return null;
        }
        String normalized = text.trim().toUpperCase().replace(' ', '_').replace('-', '_');
        for (TrainType tt : values()) {
            if (tt.name().equals(normalized) || tt.displayName.equalsIgnoreCase(text.trim())) {
                return tt;
            }
        }
        String lower = text.trim().toLowerCase();
        if (lower.contains("vande")) return VANDE_BHARAT;
        if (lower.contains("shatabdi")) return SHATABDI;
        if (lower.contains("rajdhani")) return RAJDHANI;
        if (lower.contains("mail") || lower.contains("express")) return MAIL_EXPRESS;
        return null;
    }

    @Override
    public String toString() {
        return badge + " " + displayName;
    }
}
