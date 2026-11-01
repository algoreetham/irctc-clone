package railway.model;

/**
 * Encapsulates coach, seat number, and berth type allocated to a passenger.
 */
public class AllocatedSeat {
    private final String coach;
    private final int seatNumber;
    private final BerthType berthType;

    public AllocatedSeat(String coach, int seatNumber, BerthType berthType) {
        if (coach == null || coach.trim().isEmpty()) {
            throw new IllegalArgumentException("Coach code cannot be blank.");
        }
        if (seatNumber <= 0) {
            throw new IllegalArgumentException("Seat number must be positive.");
        }
        this.coach = coach.trim().toUpperCase();
        this.seatNumber = seatNumber;
        this.berthType = (berthType != null) ? berthType : BerthType.LOWER;
    }

    public String getCoach() {
        return coach;
    }

    public int getSeatNumber() {
        return seatNumber;
    }

    public BerthType getBerthType() {
        return berthType;
    }

    public String getFormatted() {
        return coach + "-" + seatNumber + " (" + berthType.getCode() + ")";
    }

    @Override
    public String toString() {
        return getFormatted();
    }
}
