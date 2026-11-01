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

    @Override
    public String toString() {
        return badge + " " + displayName;
    }
}
