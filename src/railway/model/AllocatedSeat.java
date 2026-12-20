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

    /**
     * Returns a compact coach-and-seat identifier without the berth code (e.g. {@code "B1-12"}).
     */
    public String toCompactCode() {
        return coach + "-" + seatNumber;
    }

    /**
     * Returns true if this allocation is a sleeping berth rather than a chair-car seat.
     */
    public boolean isSleepingBerth() {
        return berthType.isBerth();
    }

    /**
     * Returns true if this allocation is a chair-car seat ({@code WS}, {@code MS}, or {@code AS}).
     */
    public boolean isChairCarSeat() {
        return !isSleepingBerth();
    }

    /**
     * Returns true if this allocation is a middle berth or middle chair-car seat ({@code MB} or {@code MS}).
     */
    public boolean isMiddlePosition() {
        return berthType == BerthType.MIDDLE || berthType == BerthType.MIDDLE_SEAT;
    }

    /**
     * Returns true if this allocation is a lower-level or window seat (LB, SL, or WS).
     */
    public boolean isPreferredLowerOrWindow() {
        return berthType == BerthType.LOWER
                || berthType == BerthType.SIDE_LOWER
                || berthType == BerthType.WINDOW;
    }

    /**
     * Returns true if this allocation is a side berth ({@code SL} or {@code SU}).
     */
    public boolean isSideBerth() {
        return berthType == BerthType.SIDE_LOWER || berthType == BerthType.SIDE_UPPER;
    }

    /**
     * Returns true if this allocation is an upper-level berth ({@code UB} or {@code SU}).
     */
    public boolean isUpperBerth() {
        return berthType == BerthType.UPPER || berthType == BerthType.SIDE_UPPER;
    }

    /**
     * Returns true if this allocation is a main compartment sleeping berth ({@code LB}, {@code MB}, or {@code UB}).
     */
    public boolean isMainBerth() {
        return berthType == BerthType.LOWER
                || berthType == BerthType.MIDDLE
                || berthType == BerthType.UPPER;
    }

    /**
     * Returns true if this seat belongs to the specified coach code (case-insensitive).
     */
    public boolean matchesCoach(String coachCode) {
        if (coachCode == null || coachCode.trim().isEmpty()) {
            return false;
        }
        return this.coach.equalsIgnoreCase(coachCode.trim());
    }

    /**
     * Returns a new {@link AllocatedSeat} with the same coach and seat number but an updated {@link BerthType}.
     */
    public AllocatedSeat withBerthType(BerthType newBerthType) {
        return new AllocatedSeat(this.coach, this.seatNumber, newBerthType);
    }

    /**
     * Parses a formatted allocation string such as {@code "B1-12 (LB)"} or {@code "B1-12"}
     * into an {@link AllocatedSeat}, returning {@code null} for blank or malformed inputs.
     */
    public static AllocatedSeat parse(String formatted) {
        if (formatted == null || formatted.trim().isEmpty()) {
            return null;
        }
        String clean = formatted.trim();
        BerthType parsedBerth = BerthType.LOWER;
        int parenIdx = clean.indexOf('(');
        if (parenIdx >= 0) {
            int closeIdx = clean.indexOf(')', parenIdx + 1);
            if (closeIdx > parenIdx + 1) {
                BerthType bt = BerthType.fromString(clean.substring(parenIdx + 1, closeIdx));
                if (bt != null) {
                    parsedBerth = bt;
                }
            }
            clean = clean.substring(0, parenIdx).trim();
        }
        int dashIdx = clean.lastIndexOf('-');
        if (dashIdx <= 0 || dashIdx >= clean.length() - 1) {
            return null;
        }
        String coachPart = clean.substring(0, dashIdx).trim();
        String seatPart = clean.substring(dashIdx + 1).trim();
        if (coachPart.isEmpty()) {
            return null;
        }
        try {
            int seatNo = Integer.parseInt(seatPart);
            if (seatNo <= 0) {
                return null;
            }
            return new AllocatedSeat(coachPart, seatNo, parsedBerth);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof AllocatedSeat)) return false;
        AllocatedSeat other = (AllocatedSeat) obj;
        return seatNumber == other.seatNumber
                && coach.equals(other.coach)
                && berthType == other.berthType;
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hash(coach, seatNumber, berthType);
    }

    @Override
    public String toString() {
        return getFormatted();
    }
}
