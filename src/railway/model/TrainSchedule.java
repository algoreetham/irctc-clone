package railway.model;

import java.util.ArrayList;
import java.util.Collections;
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

    public synchronized void addStop(StationStop stop) {
        if (stop != null) {
            stops.add(stop);
        }
    }

    public String getTrainNumber() {
        return trainNumber;
    }

    public String getTrainName() {
        return trainName;
    }

    public synchronized List<StationStop> getStops() {
        return Collections.unmodifiableList(stops);
    }

    public StationStop getOrigin() {
        return stops.isEmpty() ? null : stops.get(0);
    }

    public StationStop getDestination() {
        return stops.isEmpty() ? null : stops.get(stops.size() - 1);
    }

    public int getTotalDistanceKm() {
        StationStop dest = getDestination();
        return dest != null ? dest.getDistanceKm() : 0;
    }

    /**
     * Simulates live running status based on simulated journey progression.
     */
    public synchronized String getLiveRunningStatus(int simulatedProgressPercent) {
        if (stops.isEmpty()) {
            return "No schedule information available.";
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

        StationStop current = stops.get(index);
        StationStop next = stops.get(index + 1);

        return String.format("Departed %s (%s) -> Next Stop: %s (%s) - Running on Time",
                current.getStationName(), current.getDepartureTime(),
                next.getStationName(), next.getArrivalTime());
    }
}
