package railway.model;

/**
 * Concrete Ticket implementation representing Vande Bharat & Premium Express trains.
 * Demonstrates:
 * - Inheritance & Polymorphism (CO-2, PrO-3)
 * - Dynamic Pricing Algorithm based on real-time train occupancy
 */
public class VandeBharatTicket extends Ticket {
    private static final double CATERING_CHARGES = 185.0; // Complimentary onboard tea & breakfast

    public VandeBharatTicket(String pnr, Passenger passenger, Train train, int seatCount, TicketClass ticketClass) {
        super(pnr, passenger, train, seatCount, ticketClass);
    }

    /**
     * Calculates fare with dynamic surge pricing:
     * - Base train fare * class multiplier * passenger concession
     * - Dynamic occupancy surge: +15% if >50% full, +25% if >80% full
     * - Included premium catering charge per passenger
     */
    @Override
    public double calculateFare() {
        Train train = getTrain();
        Passenger passenger = getPassenger();
        TicketClass ticketClass = getTicketClass();
        int seatCount = getSeatCount();

        double base = train.getBaseFare() * ticketClass.getFareMultiplier();

        // Calculate dynamic surge factor from current occupancy
        double occupancyRatio = 1.0 - ((double) train.getAvailableSeats() / train.getTotalSeats());
        double surgeMultiplier = 1.0;
        if (occupancyRatio >= 0.80) {
            surgeMultiplier = 1.25; // 25% surge for high demand
        } else if (occupancyRatio >= 0.50) {
            surgeMultiplier = 1.15; // 15% surge for moderate demand
        }

        double farePerSeat = (base * surgeMultiplier * passenger.getFareDiscountFactor()) + CATERING_CHARGES;
        return Math.round(farePerSeat * seatCount * 100.0) / 100.0;
    }

    public static double getCateringCharges() {
        return CATERING_CHARGES;
    }
}
