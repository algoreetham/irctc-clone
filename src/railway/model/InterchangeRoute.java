package railway.model;

/**
 * Represents a 1-interchange (2-leg) connecting railway journey:
 * Board Train 1 at A -> Deboard at Hub -> Layover -> Board Train 2 at Hub (or nearby city station) -> Arrive at B.
 */
public class InterchangeRoute {
    private final String leg1TrainNumber;
    private final String leg1TrainName;
    private final String leg1TrainType;
    private final String boardStationCode;
    private final String boardStationName;
    private final String boardDeparture24h;
    private final String deboardStationCode;
    private final String deboardStationName;
    private final String deboardArrival24h;
    private final int leg1DurationMinutes;
    private final int leg1DistanceKm;
    private final double leg1BaseFare;
    private final int leg1AvailableSeats;
    private final String leg1Classes;

    private final int layoverMinutes;
    private final boolean sameCityTransfer;
    private final double transferDistanceKm;

    private final String leg2TrainNumber;
    private final String leg2TrainName;
    private final String leg2TrainType;
    private final String reboardStationCode;
    private final String reboardStationName;
    private final String reboardDeparture24h;
    private final String arriveStationCode;
    private final String arriveStationName;
    private final String arriveArrival24h;
    private final int leg2DurationMinutes;
    private final int leg2DistanceKm;
    private final double leg2BaseFare;
    private final int leg2AvailableSeats;
    private final String leg2Classes;

    public InterchangeRoute(
            String leg1TrainNumber, String leg1TrainName, String leg1TrainType,
            String boardStationCode, String boardStationName, String boardDeparture24h,
            String deboardStationCode, String deboardStationName, String deboardArrival24h,
            int leg1DurationMinutes, int leg1DistanceKm, double leg1BaseFare, int leg1AvailableSeats, String leg1Classes,
            int layoverMinutes, boolean sameCityTransfer, double transferDistanceKm,
            String leg2TrainNumber, String leg2TrainName, String leg2TrainType,
            String reboardStationCode, String reboardStationName, String reboardDeparture24h,
            String arriveStationCode, String arriveStationName, String arriveArrival24h,
            int leg2DurationMinutes, int leg2DistanceKm, double leg2BaseFare, int leg2AvailableSeats, String leg2Classes) {
        this.leg1TrainNumber = leg1TrainNumber;
        this.leg1TrainName = leg1TrainName;
        this.leg1TrainType = leg1TrainType;
        this.boardStationCode = boardStationCode;
        this.boardStationName = boardStationName;
        this.boardDeparture24h = boardDeparture24h;
        this.deboardStationCode = deboardStationCode;
        this.deboardStationName = deboardStationName;
        this.deboardArrival24h = deboardArrival24h;
        this.leg1DurationMinutes = leg1DurationMinutes;
        this.leg1DistanceKm = leg1DistanceKm;
        this.leg1BaseFare = leg1BaseFare;
        this.leg1AvailableSeats = leg1AvailableSeats;
        this.leg1Classes = leg1Classes;
        this.layoverMinutes = layoverMinutes;
        this.sameCityTransfer = sameCityTransfer;
        this.transferDistanceKm = transferDistanceKm;
        this.leg2TrainNumber = leg2TrainNumber;
        this.leg2TrainName = leg2TrainName;
        this.leg2TrainType = leg2TrainType;
        this.reboardStationCode = reboardStationCode;
        this.reboardStationName = reboardStationName;
        this.reboardDeparture24h = reboardDeparture24h;
        this.arriveStationCode = arriveStationCode;
        this.arriveStationName = arriveStationName;
        this.arriveArrival24h = arriveArrival24h;
        this.leg2DurationMinutes = leg2DurationMinutes;
        this.leg2DistanceKm = leg2DistanceKm;
        this.leg2BaseFare = leg2BaseFare;
        this.leg2AvailableSeats = leg2AvailableSeats;
        this.leg2Classes = leg2Classes;
    }

    public int getTotalDurationMinutes() {
        return leg1DurationMinutes + layoverMinutes + leg2DurationMinutes;
    }

    public int getTotalDistanceKm() {
        return leg1DistanceKm + leg2DistanceKm;
    }

    public double getTotalBaseFare() {
        return Math.round((leg1BaseFare + leg2BaseFare) * 100.0) / 100.0;
    }

    public String getLeg1TrainNumber() { return leg1TrainNumber; }
    public String getLeg1TrainName() { return leg1TrainName; }
    public String getLeg1TrainType() { return leg1TrainType; }
    public String getBoardStationCode() { return boardStationCode; }
    public String getBoardStationName() { return boardStationName; }
    public String getBoardDeparture24h() { return boardDeparture24h; }
    public String getDeboardStationCode() { return deboardStationCode; }
    public String getDeboardStationName() { return deboardStationName; }
    public String getDeboardArrival24h() { return deboardArrival24h; }
    public int getLeg1DurationMinutes() { return leg1DurationMinutes; }
    public int getLeg1DistanceKm() { return leg1DistanceKm; }
    public double getLeg1BaseFare() { return leg1BaseFare; }
    public int getLeg1AvailableSeats() { return leg1AvailableSeats; }
    public String getLeg1Classes() { return leg1Classes; }
    public int getLayoverMinutes() { return layoverMinutes; }
    public boolean isSameCityTransfer() { return sameCityTransfer; }
    public double getTransferDistanceKm() { return transferDistanceKm; }
    public String getLeg2TrainNumber() { return leg2TrainNumber; }
    public String getLeg2TrainName() { return leg2TrainName; }
    public String getLeg2TrainType() { return leg2TrainType; }
    public String getReboardStationCode() { return reboardStationCode; }
    public String getReboardStationName() { return reboardStationName; }
    public String getReboardDeparture24h() { return reboardDeparture24h; }
    public String getArriveStationCode() { return arriveStationCode; }
    public String getArriveStationName() { return arriveStationName; }
    public String getArriveArrival24h() { return arriveArrival24h; }
    public int getLeg2DurationMinutes() { return leg2DurationMinutes; }
    public int getLeg2DistanceKm() { return leg2DistanceKm; }
    public double getLeg2BaseFare() { return leg2BaseFare; }
    public int getLeg2AvailableSeats() { return leg2AvailableSeats; }
    public String getLeg2Classes() { return leg2Classes; }
}
