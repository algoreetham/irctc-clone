package railway.model;

/**
 * Abstract Ticket class defining common ticket attributes and the calculateFare contract.
 * Demonstrates Abstraction in OOP.
 */
public abstract class Ticket {
    private final String pnr;
    private final Passenger passenger;
    private final Train train;
    private final int seatCount;
    private final TicketClass ticketClass;

    protected Ticket(String pnr, Passenger passenger, Train train, int seatCount, TicketClass ticketClass) {
        if (pnr == null || pnr.trim().isEmpty()) {
            throw new IllegalArgumentException("PNR cannot be empty.");
        }
        if (passenger == null) {
            throw new IllegalArgumentException("Passenger cannot be null.");
        }
        if (train == null) {
            throw new IllegalArgumentException("Train cannot be null.");
        }
        if (seatCount <= 0) {
            throw new IllegalArgumentException("Seat count must be positive.");
        }
        if (ticketClass == null) {
            throw new IllegalArgumentException("Ticket class cannot be null.");
        }

        this.pnr = pnr.trim();
        this.passenger = passenger;
        this.train = train;
        this.seatCount = seatCount;
        this.ticketClass = ticketClass;
    }

    public String getPnr() {
        return pnr;
    }

    public Passenger getPassenger() {
        return passenger;
    }

    public Train getTrain() {
        return train;
    }

    public int getSeatCount() {
        return seatCount;
    }

    public TicketClass getTicketClass() {
        return ticketClass;
    }

    /**
     * Factory method creating the appropriate polymorphic {@link Ticket} subclass
     * based on quota, train type, and travel class.
     */
    public static Ticket createTicket(String pnr, Passenger passenger, Train train,
                                      int seatCount, TicketClass ticketClass, String quota) {
        return createTicket(pnr, passenger, train, seatCount, ticketClass, Quota.fromString(quota));
    }

    /**
     * Factory method creating the appropriate polymorphic {@link Ticket} subclass
     * based on {@link Quota}, {@link TrainType}, and {@link TicketClass}.
     */
    public static Ticket createTicket(String pnr, Passenger passenger, Train train,
                                      int seatCount, TicketClass ticketClass, Quota quota) {
        if (train == null) {
            throw new IllegalArgumentException("Train cannot be null.");
        }
        if (ticketClass == null) {
            throw new IllegalArgumentException("Ticket class cannot be null.");
        }
        Quota effectiveQuota = (quota != null) ? quota : Quota.GENERAL;
        if (effectiveQuota.isTatkalFamily()) {
            return new TatkalTicket(pnr, passenger, train, seatCount, ticketClass);
        }
        if (train.getTrainType() == TrainType.VANDE_BHARAT) {
            return new VandeBharatTicket(pnr, passenger, train, seatCount, ticketClass);
        }
        switch (ticketClass) {
            case SLEEPER:
                return new SleeperTicket(pnr, passenger, train, seatCount);
            case AC:
            case SECOND_AC:
            case FIRST_AC:
            case THIRD_ECONOMY:
            case CHAIR_CAR:
            case EXECUTIVE_CHAIR_CAR:
                return new ACTicket(pnr, passenger, train, seatCount, ticketClass);
            case GENERAL:
            default:
                return new GeneralTicket(pnr, passenger, train, seatCount);
        }
    }

    /**
     * Abstract method implemented by concrete ticket subclasses to calculate total fare.
     * Demonstrates Polymorphism and Abstraction.
     */
    public abstract double calculateFare();

    /**
     * Returns the rounded per-seat effective fare for this ticket.
     */
    public double getEffectiveUnitFare() {
        return Math.round((calculateFare() / seatCount) * 100.0) / 100.0;
    }

    /**
     * Returns true if this ticket is issued to a passenger eligible for a fare concession.
     */
    public boolean isConcessionTicket() {
        return passenger.hasConcession();
    }

    /**
     * Returns true when this ticket carries a mandatory Tatkal surcharge (i.e., is a {@link TatkalTicket}).
     */
    public boolean hasTatkalSurcharge() {
        return this instanceof TatkalTicket;
    }

    /**
     * Returns the gross undiscounted base fare across all seats before concessions or surcharges.
     */
    public double getBaseGrossFare() {
        return Math.round(train.getBaseFare() * ticketClass.getFareMultiplier() * seatCount * 100.0) / 100.0;
    }

    /**
     * Returns the concession discount amount saved compared to the gross base fare (0.0 if none).
     */
    public double getEffectiveDiscountAmount() {
        double gross = getBaseGrossFare();
        double net = calculateFare();
        return net < gross ? Math.round((gross - net) * 100.0) / 100.0 : 0.0;
    }

    /**
     * Returns true if this ticket covers more than one seat/passenger.
     */
    public boolean isMultiSeat() {
        return seatCount > 1;
    }

    public void printSummary() {
        System.out.println("PNR: " + pnr);
        System.out.println("Passenger: " + passenger.getName() + " (" + passenger.getCategory() + ")");
        System.out.println("Train: " + train.getName() + " (" + train.getNumber() + ")");
        System.out.println("Route: " + train.getSource() + " -> " + train.getDestination());
        System.out.println("Class: " + ticketClass.getDisplayName());
        System.out.println("Seats: " + seatCount);
        System.out.printf("Total Demo Fare: ₹%.2f%n", calculateFare());
    }
}
