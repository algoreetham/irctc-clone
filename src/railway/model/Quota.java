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

    /**
     * Returns true if this quota belongs to the Tatkal surge pricing family ({@code TATKAL} or {@code PREMIUM_TATKAL}).
     */
    public boolean isTatkalFamily() {
        return this == TATKAL || this == PREMIUM_TATKAL;
    }

    /**
     * Returns true when passengers under this quota receive lower-berth allocation priority.
     */
    public boolean hasLowerBerthPriority() {
        return this == SENIOR_CITIZEN || this == DIVYANGJAN || this == LADIES;
    }

    /**
     * Returns true if confirmed tickets booked under this quota are non-refundable per IRCTC rules.
     */
    public boolean isNonRefundableWhenConfirmed() {
        return isTatkalFamily();
    }

    /**
     * Returns the fare multiplier applied under this quota (e.g. 1.0 for General, 1.30 for Tatkal).
     */
    public double getSurgeMultiplier() {
        return 1.0 + surgeFactor;
    }

    /**
     * Returns the effective passenger discount factor allowed under this quota
     * (for example, {@code 0.60} for Senior Citizens under General, or {@code 1.0} under Tatkal).
     */
    public double getEffectiveFareFactor(Passenger passenger) {
        if (!concessionAllowed || passenger == null) {
            return 1.0;
        }
        return passenger.getFareDiscountFactor();
    }

    /**
     * Returns a concise policy summary describing confirmed ticket refundability for this quota.
     */
    public String getCancellationSummary() {
        return isNonRefundableWhenConfirmed()
                ? "Non-refundable when confirmed"
                : "Tiered IRCTC refund rules apply";
    }

    /**
     * Checks whether the given passenger satisfies the eligibility criteria for this quota.
     */
    public boolean isPassengerEligible(Passenger passenger) {
        if (passenger == null) {
            return false;
        }
        if (this == SENIOR_CITIZEN) {
            return passenger.isSeniorEligible();
        }
        if (this == DIVYANGJAN) {
            return passenger instanceof DivyangPassenger;
        }
        return true;
    }

    /**
     * Returns a compact badge label summarizing the quota short code and pricing or berth rule.
     */
    public String getBadgeLabel() {
        if (surgeFactor > 0.0) {
            int surgePct = (int) Math.round(surgeFactor * 100.0);
            return code + " · +" + surgePct + "% Surge";
        }
        return code + " · " + displayName;
    }

    /**
     * Returns the waiting-list prefix used for waitlisted bookings under this quota ({@code "TQWL"} or {@code "WL"}).
     */
    public String getWaitingListPrefix() {
        return isTatkalFamily() ? "TQWL" : "WL";
    }

    /**
     * Returns true if booking under this quota requires an official verification document (e.g., UDID for Divyangjan).
     */
    public boolean requiresVerificationDocument() {
        return this == DIVYANGJAN;
    }

    /**
     * Returns the standard statutory concession percentage associated with this quota (e.g., 50.0, 40.0, or 0.0).
     */
    public double getDefaultConcessionPercent() {
        if (this == DIVYANGJAN) {
            return 50.0;
        }
        if (this == SENIOR_CITIZEN) {
            return 40.0;
        }
        return 0.0;
    }

    /**
     * Parses a quota from its enum name, IRCTC short code (e.g., "GN", "TQ", "SS", "HP"), or UI alias ("SR_CITIZEN").
     */
    public static Quota fromString(String text) {
        if (text == null || text.trim().isEmpty()) {
            return GENERAL;
        }
        String clean = text.trim().toUpperCase().replace(' ', '_').replace('-', '_');
        if ("SR_CITIZEN".equals(clean) || "SENIOR".equals(clean)) {
            return SENIOR_CITIZEN;
        }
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
