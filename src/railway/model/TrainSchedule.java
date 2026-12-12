package railway.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Encapsulates the complete timetable and live running status of a train.
 */
public class TrainSchedule {
    private final String trainNumber;
    private final String trainName;
    private final List<StationStop> stops = new ArrayList<>();

    public TrainSchedule(String trainNumber, String trainName) {
        this.trainNumber = trainNumber != null ? trainNumber.trim().toUpperCase() : "";
        this.trainName = trainName != null ? trainName.trim() : "";
    }

    /**
     * Adds a stop to the schedule and keeps stops ordered by stop number.
     */
    public synchronized void addStop(StationStop stop) {
        if (stop != null) {
            stops.add(stop);
            stops.sort(Comparator.comparingInt(StationStop::getStopNumber));
        }
    }

    public String getTrainNumber() {
        return trainNumber;
    }

    public String getTrainName() {
        return trainName;
    }

    public synchronized List<StationStop> getStops() {
        return Collections.unmodifiableList(new ArrayList<>(stops));
    }

    public synchronized int getStopCount() {
        return stops.size();
    }

    public synchronized StationStop getOrigin() {
        return stops.isEmpty() ? null : stops.get(0);
    }

    public synchronized StationStop getDestination() {
        return stops.isEmpty() ? null : stops.get(stops.size() - 1);
    }

    /**
     * Finds a stop by its 2-5 letter station code (case-insensitive).
     */
    public synchronized StationStop findStopByCode(String stationCode) {
        if (stationCode == null || stationCode.trim().isEmpty()) {
            return null;
        }
        String code = stationCode.trim().toUpperCase();
        for (StationStop stop : stops) {
            if (stop.getStationCode().equals(code)) {
                return stop;
            }
        }
        return null;
    }

    /**
     * Finds the first stop whose station name contains the given query (case-insensitive).
     */
    public synchronized StationStop findStopByName(String stationQuery) {
        if (stationQuery == null || stationQuery.trim().isEmpty()) {
            return null;
        }
        String needle = stationQuery.trim().toLowerCase();
        for (StationStop stop : stops) {
            if (stop.getStationName().toLowerCase().contains(needle)) {
                return stop;
            }
        }
        return null;
    }

    public synchronized int getTotalDistanceKm() {
        StationStop dest = getDestination();
        return dest != null ? dest.getDistanceKm() : 0;
    }

    /**
     * Returns the number of intermediate halts excluding origin and terminal stops.
     */
    public synchronized int getIntermediateStopCount() {
        return Math.max(0, stops.size() - 2);
    }

    /**
     * Computes the segment distance in kilometers between two scheduled station codes (or names).
     *
     * @param fromQuery origin station code or name
     * @param toQuery   destination station code or name
     * @return distance in km (&gt;= 0) if both stops exist in forward itinerary order, or -1 otherwise
     */
    public synchronized int getDistanceBetween(String fromQuery, String toQuery) {
        StationStop from = findStopByCode(fromQuery);
        if (from == null) {
            from = findStopByName(fromQuery);
        }
        StationStop to = findStopByCode(toQuery);
        if (to == null) {
            to = findStopByName(toQuery);
        }
        if (from == null || to == null || to.getStopNumber() < from.getStopNumber()) {
            return -1;
        }
        return Math.max(0, to.getDistanceKm() - from.getDistanceKm());
    }

    /**
     * Returns true if the schedule includes a stop matching the given station code or name.
     */
    public synchronized boolean hasStop(String query) {
        return findStopByCode(query) != null || findStopByName(query) != null;
    }

    /**
     * Returns the {@link StationStop} corresponding to the given simulated journey progress percentage (0-100),
     * or null if the schedule has no stops.
     */
    public synchronized StationStop getStopAtProgress(int progressPercent) {
        if (stops.isEmpty()) {
            return null;
        }
        int clamped = Math.max(0, Math.min(100, progressPercent));
        if (stops.size() == 1 || clamped <= 0) {
            return stops.get(0);
        }
        if (clamped >= 100) {
            return stops.get(stops.size() - 1);
        }
        int index = (int) Math.round((clamped / 100.0) * (stops.size() - 1));
        if (index >= stops.size() - 1) {
            index = stops.size() - 2;
        }
        return stops.get(Math.max(0, index));
    }

    /**
     * Simulates live running status based on simulated journey progression.
     */
    public synchronized String getLiveRunningStatus(int simulatedProgressPercent) {
        if (stops.isEmpty()) {
            return "No schedule information available.";
        }
        if (stops.size() == 1) {
            StationStop onlyStop = stops.get(0);
            return "At Station: " + onlyStop.getStationName() + " (Departure: " + onlyStop.getDepartureTime() + ") - Right Time";
        }
        if (simulatedProgressPercent <= 0) {
            return "At Source: " + stops.get(0).getStationName() + " (Scheduled Departure: " + stops.get(0).getDepartureTime() + ") - Right Time";
        }
        if (simulatedProgressPercent >= 100) {
            StationStop last = stops.get(stops.size() - 1);
            return "Arrived at Destination: " + last.getStationName() + " (Arrival: " + last.getArrivalTime() + ") - On Time";
        }

        int index = (int) Math.round((simulatedProgressPercent / 100.0) * (stops.size() - 1));
        if (index >= stops.size() - 1) {
            index = stops.size() - 2;
        }
        if (index < 0) {
            index = 0;
        }

        StationStop current = stops.get(index);
        StationStop next = stops.get(index + 1);

        return String.format("Departed %s (%s) -> Next Stop: %s (%s) - Running on Time",
                current.getStationName(), current.getDepartureTime(),
                next.getStationName(), next.getArrivalTime());
    }
}
