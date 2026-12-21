package railway.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Models authentic Indian Railways LHB/ICF coach configurations, bay structures,
 * berth layouts, and reservation quota seat maps for every travel class (1A, 2A, 3A, 3E, SL, CC, EC, 2S).
 */
public class CoachLayout {

    public static class CoachSeat {
        private final int seatNumber;
        private final int bayNumber;
        private final String compartmentLabel;
        private final BerthType berthType;
        private final String quotaCode;
        private final boolean booked;

        public CoachSeat(int seatNumber, int bayNumber, String compartmentLabel,
                         BerthType berthType, String quotaCode, boolean booked) {
            this.seatNumber = seatNumber;
            this.bayNumber = bayNumber;
            this.compartmentLabel = compartmentLabel;
            this.berthType = berthType;
            this.quotaCode = quotaCode;
            this.booked = booked;
        }

        public int getSeatNumber() {
            return seatNumber;
        }

        public int getBayNumber() {
            return bayNumber;
        }

        public String getCompartmentLabel() {
            return compartmentLabel;
        }

        public BerthType getBerthType() {
            return berthType;
        }

        public String getQuotaCode() {
            return quotaCode;
        }

        public boolean isBooked() {
            return booked;
        }

        /**
         * Returns true when this seat/berth is currently available for reservation.
         */
        public boolean isAvailable() {
            return !booked;
        }

        /**
         * Returns true if this seat belongs to a lower/priority concession quota ({@code SS}, {@code HP}, or {@code LB}).
         */
        public boolean isPriorityQuota() {
            return "SS".equalsIgnoreCase(quotaCode)
                    || "HP".equalsIgnoreCase(quotaCode)
                    || "LB".equalsIgnoreCase(quotaCode);
        }

        /**
         * Returns a compact seat label such as {@code "12 (LB)"}.
         */
        public String getCompactLabel() {
            String code = berthType != null ? berthType.getCode() : "";
            return code.isEmpty() ? String.valueOf(seatNumber) : (seatNumber + " (" + code + ")");
        }
    }

    private final String coachId;
    private final TicketClass ticketClass;
    private final String rakeType;
    private final int totalSeats;
    private final int availableSeats;
    private final String layoutDescription;
    private final List<CoachSeat> seats;

    private CoachLayout(String coachId, TicketClass ticketClass, String rakeType, int totalSeats,
                        int availableSeats, String layoutDescription, List<CoachSeat> seats) {
        this.coachId = coachId;
        this.ticketClass = ticketClass;
        this.rakeType = rakeType;
        this.totalSeats = totalSeats;
        this.availableSeats = availableSeats;
        this.layoutDescription = layoutDescription;
        this.seats = Collections.unmodifiableList(seats);
    }

    public String getCoachId() {
        return coachId;
    }

    public TicketClass getTicketClass() {
        return ticketClass;
    }

    public String getRakeType() {
        return rakeType;
    }

    public int getTotalSeats() {
        return totalSeats;
    }

    public int getAvailableSeats() {
        return availableSeats;
    }

    public String getLayoutDescription() {
        return layoutDescription;
    }

    public List<CoachSeat> getSeats() {
        return seats;
    }

    /**
     * Returns the number of currently occupied/booked seats in this coach.
     */
    public int getBookedSeats() {
        return Math.max(0, totalSeats - availableSeats);
    }

    /**
     * Returns coach occupancy percentage in the range {@code [0, 100]}.
     */
    public int getOccupancyPercent() {
        if (totalSeats <= 0) {
            return 0;
        }
        return (int) Math.round((getBookedSeats() * 100.0) / totalSeats);
    }

    /**
     * Finds a seat by its 1-based berth/seat number, or {@code null} if not present.
     */
    public CoachSeat findSeatByNumber(int seatNumber) {
        if (seatNumber <= 0) {
            return null;
        }
        for (CoachSeat seat : seats) {
            if (seat.getSeatNumber() == seatNumber) {
                return seat;
            }
        }
        return null;
    }

    /**
     * Returns all unbooked seats belonging to the specified quota code (e.g., {@code "GN"}, {@code "TQ"}, {@code "SS"}, {@code "HP"}).
     */
    public List<CoachSeat> getAvailableSeatsByQuota(String quotaCode) {
        if (quotaCode == null || quotaCode.trim().isEmpty()) {
            return Collections.emptyList();
        }
        String target = quotaCode.trim().toUpperCase();
        List<CoachSeat> matches = new ArrayList<>();
        for (CoachSeat seat : seats) {
            if (!seat.isBooked() && target.equalsIgnoreCase(seat.getQuotaCode())) {
                matches.add(seat);
            }
        }
        return Collections.unmodifiableList(matches);
    }

    /**
     * Returns true when every seat/berth in this coach is currently booked.
     */
    public boolean isFull() {
        return availableSeats <= 0;
    }

    /**
     * Counts unbooked seats in this coach matching the given {@link BerthType}.
     */
    public int getAvailableCountByBerthType(BerthType berthType) {
        if (berthType == null) {
            return 0;
        }
        int count = 0;
        for (CoachSeat seat : seats) {
            if (!seat.isBooked() && seat.getBerthType() == berthType) {
                count++;
            }
        }
        return count;
    }

    /**
     * Counts total available lower-level berths ({@code LB} + {@code SL}) in this coach.
     */
    public int getAvailableLowerBerthCount() {
        return getAvailableCountByBerthType(BerthType.LOWER)
                + getAvailableCountByBerthType(BerthType.SIDE_LOWER);
    }

    /**
     * Returns a formatted capacity summary such as {@code "42/72 available"}.
     */
    public String getRemainingCapacityLabel() {
        return availableSeats + "/" + totalSeats + " available";
    }

    /**
     * Returns the number of unbooked seats/berths reserved under the specified quota code.
     */
    public int getAvailableCountByQuota(String quotaCode) {
        return getAvailableSeatsByQuota(quotaCode).size();
    }

    /**
     * Returns the number of bays or seating rows configured in this coach layout.
     */
    public int getBayCount() {
        int maxBay = 0;
        for (CoachSeat seat : seats) {
            if (seat.getBayNumber() > maxBay) {
                maxBay = seat.getBayNumber();
            }
        }
        return maxBay;
    }

    /**
     * Returns an unmodifiable list of seats located in the specified 1-based bay or row number.
     */
    public List<CoachSeat> getSeatsInBay(int bayNumber) {
        if (bayNumber <= 0) {
            return Collections.emptyList();
        }
        List<CoachSeat> baySeats = new ArrayList<>();
        for (CoachSeat seat : seats) {
            if (seat.getBayNumber() == bayNumber) {
                baySeats.add(seat);
            }
        }
        return Collections.unmodifiableList(baySeats);
    }

    /**
     * Counts already booked/occupied seats in this coach matching the given {@link BerthType}.
     */
    public int getBookedCountByBerthType(BerthType berthType) {
        if (berthType == null) {
            return 0;
        }
        int count = 0;
        for (CoachSeat seat : seats) {
            if (seat.isBooked() && seat.getBerthType() == berthType) {
                count++;
            }
        }
        return count;
    }

    /**
     * Returns remaining seat availability percentage in the range {@code [0, 100]}.
     */
    public int getAvailablePercent() {
        if (totalSeats <= 0) {
            return 0;
        }
        return (int) Math.round((availableSeats * 100.0) / totalSeats);
    }

    /**
     * Returns an unmodifiable list of all currently unbooked seat/berth numbers in order.
     */
    public List<Integer> getAvailableBerthNumbers() {
        List<Integer> open = new ArrayList<>();
        for (CoachSeat seat : seats) {
            if (!seat.isBooked()) {
                open.add(seat.getSeatNumber());
            }
        }
        return Collections.unmodifiableList(open);
    }

    /**
     * Generates an authentic Indian Railways LHB coach seat map with real bay numbering and quota slots.
     *
     * @param coachId        coach designation (e.g. "B1", "A1", "H1", "S1", "C1")
     * @param ticketClass    Indian Railways class
     * @param occupancyRatio train-level occupancy [0.0, 1.0] used to mark booked berths deterministically
     */
    public static CoachLayout buildForClass(String coachId, TicketClass ticketClass, double occupancyRatio) {
        TicketClass tc = (ticketClass != null) ? ticketClass : TicketClass.AC;
        String id = (coachId != null && !coachId.trim().isEmpty()) ? coachId.trim().toUpperCase() : defaultCoachId(tc);
        double clampedOcc = Math.max(0.0, Math.min(1.0, occupancyRatio));
        List<CoachSeat> seatList = new ArrayList<>();
        String rakeType;
        String desc;

        switch (tc) {
            case FIRST_AC:
                rakeType = "LHB First AC (24 Berths)";
                desc = "4 Cabins (4 berths each) + 4 Coupes (2 berths each) with lockable sliding doors";
                for (int i = 1; i <= 24; i++) {
                    int bay = ((i - 1) / 4) + 1;
                    String comp = (i <= 16) ? ("Cabin " + (char) ('A' + ((i - 1) / 4))) : ("Coupe " + (char) ('E' + ((i - 17) / 2)));
                    BerthType bt = (i % 2 == 1) ? BerthType.LOWER : BerthType.UPPER;
                    String q = (i <= 2) ? "HP" : (i <= 4 ? "SS" : (i >= 21 ? "TQ" : "GN"));
                    boolean booked = isSeatBooked(id, i, 24, clampedOcc);
                    seatList.add(new CoachSeat(i, bay, comp, bt, q, booked));
                }
                break;

            case SECOND_AC:
                rakeType = "LHB AC 2-Tier (52 Berths)";
                desc = "9 Bays × (4 Main + 2 Side berths, Bay 9 partial) — No Middle Berth";
                for (int i = 1; i <= 52; i++) {
                    int bay = ((i - 1) / 6) + 1;
                    int mod = ((i - 1) % 6) + 1;
                    BerthType bt;
                    switch (mod) {
                        case 1: case 3: bt = BerthType.LOWER; break;
                        case 2: case 4: bt = BerthType.UPPER; break;
                        case 5: bt = BerthType.SIDE_LOWER; break;
                        default: bt = BerthType.SIDE_UPPER; break;
                    }
                    String q = quotaForSleeperBay(bay, bt, 9);
                    seatList.add(new CoachSeat(i, bay, "Bay " + bay, bt, q, isSeatBooked(id, i, 52, clampedOcc)));
                }
                break;

            case AC:
                rakeType = "LHB AC 3-Tier (72 Berths)";
                desc = "9 Bays × 8 Berths (LB, MB, UB, LB, MB, UB + Side Lower/Side Upper)";
                populateEightBerthCoach(id, 72, clampedOcc, seatList);
                break;

            case THIRD_ECONOMY:
                rakeType = "LHB AC 3-Tier Economy (80 Berths)";
                desc = "10 Bays × 8 Berths with individualized AC vents & USB sockets";
                populateEightBerthCoach(id, 80, clampedOcc, seatList);
                break;

            case SLEEPER:
                rakeType = "LHB Sleeper Class (80 Berths)";
                desc = "10 Bays × 8 Berths (Non-AC Sleeper with Ladies/Senior/Divyangjan bays)";
                populateEightBerthCoach(id, 80, clampedOcc, seatList);
                break;

            case EXECUTIVE_CHAIR_CAR:
                rakeType = "LHB Executive Chair Car (56 Seats)";
                desc = "14 Rows × 2+2 Revolving Ergonomic Recliner Seats";
                for (int i = 1; i <= 56; i++) {
                    int row = ((i - 1) / 4) + 1;
                    int mod = ((i - 1) % 4) + 1;
                    BerthType bt = (mod == 1 || mod == 4) ? BerthType.WINDOW : BerthType.AISLE;
                    String q = (row == 1) ? "HP" : (row >= 13 ? "TQ" : "GN");
                    seatList.add(new CoachSeat(i, row, "Row " + row, bt, q, isSeatBooked(id, i, 56, clampedOcc)));
                }
                break;

            case CHAIR_CAR:
                rakeType = "LHB AC Chair Car (78 Seats)";
                desc = "16 Rows × 3+2 Seating Configuration (WS, MS, AS | AS, WS)";
                for (int i = 1; i <= 78; i++) {
                    int row = ((i - 1) / 5) + 1;
                    int mod = ((i - 1) % 5) + 1;
                    BerthType bt = (mod == 1 || mod == 5) ? BerthType.WINDOW
                            : (mod == 2 ? BerthType.MIDDLE_SEAT : BerthType.AISLE);
                    String q = (row == 1) ? "HP" : (row == 2 ? "LD" : (row >= 14 ? "TQ" : "GN"));
                    seatList.add(new CoachSeat(i, row, "Row " + row, bt, q, isSeatBooked(id, i, 78, clampedOcc)));
                }
                break;

            case GENERAL:
            default:
                rakeType = "LHB Second Sitting 2S (108 Seats)";
                desc = "18 Rows × 3+3 High-Density Bench Seating (WS, MS, AS | AS, MS, WS)";
                for (int i = 1; i <= 108; i++) {
                    int row = ((i - 1) / 6) + 1;
                    int mod = ((i - 1) % 6) + 1;
                    BerthType bt = (mod == 1 || mod == 6) ? BerthType.WINDOW
                            : ((mod == 2 || mod == 5) ? BerthType.MIDDLE_SEAT : BerthType.AISLE);
                    String q = (row == 1) ? "HP" : (row == 2 ? "LD" : (row >= 16 ? "TQ" : "GN"));
                    seatList.add(new CoachSeat(i, row, "Row " + row, bt, q, isSeatBooked(id, i, 108, clampedOcc)));
                }
                break;
        }

        int bookedCount = (int) seatList.stream().filter(CoachSeat::isBooked).count();
        return new CoachLayout(id, tc, rakeType, seatList.size(), seatList.size() - bookedCount, desc, seatList);
    }

    private static void populateEightBerthCoach(String coachId, int count, double occ, List<CoachSeat> seatList) {
        int totalBays = count / 8;
        for (int i = 1; i <= count; i++) {
            int bay = ((i - 1) / 8) + 1;
            int mod = ((i - 1) % 8) + 1;
            BerthType bt;
            switch (mod) {
                case 1: case 4: bt = BerthType.LOWER; break;
                case 2: case 5: bt = BerthType.MIDDLE; break;
                case 3: case 6: bt = BerthType.UPPER; break;
                case 7: bt = BerthType.SIDE_LOWER; break;
                default: bt = BerthType.SIDE_UPPER; break;
            }
            String q = quotaForSleeperBay(bay, bt, totalBays);
            seatList.add(new CoachSeat(i, bay, "Bay " + bay, bt, q, isSeatBooked(coachId, i, count, occ)));
        }
    }

    private static String quotaForSleeperBay(int bay, BerthType bt, int totalBays) {
        if (bay == 1 && (bt == BerthType.LOWER || bt == BerthType.SIDE_LOWER)) {
            return "HP"; // Divyangjan reserved lower bay
        }
        if (bay == 2 && bt == BerthType.LOWER) {
            return "SS"; // Senior Citizen lower berth quota
        }
        if (bay == 3) {
            return "LD"; // Ladies quota bay
        }
        if (bay >= totalBays) {
            return "TQ"; // Tatkal & Premium Tatkal bay
        }
        return "GN";
    }

    private static boolean isSeatBooked(String coachId, int seatNum, int total, double occ) {
        if (occ <= 0.0) return false;
        if (occ >= 1.0) return true;
        int hash = Math.abs((coachId.hashCode() * 31 + seatNum * 17)) % 100;
        return hash < Math.round(occ * 100.0);
    }

    public static String defaultCoachId(TicketClass tc) {
        switch (tc) {
            case FIRST_AC: return "H1";
            case SECOND_AC: return "A1";
            case AC: return "B1";
            case THIRD_ECONOMY: return "M1";
            case CHAIR_CAR: return "C1";
            case EXECUTIVE_CHAIR_CAR: return "E1";
            case SLEEPER: return "S1";
            case GENERAL:
            default: return "D1";
        }
    }
}
