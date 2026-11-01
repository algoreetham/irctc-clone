package railway.model;

/**
 * Enumeration of Indian Railways travel quotas.
 * Represents reservation sub-quotas used to partition seat allocations and pricing rules.
 */
public enum Quota {
    GENERAL("GN", "General Quota", 0.0, true),
    TATKAL("TQ", "Tatkal Quota", 0.30, false),
    PREMIUM_TATKAL("PT", "Premium Tatkal Quota", 0.50, false),
    LADIES("LD", "Ladies Quota", 0.0, true),
    DIVYANGJAN("HP", "Divyangjan / Physically Challenged", 0.0, true),
    SENIOR_CITIZEN("SS", "Senior Citizen Lower Berth Quota", 0.0, true);

    private final String code;
    private final String displayName;
    private final double surgeFactor;
    private final boolean concessionAllowed;

    Quota(String code, String displayName, double surgeFactor, boolean concessionAllowed) {
        this.code = code;
        this.displayName = displayName;
        this.surgeFactor = surgeFactor;
        this.concessionAllowed = concessionAllowed;
    }

    public String getCode() {
        return code;
    }

    public String getDisplayName() {
        return displayName;
    }

    public double getSurgeFactor() {
        return surgeFactor;
    }

    public boolean isConcessionAllowed() {
        return concessionAllowed;
    }

    public static Quota fromString(String text) {
        if (text == null || text.trim().isEmpty()) {
            return GENERAL;
        }
        String clean = text.trim().toUpperCase();
        for (Quota q : values()) {
            if (q.name().equalsIgnoreCase(clean) || q.code.equalsIgnoreCase(clean)) {
                return q;
            }
        }
        return GENERAL;
    }

    @Override
    public String toString() {
        return displayName + " (" + code + ")";
    }
}
