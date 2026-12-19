package railway.model;

/**
 * Concrete Ticket implementation representing an IRCTC Tatkal Quota reservation.
 * Demonstrates Abstraction and Dynamic Polymorphism (CO-1, CO-2).
 *
 * Official Indian Railways / IRCTC Tatkal Rules:
 * 1. Fixed Tatkal surcharge applied per berth:
 *    - Executive Chair Car (EC): +₹400 per passenger
 *    - AC Class (3A): +₹300 per passenger
 *    - AC Chair Car (CC): +₹225 per passenger
 *    - Sleeper Class (SL): +₹150 per passenger
 *    - General Class (2S): +₹50 per passenger
 * 2. No concessions (including Senior Citizen) are permitted under Tatkal quota.
 */
public class TatkalTicket extends Ticket {
    public static final double TATKAL_1A_SURCHARGE = 500.0;
    public static final double TATKAL_2A_SURCHARGE = 400.0;
    public static final double TATKAL_EC_SURCHARGE = 400.0;
    public static final double TATKAL_AC_SURCHARGE = 300.0;
    public static final double TATKAL_3E_SURCHARGE = 275.0;
    public static final double TATKAL_CC_SURCHARGE = 225.0;
    public static final double TATKAL_SL_SURCHARGE = 150.0;
    public static final double TATKAL_GEN_SURCHARGE = 50.0;

    private final double tatkalSurcharge;

    public TatkalTicket(String pnr, Passenger passenger, Train train, int seatCount, TicketClass ticketClass) {
        super(pnr, passenger, train, seatCount, ticketClass);
        this.tatkalSurcharge = getSurchargePerSeat(ticketClass) * seatCount;
    }

    /**
     * Returns the fixed per-seat IRCTC Tatkal surcharge for the given travel class.
     */
    public static double getSurchargePerSeat(TicketClass ticketClass) {
        if (ticketClass == null) {
            return TATKAL_GEN_SURCHARGE;
        }
        switch (ticketClass) {
            case FIRST_AC:
                return TATKAL_1A_SURCHARGE;
            case SECOND_AC:
                return TATKAL_2A_SURCHARGE;
            case EXECUTIVE_CHAIR_CAR:
                return TATKAL_EC_SURCHARGE;
            case AC:
                return TATKAL_AC_SURCHARGE;
            case THIRD_ECONOMY:
                return TATKAL_3E_SURCHARGE;
            case CHAIR_CAR:
                return TATKAL_CC_SURCHARGE;
            case SLEEPER:
                return TATKAL_SL_SURCHARGE;
            case GENERAL:
            default:
                return TATKAL_GEN_SURCHARGE;
        }
    }

    /**
     * Returns the fixed per-seat Tatkal surcharge applied to this ticket's travel class.
     */
    public double getSurchargePerSeat() {
        return getSurchargePerSeat(getTicketClass());
    }

    @Override
    public double calculateFare() {
        // IRCTC Tatkal Rule: Standard base fare without concessions + mandatory Tatkal surcharge
        double baseRate = getTrain().getBaseFare();
        double classMultiplier = getTicketClass().getFareMultiplier();
        double baseTotal = baseRate * classMultiplier * getSeatCount();
        return Math.round((baseTotal + tatkalSurcharge) * 100.0) / 100.0;
    }

    public double getTatkalSurcharge() {
        return tatkalSurcharge;
    }

    /**
     * Returns the pre-surcharge base fare portion across all seats in INR.
     */
    public double getBaseFareTotal() {
        return Math.round(getTrain().getBaseFare() * getTicketClass().getFareMultiplier() * getSeatCount() * 100.0) / 100.0;
    }

    /**
     * Returns the percentage of total fare contributed by the mandatory Tatkal surcharge.
     */
    public double getSurchargeSharePercent() {
        double total = calculateFare();
        if (total <= 0.0) {
            return 0.0;
        }
        return Math.round((tatkalSurcharge / total) * 10000.0) / 100.0;
    }

    @Override
    public void printSummary() {
        super.printSummary();
        System.out.printf("Quota: TATKAL | Tatkal Surcharge: ₹%.2f (No concessions applicable)%n", tatkalSurcharge);
    }
}
