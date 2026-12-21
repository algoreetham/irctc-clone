package railway.model;

/**
 * Encapsulates an intermediate or terminal station stop along a train's itinerary.
 */
public class StationStop {
    private final int stopNumber;
    private final String stationCode;
    private final String stationName;
    private final String arrivalTime;
    private final String departureTime;
    private final int haltMinutes;
    private final int distanceKm;
    private final int dayNumber;

    public StationStop(int stopNumber, String stationCode, String stationName,
                       String arrivalTime, String departureTime, int haltMinutes,
                       int distanceKm, int dayNumber) {
        if (stopNumber <= 0) {
            throw new IllegalArgumentException("Stop number must be positive.");
        }
        if (stationCode == null || stationCode.trim().isEmpty()) {
            throw new IllegalArgumentException("Station code cannot be blank.");
        }
        if (stationName == null || stationName.trim().isEmpty()) {
            throw new IllegalArgumentException("Station name cannot be blank.");
        }
        if (haltMinutes < 0) {
            throw new IllegalArgumentException("Halt minutes cannot be negative.");
        }
        if (distanceKm < 0) {
            throw new IllegalArgumentException("Distance cannot be negative.");
        }
        if (dayNumber < 1) {
            throw new IllegalArgumentException("Day number must be at least 1.");
        }
        this.stopNumber = stopNumber;
        this.stationCode = stationCode.trim().toUpperCase();
        this.stationName = stationName.trim();
        this.arrivalTime = arrivalTime != null ? arrivalTime.trim() : "--";
        this.departureTime = departureTime != null ? departureTime.trim() : "--";
        this.haltMinutes = haltMinutes;
        this.distanceKm = distanceKm;
        this.dayNumber = dayNumber;
    }

    public int getStopNumber() {
        return stopNumber;
    }

    public String getStationCode() {
        return stationCode;
    }

    public String getStationName() {
        return stationName;
    }

    public String getArrivalTime() {
        return arrivalTime;
    }

    public String getDepartureTime() {
        return departureTime;
    }

    public int getHaltMinutes() {
        return haltMinutes;
    }

    public int getDistanceKm() {
        return distanceKm;
    }

    public int getDayNumber() {
        return dayNumber;
    }

    /**
     * Returns true if this stop is the origin station (no prior arrival time).
     */
    public boolean isOrigin() {
        return "--".equals(arrivalTime) || stopNumber == 1;
    }

    /**
     * Returns true if this stop is the terminal destination (no onward departure time).
     */
    public boolean isTerminal() {
        return "--".equals(departureTime);
    }

    /**
     * Returns true if this stop is an intermediate halt between origin and terminal stations.
     */
    public boolean isIntermediate() {
        return !isOrigin() && !isTerminal();
    }

    /**
     * Returns true if the train has a scheduled halt duration (&gt; 0 minutes) at this stop.
     */
    public boolean hasHalt() {
        return haltMinutes > 0;
    }

    /**
     * Returns true if this stop occurs on Day 2 or later of the journey.
     */
    public boolean isOvernightStop() {
        return dayNumber > 1;
    }

    /**
     * Returns true if this stop occurs on Day 1 of the journey.
     */
    public boolean isSameDay() {
        return dayNumber == 1;
    }

    /**
     * Returns true if either arrival or departure time is explicitly scheduled (not {@code "--"}).
     */
    public boolean hasScheduledTiming() {
        return !"--".equals(arrivalTime) || !"--".equals(departureTime);
    }

    /**
     * Returns a compact station label formatted as {@code [CODE] Station Name}.
     */
    public String getFormattedLabel() {
        return "[" + stationCode + "] " + stationName;
    }

    /**
     * Returns true if the given query matches the exact station code or is contained in the station name (case-insensitive).
     */
    public boolean matchesCodeOrName(String query) {
        if (query == null || query.trim().isEmpty()) {
            return false;
        }
        String q = query.trim();
        return stationCode.equalsIgnoreCase(q) || stationName.toLowerCase().contains(q.toLowerCase());
    }

    /**
     * Returns the primary scheduled time at this stop (departure time unless terminal, otherwise arrival time).
     */
    public String getEffectiveTime() {
        return !"--".equals(departureTime) ? departureTime : arrivalTime;
    }

    /**
     * Returns a concise halt description such as {@code "Origin"}, {@code "Terminal"},
     * {@code "Pass-through"}, or {@code "5m halt"}.
     */
    public String getHaltSummary() {
        if (isOrigin()) {
            return "Origin";
        }
        if (isTerminal()) {
            return "Terminal";
        }
        return haltMinutes > 0 ? (haltMinutes + "m halt") : "Pass-through";
    }

    /**
     * Computes the forward segment distance in kilometers from {@code originStop} to this stop,
     * returning {@code -1} if {@code originStop} is null or occurs later in the itinerary.
     */
    public int getSegmentDistanceFrom(StationStop originStop) {
        if (originStop == null || this.stopNumber < originStop.stopNumber) {
            return -1;
        }
        return Math.max(0, this.distanceKm - originStop.distanceKm);
    }

    /**
     * Returns a compact single-line timetable row formatted as {@code "#stopNumber [CODE] Name (time)"}.
     */
    public String getFormattedStopRow() {
        return "#" + stopNumber + " " + getFormattedLabel() + " (" + getEffectiveTime() + ")";
    }

    /**
     * Returns true if the scheduled halt at this stop is at least {@code minMinutes} (minimum 1 minute).
     */
    public boolean isMajorHalt(int minMinutes) {
        return haltMinutes >= Math.max(1, minMinutes);
    }

    /**
     * Returns the cumulative route distance formatted with units (e.g., {@code "229 km"}).
     */
    public String getFormattedDistanceLabel() {
        return distanceKm + " km";
    }

    /**
     * Returns true if this stop is at the start of the route ({@code distanceKm == 0}).
     */
    public boolean isZeroDistance() {
        return distanceKm == 0;
    }

    /**
     * Returns a concise timing pair formatted as {@code "arr / dep"} (e.g., {@code "09:13 AM / 09:15 AM"}).
     */
    public String getArrivalDeparturePair() {
        return arrivalTime + " / " + departureTime;
    }

    @Override
    public String toString() {
        return String.format("#%d [%s] %-22s Arr: %s | Dep: %s | Halt: %dm | %d km",
                stopNumber, stationCode, stationName, arrivalTime, departureTime, haltMinutes, distanceKm);
    }
}
