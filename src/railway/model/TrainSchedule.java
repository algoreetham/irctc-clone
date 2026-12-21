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
     * Returns an unmodifiable ordered list of intermediate halts (excluding origin and terminal).
     */
    public synchronized List<StationStop> getIntermediateStops() {
        if (stops.size() <= 2) {
            return Collections.emptyList();
        }
        return Collections.unmodifiableList(new ArrayList<>(stops.subList(1, stops.size() - 1)));
    }

    /**
     * Returns the first stop occurring on Day 2 or later, or {@code null} for same-day journeys.
     */
    public synchronized StationStop getFirstOvernightStop() {
        for (StationStop stop : stops) {
            if (stop.isOvernightStop()) {
                return stop;
            }
        }
        return null;
    }

    /**
     * Returns true if any stop in this schedule occurs on Day 2 or later.
     */
    public synchronized boolean hasOvernightStops() {
        return getFirstOvernightStop() != null;
    }

    private StationStop findStop(String query) {
        StationStop found = findStopByCode(query);
        return found != null ? found : findStopByName(query);
    }

    /**
     * Computes the segment distance in kilometers between two scheduled station codes (or names).
     *
     * @param fromQuery origin station code or name
     * @param toQuery   destination station code or name
     * @return distance in km (&gt;= 0) if both stops exist in forward itinerary order, or -1 otherwise
     */
    public synchronized int getDistanceBetween(String fromQuery, String toQuery) {
        StationStop from = findStop(fromQuery);
        StationStop to = findStop(toQuery);
        if (from == null || to == null || to.getStopNumber() < from.getStopNumber()) {
            return -1;
        }
        return Math.max(0, to.getDistanceKm() - from.getDistanceKm());
    }

    /**
     * Returns the cumulative scheduled halt duration in minutes across all stops.
     */
    public synchronized int getTotalHaltMinutes() {
        int total = 0;
        for (StationStop stop : stops) {
            total += stop.getHaltMinutes();
        }
        return total;
    }

    /**
     * Returns the total number of calendar days spanned by this schedule (minimum 1).
     */
    public synchronized int getJourneyDays() {
        int maxDay = 1;
        for (StationStop stop : stops) {
            if (stop.getDayNumber() > maxDay) {
                maxDay = stop.getDayNumber();
            }
        }
        return maxDay;
    }

    /**
     * Returns an unmodifiable ordered slice of stops from {@code fromQuery} to {@code toQuery},
     * or an empty list if either station is missing or in reverse itinerary order.
     */
    public synchronized List<StationStop> getStopsBetween(String fromQuery, String toQuery) {
        StationStop from = findStop(fromQuery);
        StationStop to = findStop(toQuery);
        if (from == null || to == null || to.getStopNumber() < from.getStopNumber()) {
            return Collections.emptyList();
        }
        int startIdx = stops.indexOf(from);
        int endIdx = stops.indexOf(to);
        if (startIdx < 0 || endIdx < startIdx) {
            return Collections.emptyList();
        }
        return Collections.unmodifiableList(new ArrayList<>(stops.subList(startIdx, endIdx + 1)));
    }

    /**
     * Returns the number of intermediate halts strictly between {@code fromQuery} and {@code toQuery},
     * or 0 if the segment has fewer than 3 stops or is invalid.
     */
    public synchronized int getIntermediateStopCountBetween(String fromQuery, String toQuery) {
        return Math.max(0, getStopsBetween(fromQuery, toQuery).size() - 2);
    }

    /**
     * Returns true if {@code fromQuery} precedes or equals {@code toQuery} along this schedule.
     */
    public synchronized boolean hasSegment(String fromQuery, String toQuery) {
        return getDistanceBetween(fromQuery, toQuery) >= 0;
    }

    /**
     * Returns a concise formatted segment summary (e.g., {@code "SBC -> MAS (4 stops, 362 km)"}),
     * or {@code null} if the segment is missing or reversed.
     */
    public synchronized String getSegmentSummary(String fromQuery, String toQuery) {
        List<StationStop> segmentStops = getStopsBetween(fromQuery, toQuery);
        int dist = getDistanceBetween(fromQuery, toQuery);
        if (segmentStops.isEmpty() || dist < 0) {
            return null;
        }
        String fromCode = segmentStops.get(0).getStationCode();
        String toCode = segmentStops.get(segmentStops.size() - 1).getStationCode();
        return String.format("%s -> %s (%d stops, %d km)", fromCode, toCode, segmentStops.size(), dist);
    }

    /**
     * Returns true if the schedule includes a stop matching the given station code or name.
     */
    public synchronized boolean hasStop(String query) {
        return findStopByCode(query) != null || findStopByName(query) != null;
    }

    /**
     * Returns an unmodifiable list of scheduled stops that have a non-zero halt duration.
     */
    public synchronized List<StationStop> getHaltingStops() {
        List<StationStop> halting = new ArrayList<>();
        for (StationStop stop : stops) {
            if (stop.hasHalt()) {
                halting.add(stop);
            }
        }
        return Collections.unmodifiableList(halting);
    }

    /**
     * Estimates the distance covered in kilometers at the given journey progress percentage (0-100).
     */
    public synchronized int getDistanceCoveredAtProgress(int progressPercent) {
        int clamped = Math.max(0, Math.min(100, progressPercent));
        int totalKm = getTotalDistanceKm();
        if (totalKm <= 0 || clamped == 0) {
            return 0;
        }
        if (clamped >= 100) {
            return totalKm;
        }
        return (int) Math.round((clamped / 100.0) * totalKm);
    }

    /**
     * Estimates the remaining distance in kilometers at the given journey progress percentage (0-100).
     */
    public synchronized int getRemainingDistanceAtProgress(int progressPercent) {
        return Math.max(0, getTotalDistanceKm() - getDistanceCoveredAtProgress(progressPercent));
    }

    /**
     * Returns the average scheduled halt duration in minutes across stops that have a halt,
     * or {@code 0.0} when no stops have non-zero halts.
     */
    public synchronized double getAverageHaltMinutes() {
        int haltStops = 0;
        int totalMinutes = 0;
        for (StationStop stop : stops) {
            if (stop.hasHalt()) {
                haltStops++;
                totalMinutes += stop.getHaltMinutes();
            }
        }
        if (haltStops == 0) {
            return 0.0;
        }
        return Math.round((totalMinutes * 100.0) / haltStops) / 100.0;
    }

    /**
     * Estimates the remaining distance in kilometers at the given journey progress percentage (0-100).
     */
    public synchronized int getRemainingDistanceKm(int progressPercent) {
        return Math.max(0, getTotalDistanceKm() - getDistanceCoveredAtProgress(progressPercent));
    }

    /**
     * Returns the {@link StationStop} with the longest scheduled halt duration, or {@code null} if empty.
     */
    public synchronized StationStop getLongestHaltStop() {
        StationStop best = null;
        for (StationStop stop : stops) {
            if (best == null || stop.getHaltMinutes() > best.getHaltMinutes()) {
                best = stop;
            }
        }
        return best;
    }

    /**
     * Returns an unmodifiable list of scheduled stops occurring on the specified journey day (1-based).
     */
    public synchronized List<StationStop> getStopsOnDay(int dayNumber) {
        if (dayNumber < 1 || stops.isEmpty()) {
            return Collections.emptyList();
        }
        List<StationStop> dayStops = new ArrayList<>();
        for (StationStop stop : stops) {
            if (stop.getDayNumber() == dayNumber) {
                dayStops.add(stop);
            }
        }
        return Collections.unmodifiableList(dayStops);
    }

    /**
     * Returns an unmodifiable list of stops whose scheduled halt duration is at least {@code minMinutes}.
     */
    public synchronized List<StationStop> getMajorHaltStops(int minMinutes) {
        int threshold = Math.max(1, minMinutes);
        List<StationStop> major = new ArrayList<>();
        for (StationStop stop : stops) {
            if (stop.isMajorHalt(threshold)) {
                major.add(stop);
            }
        }
        return Collections.unmodifiableList(major);
    }

    /**
     * Estimates the journey progress percentage (0-100) for a given station code or name,
     * or {@code -1} if no matching stop exists in this schedule.
     */
    public synchronized int getProgressPercentForStop(String query) {
        StationStop match = findStop(query);
        if (match == null) {
            return -1;
        }
        return getEstimatedProgressForDistance(match.getDistanceKm());
    }

    /**
     * Estimates journey progress percentage (0-100) from covered distance in kilometers.
     */
    public synchronized int getEstimatedProgressForDistance(int coveredKm) {
        int totalKm = getTotalDistanceKm();
        if (totalKm <= 0 || coveredKm <= 0) {
            return 0;
        }
        if (coveredKm >= totalKm) {
            return 100;
        }
        return (int) Math.round((coveredKm * 100.0) / totalKm);
    }

    private int resolveProgressIndex(int progressPercent) {
        int clamped = Math.max(0, Math.min(100, progressPercent));
        if (stops.size() <= 1 || clamped <= 0) {
            return 0;
        }
        if (clamped >= 100) {
            return stops.size() - 1;
        }
        int index = (int) Math.round((clamped / 100.0) * (stops.size() - 1));
        if (index >= stops.size() - 1) {
            index = stops.size() - 2;
        }
        return Math.max(0, index);
    }

    /**
     * Returns the {@link StationStop} corresponding to the given simulated journey progress percentage (0-100),
     * or null if the schedule has no stops.
     */
    public synchronized StationStop getStopAtProgress(int progressPercent) {
        if (stops.isEmpty()) {
            return null;
        }
        return stops.get(resolveProgressIndex(progressPercent));
    }

    /**
     * Returns the upcoming {@link StationStop} after the simulated progress stop,
     * or {@code null} when the train has arrived (100%) or has fewer than two stops.
     */
    public synchronized StationStop getNextStopAfter(int progressPercent) {
        if (stops.size() <= 1 || progressPercent >= 100) {
            return null;
        }
        int idx = resolveProgressIndex(progressPercent);
        return (idx + 1 < stops.size()) ? stops.get(idx + 1) : null;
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

        int index = resolveProgressIndex(simulatedProgressPercent);
        StationStop current = stops.get(index);
        StationStop next = stops.get(index + 1);

        return String.format("Departed %s (%s) -> Next Stop: %s (%s) - Running on Time",
                current.getStationName(), current.getDepartureTime(),
                next.getStationName(), next.getArrivalTime());
    }
}
