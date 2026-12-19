package railway.model;

/**
 * Concrete ticket for AC-tier classes (3A, Chair Car, Executive Chair Car).
 * Demonstrates inheritance, constructor overloading, and method overriding.
 */
public class ACTicket extends Ticket {

    public ACTicket(String pnr, Passenger passenger, Train train, int seatCount) {
        this(pnr, passenger, train, seatCount, TicketClass.AC);
    }

    public ACTicket(String pnr, Passenger passenger, Train train, int seatCount, TicketClass ticketClass) {
        super(pnr, passenger, train, seatCount, validateAcClass(ticketClass));
    }

    private static TicketClass validateAcClass(TicketClass ticketClass) {
        if (ticketClass == null || !ticketClass.isAcClass()) {
            throw new IllegalArgumentException("ACTicket supports AC classes (1A, 2A, 3A, 3E, CC, EC) only.");
        }
        return ticketClass;
    }

    /**
     * Returns true if this ticket represents a premium cabin class ({@code 1A}, {@code 2A}, or {@code EC}).
     */
    public boolean isPremiumAcClass() {
        TicketClass tc = getTicketClass();
        return tc == TicketClass.FIRST_AC || tc == TicketClass.SECOND_AC || tc == TicketClass.EXECUTIVE_CHAIR_CAR;
    }

    /**
     * Returns a concise display label combining AC class short code and tier category.
     */
    public String getClassTierLabel() {
        return getTicketClass().getShortCode() + (isPremiumAcClass() ? " Premium AC" : " Standard AC");
    }

    @Override
    public double calculateFare() {
        double base = getTrain().getBaseFare();
        double multiplier = getTicketClass().getFareMultiplier();
        double discount = getPassenger().getFareDiscountFactor();
        return Math.round(base * multiplier * discount * getSeatCount() * 100.0) / 100.0;
    }
}
