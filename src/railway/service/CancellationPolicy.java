package railway.service;

import railway.model.Booking;
import railway.model.TicketClass;

/**
 * Encapsulates Indian Railways standard passenger cancellation and refund rules.
 * Calculates refund amount and deduction based on journey class, time window, and quota.
 */
public class CancellationPolicy {
    public static final double CLERKAGE_CHARGE_WL = 60.0; // Flat clerkage charge for WL ticket cancellation

    public static class RefundResult {
        private final double originalFare;
        private final double cancellationFee;
        private final double refundAmount;
        private final String ruleApplied;

        public RefundResult(double originalFare, double cancellationFee, double refundAmount, String ruleApplied) {
            this.originalFare = originalFare;
            this.cancellationFee = cancellationFee;
            this.refundAmount = refundAmount;
            this.ruleApplied = ruleApplied;
        }

        public double getOriginalFare() {
            return originalFare;
        }

        public double getCancellationFee() {
            return cancellationFee;
        }

        public double getRefundAmount() {
            return refundAmount;
        }

        public String getRuleApplied() {
            return ruleApplied;
        }

        public boolean isRefundable() {
            return refundAmount > 0.0;
        }

        /**
         * Returns true when zero refund is granted (100% fare forfeited).
         */
        public boolean isFullForfeit() {
            return refundAmount <= 0.0;
        }

        /**
         * Returns the refundable portion as a percentage (0.0 to 100.0) of the original fare.
         */
        public double getRefundPercentage() {
            if (originalFare <= 0.0) {
                return 0.0;
            }
            return Math.round((refundAmount / originalFare) * 10000.0) / 100.0;
        }

        /**
         * Returns the cancellation fee deduction as a percentage (0.0 to 100.0) of the original fare.
         */
        public double getDeductionPercentage() {
            if (originalFare <= 0.0) {
                return 0.0;
            }
            return Math.round((cancellationFee / originalFare) * 10000.0) / 100.0;
        }

        /**
         * Returns true when a partial refund is granted (both refund and deduction are strictly positive).
         */
        public boolean isPartialRefund() {
            return refundAmount > 0.0 && cancellationFee > 0.0;
        }

        /**
         * Returns the net amount retained by the railway (original fare minus refunded amount).
         */
        public double getRetainedAmount() {
            return Math.round(Math.max(0.0, originalFare - refundAmount) * 100.0) / 100.0;
        }

        /**
         * Returns a concise formatted deduction summary (e.g., {@code "₹120.00 (24.0%)"}).
         */
        public String getEffectiveFeeLabel() {
            return String.format(java.util.Locale.ROOT, "₹%.2f (%.1f%%)", cancellationFee, getDeductionPercentage());
        }

        /**
         * Returns true when zero cancellation fee was deducted.
         */
        public boolean isZeroFee() {
            return cancellationFee <= 0.0;
        }

        /**
         * Returns a concise formatted refund summary (e.g., {@code "₹380.00 (76.0%)"}).
         */
        public String getRefundSummaryLabel() {
            return String.format(java.util.Locale.ROOT, "₹%.2f (%.1f%%)", refundAmount, getRefundPercentage());
        }

        @Override
        public String toString() {
            return String.format("Refund: ₹%.2f | Fee: ₹%.2f | Rule: %s", refundAmount, cancellationFee, ruleApplied);
        }
    }

    /**
     * Returns the standard IRCTC flat minimum cancellation charge per berth for a travel class.
     */
    public static double getMinimumFlatFeePerSeat(TicketClass ticketClass) {
        if (ticketClass == null) {
            return 60.0;
        }
        switch (ticketClass) {
            case FIRST_AC:
            case SECOND_AC:
            case AC:
            case THIRD_ECONOMY:
            case EXECUTIVE_CHAIR_CAR:
                return 240.0;
            case CHAIR_CAR:
                return 180.0;
            case SLEEPER:
                return 120.0;
            case GENERAL:
            default:
                return 60.0;
        }
    }

    /**
     * Returns the IRCTC cancellation time-window tier identifier for the given hours before departure.
     */
    public static String getTimeTierLabel(double hoursBeforeDeparture) {
        if (Double.isNaN(hoursBeforeDeparture) || hoursBeforeDeparture < 0) {
            throw new IllegalArgumentException("Hours before departure cannot be negative or NaN.");
        }
        if (hoursBeforeDeparture >= 48.0) {
            return "FLAT_CLERKAGE";
        }
        if (hoursBeforeDeparture >= 12.0) {
            return "TIER_25_PERCENT";
        }
        if (hoursBeforeDeparture >= 4.0) {
            return "TIER_50_PERCENT";
        }
        return "CHART_PREPARED_NO_REFUND";
    }

    /**
     * Returns true if the given hours before departure fall inside the chart-prepared (&lt; 4 hours) no-refund window.
     */
    public static boolean isChartPreparedWindow(double hoursBeforeDeparture) {
        if (Double.isNaN(hoursBeforeDeparture) || hoursBeforeDeparture < 0) {
            throw new IllegalArgumentException("Hours before departure cannot be negative or NaN.");
        }
        return hoursBeforeDeparture < 4.0;
    }

    /**
     * Convenience helper returning only the refundable percentage (0.0 to 100.0) for the given booking and window.
     */
    public static double calculateRefundPercent(Booking booking, double hoursBeforeDeparture) {
        return calculateRefund(booking, hoursBeforeDeparture).getRefundPercentage();
    }

    /**
     * Returns true if cancelling the booking at the given hours before departure yields a positive refund.
     */
    public static boolean isRefundableWindow(Booking booking, double hoursBeforeDeparture) {
        return calculateRefund(booking, hoursBeforeDeparture).isRefundable();
    }

    /**
     * Computes the total minimum flat cancellation charge for all seats in a booking
     * (WL clerkage for waitlisted tickets, full fare for confirmed Tatkal, or class flat minimum otherwise).
     */
    public static double getTotalMinimumFlatFee(Booking booking) {
        if (booking == null) {
            throw new IllegalArgumentException("Booking cannot be null.");
        }
        if (booking.isWaitingList()) {
            return Math.round(Math.min(booking.getFare(), CLERKAGE_CHARGE_WL * booking.getSeatCount()) * 100.0) / 100.0;
        }
        if (booking.isTatkal()) {
            return Math.round(booking.getFare() * 100.0) / 100.0;
        }
        double flat = getMinimumFlatFeePerSeat(booking.getTicketClass()) * booking.getSeatCount();
        return Math.round(Math.min(booking.getFare(), flat) * 100.0) / 100.0;
    }

    /**
     * Returns true when the flat minimum class/clerkage charge governs the cancellation deduction
     * rather than a higher percentage tier or full forfeit.
     */
    public static boolean isMinimumFlatFeeApplied(Booking booking, double hoursBeforeDeparture) {
        RefundResult res = calculateRefund(booking, hoursBeforeDeparture);
        if (booking.isTatkal() || (!booking.isWaitingList() && isChartPreparedWindow(hoursBeforeDeparture))) {
            return false;
        }
        return Math.abs(res.getCancellationFee() - getTotalMinimumFlatFee(booking)) < 0.01;
    }

    /**
     * Calculates refund assuming cancellation occurs >48 hours before scheduled departure.
     */
    public static RefundResult calculateRefund(Booking booking) {
        return calculateRefund(booking, 72.0); // Default to >48 hours
    }

    /**
     * Calculates refund considering hours before scheduled departure.
     */
    public static RefundResult calculateRefund(Booking booking, double hoursBeforeDeparture) {
        if (booking == null) {
            throw new IllegalArgumentException("Booking cannot be null.");
        }
        if (Double.isNaN(hoursBeforeDeparture) || hoursBeforeDeparture < 0) {
            throw new IllegalArgumentException("Hours before departure cannot be negative or NaN.");
        }

        double fare = booking.getFare();
        int seats = booking.getSeatCount();

        // 1. Waiting List Cancellation
        if (booking.isWaitingList()) {
            double fee = Math.round(Math.min(fare, CLERKAGE_CHARGE_WL * seats) * 100.0) / 100.0;
            double refund = Math.round(Math.max(0.0, fare - fee) * 100.0) / 100.0;
            return new RefundResult(fare, fee, refund, "Waiting List Flat Clerkage Deduction");
        }

        // 2. Confirmed Tatkal Ticket (No refund per IRCTC rules)
        if (booking.isTatkal()) {
            return new RefundResult(fare, fare, 0.0, "Confirmed Tatkal Ticket (Non-refundable)");
        }

        // 3. Flat Cancellation Minimums based on Class
        double flatPerSeat = getMinimumFlatFeePerSeat(booking.getTicketClass());
        double minFlatFee = flatPerSeat * seats;

        // 4. Time Window Deduction Tiers
        double fee;
        String rule;
        if (hoursBeforeDeparture >= 48.0) {
            fee = Math.min(fare, minFlatFee);
            rule = "More than 48 hrs before departure (Flat cancellation charge)";
        } else if (hoursBeforeDeparture >= 12.0) {
            double percentageFee = fare * 0.25;
            fee = Math.min(fare, Math.max(minFlatFee, percentageFee));
            rule = "Between 48 hrs and 12 hrs before departure (25% deduction)";
        } else if (hoursBeforeDeparture >= 4.0) {
            double percentageFee = fare * 0.50;
            fee = Math.min(fare, Math.max(minFlatFee, percentageFee));
            rule = "Between 12 hrs and 4 hrs before departure (50% deduction)";
        } else {
            fee = fare;
            rule = "Less than 4 hrs before departure / Chart Prepared (0% refund)";
        }

        double refund = Math.round(Math.max(0.0, fare - fee) * 100.0) / 100.0;
        fee = Math.round(fee * 100.0) / 100.0;

        return new RefundResult(fare, fee, refund, rule);
    }
}
