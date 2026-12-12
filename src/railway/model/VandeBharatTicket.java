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
     * Returns the dynamic occupancy surge multiplier applied to this train's current load:
     * 1.25 (&gt;=80% full), 1.15 (&gt;=50% full), or 1.0 (below 50%).
     */
    public double getOccupancySurgeMultiplier() {
        double occupancyRatio = getTrain().getOccupancyRatio();
        if (occupancyRatio >= 0.80) {
            return 1.25; // 25% surge for high demand
        }
        if (occupancyRatio >= 0.50) {
            return 1.15; // 15% surge for moderate demand
        }
        return 1.0;
    }

    /**
     * Returns the total onboard catering charge across all seats in this ticket.
     */
    public double getTotalCateringCharges() {
        return CATERING_CHARGES * getSeatCount();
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
        double surgeMultiplier = getOccupancySurgeMultiplier();

        double farePerSeat = (base * surgeMultiplier * passenger.getFareDiscountFactor()) + CATERING_CHARGES;
        return Math.round(farePerSeat * seatCount * 100.0) / 100.0;
    }

    public static double getCateringCharges() {
        return CATERING_CHARGES;
    }
}
