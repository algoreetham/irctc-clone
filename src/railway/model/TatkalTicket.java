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

        switch (ticketClass) {
            case FIRST_AC:
                this.tatkalSurcharge = TATKAL_1A_SURCHARGE * seatCount;
                break;
            case SECOND_AC:
                this.tatkalSurcharge = TATKAL_2A_SURCHARGE * seatCount;
                break;
            case EXECUTIVE_CHAIR_CAR:
                this.tatkalSurcharge = TATKAL_EC_SURCHARGE * seatCount;
                break;
            case AC:
                this.tatkalSurcharge = TATKAL_AC_SURCHARGE * seatCount;
                break;
            case THIRD_ECONOMY:
                this.tatkalSurcharge = TATKAL_3E_SURCHARGE * seatCount;
                break;
            case CHAIR_CAR:
                this.tatkalSurcharge = TATKAL_CC_SURCHARGE * seatCount;
                break;
            case SLEEPER:
                this.tatkalSurcharge = TATKAL_SL_SURCHARGE * seatCount;
                break;
            case GENERAL:
            default:
                this.tatkalSurcharge = TATKAL_GEN_SURCHARGE * seatCount;
                break;
        }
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

    @Override
    public void printSummary() {
        super.printSummary();
        System.out.printf("Quota: TATKAL | Tatkal Surcharge: ₹%.2f (No concessions applicable)%n", tatkalSurcharge);
    }
}
