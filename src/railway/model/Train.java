package railway.model;

import railway.exception.InvalidInputException;
import railway.exception.SeatUnavailableException;

/**
 * Represents a train in the railway network.
 * Applies encapsulation to ensure seat reservation and release are atomic and consistent.
 */
public class Train {
    private final String number;
    private final String name;
    private final String source;
    private final String destination;
    private final String departureTime;
    private final String arrivalTime;
    private final int totalSeats;
    private int availableSeats;
    private final double baseFare;
    private final TrainType trainType;

    public Train(String number, String name, String source, String destination,
                 String departureTime, String arrivalTime, int totalSeats, double baseFare) {
        this(number, name, source, destination, departureTime, arrivalTime, totalSeats, baseFare, inferTrainType(name));
    }

    public Train(String number, String name, String source, String destination,
                 String departureTime, String arrivalTime, int totalSeats, double baseFare, TrainType trainType) {
        if (number == null || number.trim().isEmpty()) {
            throw new IllegalArgumentException("Train number cannot be blank.");
        }
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Train name cannot be blank.");
        }
        if (source == null || source.trim().isEmpty()) {
            throw new IllegalArgumentException("Source station cannot be blank.");
        }
        if (destination == null || destination.trim().isEmpty()) {
            throw new IllegalArgumentException("Destination station cannot be blank.");
        }
        if (source.trim().equalsIgnoreCase(destination.trim())) {
            throw new IllegalArgumentException("Source and destination cannot be identical.");
        }
        if (totalSeats <= 0) {
            throw new IllegalArgumentException("Total seats must be greater than zero.");
        }
        if (baseFare <= 0) {
            throw new IllegalArgumentException("Base fare must be positive.");
        }

        this.number = number.trim().toUpperCase();
        this.name = name.trim();
        this.source = source.trim();
        this.destination = destination.trim();
        this.departureTime = departureTime;
        this.arrivalTime = arrivalTime;
        this.totalSeats = totalSeats;
        this.availableSeats = totalSeats;
        this.baseFare = baseFare;
        this.trainType = (trainType != null) ? trainType : inferTrainType(name);
    }

    private static TrainType inferTrainType(String name) {
        if (name == null) return TrainType.MAIL_EXPRESS;
        String lower = name.toLowerCase();
        if (lower.contains("vande") || lower.contains("bharat")) return TrainType.VANDE_BHARAT;
        if (lower.contains("rajdhani")) return TrainType.RAJDHANI;
        if (lower.contains("shatabdi")) return TrainType.SHATABDI;
        return TrainType.MAIL_EXPRESS;
    }

    public String getNumber() {
        return number;
    }

    public String getName() {
        return name;
    }

    public String getSource() {
        return source;
    }

    public String getDestination() {
        return destination;
    }

    public String getDepartureTime() {
        return departureTime;
    }

    public String getArrivalTime() {
        return arrivalTime;
    }

    public int getTotalSeats() {
        return totalSeats;
    }

    public synchronized int getAvailableSeats() {
        return availableSeats;
    }

    public double getBaseFare() {
        return baseFare;
    }

    public TrainType getTrainType() {
        return trainType;
    }

    /**
     * Checks if the train matches the query route (case-insensitive).
     */
    public boolean matchesRoute(String querySource, String queryDestination) {
        if (querySource == null || queryDestination == null) {
            return false;
        }
        return this.source.equalsIgnoreCase(querySource.trim()) &&
               this.destination.equalsIgnoreCase(queryDestination.trim());
    }

    /**
     * Returns true if either the origin or destination station matches the given query (case-insensitive).
     */
    public boolean matchesEndpoint(String stationQuery) {
        if (stationQuery == null || stationQuery.trim().isEmpty()) {
            return false;
        }
        String needle = stationQuery.trim();
        return this.source.equalsIgnoreCase(needle) || this.destination.equalsIgnoreCase(needle);
    }

    public synchronized boolean hasAvailableSeats(int requestedSeats) {
        return requestedSeats > 0 && requestedSeats <= this.availableSeats;
    }

    /**
     * Returns the number of currently reserved seats on this train.
     */
    public synchronized int getBookedSeats() {
        return Math.max(0, totalSeats - availableSeats);
    }

    /**
     * Returns true if the given train number matches this train (case-insensitive).
     */
    public boolean matchesNumber(String trainNumber) {
        if (trainNumber == null || trainNumber.trim().isEmpty()) {
            return false;
        }
        return this.number.equalsIgnoreCase(trainNumber.trim());
    }

    /**
     * Returns a formatted availability ratio label such as {@code "48/50"}.
     */
    public synchronized String getSeatRatioLabel() {
        return this.availableSeats + "/" + this.totalSeats;
    }

    /**
     * Returns a formatted origin-to-destination route summary string.
     */
    public String getRouteSummary() {
        return source + " -> " + destination;
    }

    /**
     * Returns a formatted departure-to-arrival timing window (e.g., {@code "06:00 AM -> 11:30 AM"}).
     */
    public String getTimingSummary() {
        String dep = (departureTime != null && !departureTime.trim().isEmpty()) ? departureTime.trim() : "--";
        String arr = (arrivalTime != null && !arrivalTime.trim().isEmpty()) ? arrivalTime.trim() : "--";
        return dep + " -> " + arr;
    }

    /**
     * Returns a formatted INR base fare label (e.g., {@code "₹450.00"}).
     */
    public String getBaseFareLabel() {
        return String.format(java.util.Locale.ROOT, "₹%.2f", baseFare);
    }

    /**
     * Returns true when all seats on the train are currently reserved.
     */
    public synchronized boolean isFull() {
        return this.availableSeats == 0;
    }

    /**
     * Returns the fraction of seats remaining available in the range [0.0, 1.0].
     */
    public synchronized double getRemainingSeatsRatio() {
        return (double) this.availableSeats / this.totalSeats;
    }

    /**
     * Returns true when seats remain available but at most 20% of capacity is left.
     */
    public synchronized boolean isLowAvailability() {
        return this.availableSeats > 0 && getRemainingSeatsRatio() <= 0.20;
    }

    /**
     * Returns a concise inventory status label: {@code "FULL"}, {@code "LIMITED"}, or {@code "AVAILABLE"}.
     */
    public synchronized String getAvailabilityStatusLabel() {
        if (isFull()) {
            return "FULL";
        }
        return isLowAvailability() ? "LIMITED" : "AVAILABLE";
    }

    /**
     * Returns the current seat occupancy ratio in the range [0.0, 1.0].
     */
    public synchronized double getOccupancyRatio() {
        return 1.0 - ((double) this.availableSeats / this.totalSeats);
    }

    /**
     * Returns the current seat occupancy percentage rounded to the nearest integer (0-100).
     */
    public synchronized int getOccupancyPercent() {
        return (int) Math.round(getOccupancyRatio() * 100.0);
    }

    /**
     * Returns true if this train belongs to a premium high-speed rail tier
     * ({@code VANDE_BHARAT}, {@code RAJDHANI}, or {@code SHATABDI}).
     */
    public boolean isSuperfastService() {
        return trainType == TrainType.VANDE_BHARAT
                || trainType == TrainType.RAJDHANI
                || trainType == TrainType.SHATABDI;
    }

    /**
     * Computes the unadjusted base fare for {@code seatCount} seats rounded to 2 decimal places.
     */
    public double getEstimatedBaseFareForSeats(int seatCount) {
        if (seatCount <= 0) {
            throw new IllegalArgumentException("Seat count must be positive.");
        }
        return Math.round(baseFare * seatCount * 100.0) / 100.0;
    }

    /**
     * Safely reserves seats, ensuring seat count does not drop below zero.
     */
    public synchronized void reserveSeats(int requestedSeats) throws SeatUnavailableException, InvalidInputException {
        if (requestedSeats <= 0) {
            throw new InvalidInputException("Requested seat count must be positive.");
        }
        if (requestedSeats > this.availableSeats) {
            throw new SeatUnavailableException("Not enough seats available! Requested: " +
                    requestedSeats + ", Available: " + this.availableSeats);
        }
        this.availableSeats -= requestedSeats;
    }

    /**
     * Safely releases seats back to the inventory, ensuring available seats do not exceed totalSeats.
     */
    public synchronized void releaseSeats(int count) throws InvalidInputException {
        if (count <= 0) {
            throw new InvalidInputException("Seats to release must be positive.");
        }
        if (this.availableSeats + count > this.totalSeats) {
            throw new InvalidInputException("Cannot release more seats than the train's total capacity.");
        }
        this.availableSeats += count;
    }

    @Override
    public String toString() {
        return String.format("[%s] %-20s | %s -> %s | Dept: %s | Arrv: %s | Seats: %d/%d | Base Fare: ₹%.2f",
                number, name, source, destination, departureTime, arrivalTime, availableSeats, totalSeats, baseFare);
    }
}
