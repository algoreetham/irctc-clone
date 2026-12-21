package railway.service;

import java.util.LinkedHashMap;
import java.util.Map;
import railway.model.Passenger;
import railway.model.Quota;
import railway.model.TicketClass;
import railway.model.Train;
import railway.model.TrainType;
import railway.model.VandeBharatTicket;

/**
 * Service providing transparent fare breakdowns across travel classes, quotas, and concessions.
 * Demonstrates business logic separation and financial rounding rules.
 */
public class FareCalculatorService {
    public static final double GST_RATE_AC = 0.05; // 5% GST on AC/Executive classes

    public static class FareBreakdown {
        private final double baseFare;
        private final double classMultiplier;
        private final double quotaSurcharge;
        private final double concessionDiscount;
        private final double cateringCharge;
        private final double gstAmount;
        private final double totalFare;

        public FareBreakdown(double baseFare, double classMultiplier, double quotaSurcharge,
                             double concessionDiscount, double cateringCharge, double gstAmount, double totalFare) {
            this.baseFare = baseFare;
            this.classMultiplier = classMultiplier;
            this.quotaSurcharge = quotaSurcharge;
            this.concessionDiscount = concessionDiscount;
            this.cateringCharge = cateringCharge;
            this.gstAmount = gstAmount;
            this.totalFare = totalFare;
        }

        public double getBaseFare() {
            return baseFare;
        }

        public double getClassMultiplier() {
            return classMultiplier;
        }

        public double getQuotaSurcharge() {
            return quotaSurcharge;
        }

        public double getConcessionDiscount() {
            return concessionDiscount;
        }

        public double getCateringCharge() {
            return cateringCharge;
        }

        public double getGstAmount() {
            return gstAmount;
        }

        public double getTotalFare() {
            return totalFare;
        }

        /**
         * Returns true if a passenger concession discount was applied to this fare.
         */
        public boolean hasConcessionDiscount() {
            return concessionDiscount > 0.0;
        }

        /**
         * Returns the net fare excluding GST and onboard catering.
         */
        public double getNetFareBeforeTaxAndCatering() {
            return Math.round(Math.max(0.0, totalFare - gstAmount - cateringCharge) * 100.0) / 100.0;
        }

        /**
         * Returns true if onboard catering charges (e.g. Vande Bharat meals) were included.
         */
        public boolean hasCateringCharge() {
            return cateringCharge > 0.0;
        }

        /**
         * Returns true if a quota surcharge (e.g. Tatkal / Premium Tatkal) was applied.
         */
        public boolean hasQuotaSurcharge() {
            return quotaSurcharge > 0.0;
        }

        /**
         * Returns true if GST tax was applied to this fare breakdown.
         */
        public boolean isTaxable() {
            return gstAmount > 0.0;
        }

        /**
         * Returns the combined GST and onboard catering charges included in the total fare.
         */
        public double getTaxAndCateringTotal() {
            return Math.round((gstAmount + cateringCharge) * 100.0) / 100.0;
        }

        /**
         * Returns the average per-seat fare for a booking of {@code seatCount} seats.
         */
        public double getPerSeatTotal(int seatCount) {
            if (seatCount <= 0) {
                throw new IllegalArgumentException("Seat count must be positive.");
            }
            return Math.round((totalFare / seatCount) * 100.0) / 100.0;
        }

        /**
         * Returns the effective GST rate percentage applied on the net pre-tax fare.
         */
        public double getEffectiveTaxRatePercent() {
            double netPreTax = getNetFareBeforeTaxAndCatering();
            if (gstAmount <= 0.0 || netPreTax <= 0.0) {
                return 0.0;
            }
            return Math.round((gstAmount / netPreTax) * 10000.0) / 100.0;
        }

        /**
         * Returns the concession discount percentage relative to gross base fare (e.g. 40.0 or 50.0).
         */
        public double getConcessionDiscountPercent() {
            double gross = getNetFareBeforeTaxAndCatering() + concessionDiscount - quotaSurcharge;
            if (concessionDiscount <= 0.0 || gross <= 0.0) {
                return 0.0;
            }
            return Math.round((concessionDiscount / gross) * 10000.0) / 100.0;
        }

        /**
         * Returns the gross base-class rail fare before quota surcharges, concessions, GST, or catering.
         */
        public double getBaseClassFare(int seatCount) {
            if (seatCount <= 0) {
                throw new IllegalArgumentException("Seat count must be positive.");
            }
            return Math.round(baseFare * classMultiplier * seatCount * 100.0) / 100.0;
        }

        /**
         * Returns the net surcharge-minus-concession adjustment (positive for net surcharge, negative for net discount).
         */
        public double getNetQuotaConcessionAdjustment() {
            return Math.round((quotaSurcharge - concessionDiscount) * 100.0) / 100.0;
        }

        @Override
        public String toString() {
            return String.format(
                    "Base: ₹%.2f | Mult: %.2fx | Surge: ₹%.2f | Discount: -₹%.2f | Catering: ₹%.2f | GST: ₹%.2f | Total: ₹%.2f",
                    baseFare, classMultiplier, quotaSurcharge, concessionDiscount, cateringCharge, gstAmount, totalFare);
        }
    }

    public FareBreakdown calculateFare(Train train, Passenger passenger, TicketClass ticketClass,
                                       Quota quota, int seatCount) {
        if (train == null || passenger == null || ticketClass == null || seatCount <= 0
                || Double.isNaN(train.getBaseFare())) {
            throw new IllegalArgumentException("Invalid arguments for fare calculation.");
        }

        double base = train.getBaseFare();
        double mult = ticketClass.getFareMultiplier();
        double grossPerSeat = base * mult;

        // Quota surcharge (e.g. Tatkal 30%, Premium Tatkal 50%)
        double quotaSurge = quota != null ? grossPerSeat * quota.getSurgeFactor() : 0.0;

        // Concession (only if quota allows)
        double discount = 0.0;
        if (quota == null || quota.isConcessionAllowed()) {
            double concessionFactor = passenger.getFareDiscountFactor();
            discount = grossPerSeat * (1.0 - concessionFactor);
        }

        double netPerSeat = grossPerSeat + quotaSurge - discount;

        // GST applied on AC classes
        double gstPerSeat = ticketClass.isAcClass() ? (netPerSeat * GST_RATE_AC) : 0.0;

        // Vande Bharat includes onboard catering charges per passenger
        double cateringPerSeat = (train.getTrainType() == TrainType.VANDE_BHARAT)
                ? VandeBharatTicket.getCateringCharges()
                : 0.0;

        double totalPerSeat = netPerSeat + gstPerSeat + cateringPerSeat;
        double grandTotal = Math.round(totalPerSeat * seatCount * 100.0) / 100.0;

        return new FareBreakdown(
                base,
                mult,
                Math.round(quotaSurge * seatCount * 100.0) / 100.0,
                Math.round(discount * seatCount * 100.0) / 100.0,
                Math.round(cateringPerSeat * seatCount * 100.0) / 100.0,
                Math.round(gstPerSeat * seatCount * 100.0) / 100.0,
                grandTotal);
    }

    /**
     * Convenience overload calculating the fare breakdown for a single passenger seat.
     */
    public FareBreakdown calculateSingleSeatFare(Train train, Passenger passenger, TicketClass ticketClass, Quota quota) {
        return calculateFare(train, passenger, ticketClass, quota, 1);
    }

    /**
     * Computes fare breakdowns across all applicable travel classes for the given train and quota.
     */
    public Map<TicketClass, FareBreakdown> calculateClassMatrix(Train train, Passenger passenger, Quota quota, int seatCount) {
        if (train == null || passenger == null || seatCount <= 0) {
            throw new IllegalArgumentException("Train, passenger, and positive seat count are required.");
        }
        TicketClass[] classes = train.getTrainType().isChairCarService()
                ? new TicketClass[]{TicketClass.CHAIR_CAR, TicketClass.EXECUTIVE_CHAIR_CAR, TicketClass.GENERAL}
                : new TicketClass[]{TicketClass.GENERAL, TicketClass.SLEEPER, TicketClass.THIRD_ECONOMY,
                        TicketClass.AC, TicketClass.SECOND_AC, TicketClass.FIRST_AC};
        Map<TicketClass, FareBreakdown> matrix = new LinkedHashMap<>();
        for (TicketClass tc : classes) {
            matrix.put(tc, calculateFare(train, passenger, tc, quota, seatCount));
        }
        return matrix;
    }

    /**
     * Returns the {@link TicketClass} with the lowest total fare from a computed class matrix,
     * or {@code null} if the matrix is null or empty.
     */
    public TicketClass getCheapestClass(Map<TicketClass, FareBreakdown> matrix) {
        if (matrix == null || matrix.isEmpty()) {
            return null;
        }
        TicketClass bestClass = null;
        double lowestFare = Double.MAX_VALUE;
        for (Map.Entry<TicketClass, FareBreakdown> entry : matrix.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null && entry.getValue().getTotalFare() < lowestFare) {
                lowestFare = entry.getValue().getTotalFare();
                bestClass = entry.getKey();
            }
        }
        return bestClass;
    }

    /**
     * Returns the {@link TicketClass} with the highest total fare from a computed class matrix,
     * or {@code null} if the matrix is null or empty.
     */
    public TicketClass getMostExpensiveClass(Map<TicketClass, FareBreakdown> matrix) {
        if (matrix == null || matrix.isEmpty()) {
            return null;
        }
        TicketClass topClass = null;
        double highestFare = -1.0;
        for (Map.Entry<TicketClass, FareBreakdown> entry : matrix.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null && entry.getValue().getTotalFare() > highestFare) {
                highestFare = entry.getValue().getTotalFare();
                topClass = entry.getKey();
            }
        }
        return topClass;
    }

    /**
     * Computes the net fare difference (standard General adult fare minus actual fare)
     * for the given passenger and quota. Positive values indicate savings; negative values
     * indicate a quota surcharge above standard General fare.
     */
    public double calculateSavingsVsStandard(Train train, Passenger passenger, TicketClass ticketClass,
                                             Quota quota, int seatCount) {
        if (train == null || passenger == null || ticketClass == null || seatCount <= 0) {
            throw new IllegalArgumentException("Invalid arguments for fare savings calculation.");
        }
        Passenger standardAdult = new Passenger("Standard Adult", 30);
        FareBreakdown standard = calculateFare(train, standardAdult, ticketClass, Quota.GENERAL, seatCount);
        FareBreakdown actual = calculateFare(train, passenger, ticketClass, quota, seatCount);
        return Math.round((standard.getTotalFare() - actual.getTotalFare()) * 100.0) / 100.0;
    }

    /**
     * Computes the fare delta required to upgrade/switch from {@code fromClass} to {@code toClass}
     * for the same train, passenger, quota, and seat count.
     */
    public double calculateClassUpgradeDelta(Train train, Passenger passenger, TicketClass fromClass,
                                             TicketClass toClass, Quota quota, int seatCount) {
        if (train == null || passenger == null || fromClass == null || toClass == null || seatCount <= 0) {
            throw new IllegalArgumentException("Invalid arguments for class upgrade calculation.");
        }
        FareBreakdown fromBd = calculateFare(train, passenger, fromClass, quota, seatCount);
        FareBreakdown toBd = calculateFare(train, passenger, toClass, quota, seatCount);
        return Math.round((toBd.getTotalFare() - fromBd.getTotalFare()) * 100.0) / 100.0;
    }
}
