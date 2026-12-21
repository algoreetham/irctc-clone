package railway.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Hashtable;
import java.util.List;
import java.util.stream.Collectors;
import railway.exception.InvalidInputException;
import railway.model.StationStop;
import railway.model.TicketClass;
import railway.model.Train;
import railway.model.TrainSchedule;
import railway.model.TrainType;

/**
 * Service managing train searches, route matching, and availability inquiries.
 * Demonstrates:
 * - Hashtable for thread-safe key-value indexing (CO-4, PrO-11)
 * - Java 8+ Streams and Lambda Expressions (CO-4, LUO-4c)
 * - Method Overloading (CO-2, PrO-4)
 */
public class TrainService {
    private final List<Train> trainList = new ArrayList<>();
    // Demonstrates Hashtable as required by PrO-11 / LUO-4b
    private final Hashtable<String, Train> trainHashtable = new Hashtable<>();
    private final Hashtable<String, TrainSchedule> scheduleHashtable = new Hashtable<>();
    private volatile NetworkCatalogService catalogService;

    public TrainService() {
        seedSampleData();
        seedSchedules();
    }

    private void seedSampleData() {
        addTrain(new Train("DEMO101", "Campus Express", "Bengaluru", "Chennai",
                "06:00 AM", "11:30 AM", 50, 250.0));
        addTrain(new Train("DEMO202", "Student Superfast", "Bengaluru", "Mysuru",
                "07:15 AM", "10:00 AM", 40, 150.0));
        addTrain(new Train("DEMO303", "Project Intercity", "Chennai", "Hyderabad",
                "05:30 AM", "02:00 PM", 35, 450.0));
        addTrain(new Train("DEMO404", "Learning Express", "Mysuru", "Bengaluru",
                "04:00 PM", "06:45 PM", 45, 150.0));
        addTrain(new Train("VB20607", "Vande Bharat Express", "Bengaluru", "Chennai",
                "05:45 AM", "10:15 AM", 52, 550.0, TrainType.VANDE_BHARAT));
    }

    private void seedSchedules() {
        // DEMO101 Schedule
        TrainSchedule s101 = new TrainSchedule("DEMO101", "Campus Express");
        s101.addStop(new StationStop(1, "SBC", "KSR Bengaluru", "--", "06:00 AM", 0, 0, 1));
        s101.addStop(new StationStop(2, "KJM", "Krishnarajapuram", "06:18 AM", "06:20 AM", 2, 14, 1));
        s101.addStop(new StationStop(3, "BWT", "Bangarapet Jn", "07:08 AM", "07:10 AM", 2, 70, 1));
        s101.addStop(new StationStop(4, "KPD", "Katpadi Jn", "09:13 AM", "09:15 AM", 2, 229, 1));
        s101.addStop(new StationStop(5, "AJJ", "Arakkonam Jn", "10:08 AM", "10:10 AM", 2, 290, 1));
        s101.addStop(new StationStop(6, "MAS", "MGR Chennai Central", "11:30 AM", "--", 0, 362, 1));
        addSchedule(s101);

        // VB20607 Schedule (Vande Bharat)
        TrainSchedule svb = new TrainSchedule("VB20607", "Vande Bharat Express");
        svb.addStop(new StationStop(1, "SBC", "KSR Bengaluru", "--", "05:45 AM", 0, 0, 1));
        svb.addStop(new StationStop(2, "KPD", "Katpadi Jn", "08:25 AM", "08:27 AM", 2, 229, 1));
        svb.addStop(new StationStop(3, "MAS", "MGR Chennai Central", "10:15 AM", "--", 0, 362, 1));
        addSchedule(svb);

        // DEMO202 Schedule
        TrainSchedule s202 = new TrainSchedule("DEMO202", "Student Superfast");
        s202.addStop(new StationStop(1, "SBC", "KSR Bengaluru", "--", "07:15 AM", 0, 0, 1));
        s202.addStop(new StationStop(2, "MYA", "Mandya", "08:45 AM", "08:47 AM", 2, 93, 1));
        s202.addStop(new StationStop(3, "MYS", "Mysuru Jn", "10:00 AM", "--", 0, 139, 1));
        addSchedule(s202);

        // DEMO303 Schedule
        TrainSchedule s303 = new TrainSchedule("DEMO303", "Project Intercity");
        s303.addStop(new StationStop(1, "MAS", "MGR Chennai Central", "--", "05:30 AM", 0, 0, 1));
        s303.addStop(new StationStop(2, "NLR", "Nellore", "07:55 AM", "07:57 AM", 2, 176, 1));
        s303.addStop(new StationStop(3, "BZA", "Vijayawada Jn", "10:40 AM", "10:50 AM", 10, 431, 1));
        s303.addStop(new StationStop(4, "WL", "Warangal", "12:35 PM", "12:37 PM", 2, 639, 1));
        s303.addStop(new StationStop(5, "HYB", "Hyderabad Deccan", "02:00 PM", "--", 0, 790, 1));
        addSchedule(s303);

        // DEMO404 Schedule
        TrainSchedule s404 = new TrainSchedule("DEMO404", "Learning Express");
        s404.addStop(new StationStop(1, "MYS", "Mysuru Jn", "--", "04:00 PM", 0, 0, 1));
        s404.addStop(new StationStop(2, "MYA", "Mandya", "04:42 PM", "04:44 PM", 2, 46, 1));
        s404.addStop(new StationStop(3, "KGI", "Kengeri", "06:10 PM", "06:12 PM", 2, 127, 1));
        s404.addStop(new StationStop(4, "SBC", "KSR Bengaluru", "06:45 PM", "--", 0, 139, 1));
        addSchedule(s404);
    }

    public synchronized void addSchedule(TrainSchedule schedule) {
        if (schedule != null) {
            scheduleHashtable.put(schedule.getTrainNumber().toUpperCase(), schedule);
        }
    }

    public void setCatalogService(NetworkCatalogService catalogService) {
        this.catalogService = catalogService;
    }

    public NetworkCatalogService getCatalogService() {
        return catalogService;
    }

    public TrainSchedule getTrainSchedule(String trainNumber) {
        if (trainNumber == null) return null;
        String key = trainNumber.trim().toUpperCase();
        TrainSchedule existing = scheduleHashtable.get(key);
        if (existing != null) {
            return existing;
        }
        if (catalogService != null) {
            catalogService.ensureTrainMaterialized(key);
            return scheduleHashtable.get(key);
        }
        return null;
    }

    /**
     * Returns an unmodifiable list of all registered train schedules sorted by train number.
     */
    public List<TrainSchedule> getAllSchedules() {
        return scheduleHashtable.values().stream()
                .sorted(Comparator.comparing(TrainSchedule::getTrainNumber))
                .collect(Collectors.collectingAndThen(Collectors.toList(), Collections::unmodifiableList));
    }

    public synchronized void addTrain(Train train) {
        if (train != null) {
            trainList.add(train);
            trainHashtable.put(train.getNumber().toUpperCase(), train);
        }
    }

    public List<Train> getAllTrains() {
        // Lambda sorting by train number
        return trainList.stream()
                .sorted(Comparator.comparing(Train::getNumber))
                .collect(Collectors.collectingAndThen(Collectors.toList(), Collections::unmodifiableList));
    }

    /**
     * Finds a train in O(1) time using Hashtable.
     * Demonstrates PrO-11 (Managing Hash table for storing and accessing data).
     */
    public Train getRegisteredTrainByNumber(String trainNumber) {
        if (trainNumber == null) {
            return null;
        }
        return trainHashtable.get(trainNumber.trim().toUpperCase());
    }

    public Train getTrainByNumber(String trainNumber) {
        if (trainNumber == null) {
            return null;
        }
        String key = trainNumber.trim().toUpperCase();
        Train existing = trainHashtable.get(key);
        if (existing != null) {
            return existing;
        }
        if (catalogService != null) {
            return catalogService.ensureTrainMaterialized(key);
        }
        return null;
    }

    /**
     * Searches for trains matching source and destination.
     * Demonstrates Lambda Expressions, Streams (LUO-4c), and Method Overloading (PrO-4).
     */
    public List<Train> searchTrains(String source, String destination) throws InvalidInputException {
        validateRoute(source, destination);

        // Demonstrates Java Lambda Expressions & Stream filtering
        return trainList.stream()
                .filter(train -> train.matchesRoute(source, destination))
                .sorted(Comparator.comparingDouble(Train::getBaseFare))
                .collect(Collectors.toList());
    }

    /**
     * Searches for trains matching source and destination with a specific ticket class preference.
     * Demonstrates Method Overloading (Signature 2).
     */
    public List<Train> searchTrains(String source, String destination, TicketClass ticketClass) throws InvalidInputException {
        List<Train> baseMatches = searchTrains(source, destination);
        if (ticketClass == null) {
            return baseMatches;
        }

        // Demonstrates Lambda filter for seat availability
        return baseMatches.stream()
                .filter(t -> t.getAvailableSeats() > 0)
                .collect(Collectors.toList());
    }

    /**
     * Filters trains by their TrainType classification (e.g., VANDE_BHARAT, SHATABDI).
     */
    public List<Train> getTrainsByType(TrainType trainType) {
        if (trainType == null) {
            return getAllTrains();
        }
        return trainList.stream()
                .filter(t -> t.getTrainType() == trainType)
                .sorted(Comparator.comparing(Train::getNumber))
                .collect(Collectors.toList());
    }

    /**
     * Filters trains by TrainType and optionally restricts to trains with available seats.
     */
    public List<Train> getTrainsByType(TrainType trainType, boolean onlyAvailable) {
        return getTrainsByType(trainType).stream()
                .filter(t -> !onlyAvailable || t.getAvailableSeats() > 0)
                .collect(Collectors.toList());
    }

    /**
     * Returns true if a train with the given number exists in the registry.
     */
    public boolean hasTrain(String trainNumber) {
        return getTrainByNumber(trainNumber) != null;
    }

    /**
     * Returns the total number of trains registered in the timetable.
     */
    public int getTrainCount() {
        return trainList.size();
    }

    /**
     * Returns the number of registered trains matching {@code trainType} (or total trains if {@code null}).
     */
    public int getTrainCountByType(TrainType trainType) {
        if (trainType == null) {
            return trainList.size();
        }
        return (int) trainList.stream()
                .filter(t -> t.getTrainType() == trainType)
                .count();
    }

    /**
     * Returns the average base fare across all registered trains rounded to 2 decimals, or {@code 0.0} if empty.
     */
    public double getAverageBaseFare() {
        if (trainList.isEmpty()) {
            return 0.0;
        }
        double avg = trainList.stream().mapToDouble(Train::getBaseFare).average().orElse(0.0);
        return Math.round(avg * 100.0) / 100.0;
    }

    /**
     * Finds all trains whose scheduled stops match the given station code or name.
     */
    public List<Train> searchTrainsByStation(String stationQuery) {
        if (stationQuery == null || stationQuery.trim().isEmpty()) {
            return Collections.emptyList();
        }
        String query = stationQuery.trim();
        return scheduleHashtable.values().stream()
                .filter(s -> s.findStopByCode(query) != null || s.findStopByName(query) != null)
                .map(s -> getTrainByNumber(s.getTrainNumber()))
                .filter(t -> t != null)
                .sorted(Comparator.comparing(Train::getNumber))
                .collect(Collectors.toList());
    }

    /**
     * Finds registered trains whose schedule connects {@code fromStation} to {@code toStation}
     * in forward itinerary order (including intermediate corridors).
     */
    public List<Train> searchTrainsStoppingBetween(String fromStation, String toStation) {
        if (fromStation == null || fromStation.trim().isEmpty()
                || toStation == null || toStation.trim().isEmpty()
                || fromStation.trim().equalsIgnoreCase(toStation.trim())) {
            return Collections.emptyList();
        }
        String from = fromStation.trim();
        String to = toStation.trim();
        return scheduleHashtable.values().stream()
                .filter(s -> s.getStopsBetween(from, to).size() >= 2)
                .map(s -> getTrainByNumber(s.getTrainNumber()))
                .filter(t -> t != null)
                .sorted(Comparator.comparing(Train::getNumber))
                .collect(Collectors.toList());
    }

    /**
     * Returns remaining seats for a train number, or -1 if train does not exist.
     */
    public int getRemainingSeats(String trainNumber) {
        Train train = getTrainByNumber(trainNumber);
        return (train != null) ? train.getAvailableSeats() : -1;
    }

    /**
     * Returns the fastest train service based on {@link TrainType#getSpeedFactor()}, or null if none registered.
     */
    public Train getFastestTrain() {
        return trainList.stream()
                .max(Comparator.comparingDouble((Train t) -> t.getTrainType().getSpeedFactor())
                        .thenComparing(Train::getNumber))
                .orElse(null);
    }

    /**
     * Returns the most affordable train service by base fare, or null if none registered.
     */
    public Train getCheapestTrain() {
        return trainList.stream()
                .min(Comparator.comparingDouble(Train::getBaseFare)
                        .thenComparing(Train::getNumber))
                .orElse(null);
    }

    /**
     * Returns total remaining seats summed across all registered trains.
     */
    public int getTotalAvailableSeatsAcrossNetwork() {
        return trainList.stream().mapToInt(Train::getAvailableSeats).sum();
    }

    /**
     * Returns total physical seat capacity summed across all registered trains.
     */
    public int getTotalSeatCapacityAcrossNetwork() {
        return trainList.stream().mapToInt(Train::getTotalSeats).sum();
    }

    /**
     * Returns total reserved/booked seats summed across all registered trains.
     */
    public int getTotalBookedSeatsAcrossNetwork() {
        return Math.max(0, getTotalSeatCapacityAcrossNetwork() - getTotalAvailableSeatsAcrossNetwork());
    }

    /**
     * Returns all registered trains currently in low-availability status (&gt;0 and &lt;=20% seats left),
     * sorted by train number.
     */
    public List<Train> getLowAvailabilityTrains() {
        return trainList.stream()
                .filter(Train::isLowAvailability)
                .sorted(Comparator.comparing(Train::getNumber))
                .collect(Collectors.toList());
    }

    /**
     * Returns the count of registered train schedules in the schedule index.
     */
    public int getScheduleCount() {
        return scheduleHashtable.size();
    }

    /**
     * Returns total scheduled route distance in kilometers for a train, or -1 if no schedule is available.
     */
    public int getTrainScheduleDistance(String trainNumber) {
        TrainSchedule schedule = getTrainSchedule(trainNumber);
        return schedule != null ? schedule.getTotalDistanceKm() : -1;
    }

    /**
     * Returns true if a registered timetable exists for the given train number.
     */
    public boolean hasSchedule(String trainNumber) {
        return getTrainSchedule(trainNumber) != null;
    }

    /**
     * Returns all registered trains that currently have at least one seat available, sorted by train number.
     */
    public List<Train> getTrainsWithAvailableSeats() {
        return trainList.stream()
                .filter(t -> t.getAvailableSeats() > 0)
                .sorted(Comparator.comparing(Train::getNumber))
                .collect(Collectors.toList());
    }

    /**
     * Returns all registered trains that currently have zero available seats (waiting list active), sorted by train number.
     */
    public List<Train> getFullTrains() {
        return trainList.stream()
                .filter(Train::isFull)
                .sorted(Comparator.comparing(Train::getNumber))
                .collect(Collectors.toList());
    }

    /**
     * Returns a concise single-line summary for a train number, or {@code null} if unknown.
     */
    public String getTrainSummaryLine(String trainNumber) {
        Train train = getTrainByNumber(trainNumber);
        if (train == null) {
            return null;
        }
        return String.format("%s | %s (%s) | Seats: %s | %s",
                train.getNumber(), train.getName(), train.getRouteSummary(),
                train.getSeatRatioLabel(), train.getBaseFareLabel());
    }

    /**
     * Returns overall network seat occupancy percentage (0 to 100) across all registered trains.
     */
    public int getNetworkOccupancyPercent() {
        int totalCap = getTotalSeatCapacityAcrossNetwork();
        if (totalCap <= 0) {
            return 0;
        }
        int booked = Math.max(0, totalCap - getTotalAvailableSeatsAcrossNetwork());
        return (int) Math.round((booked * 100.0) / totalCap);
    }

    /**
     * Returns an unmodifiable list of all registered trains sorted by base fare.
     */
    public List<Train> getTrainsSortedByFare(boolean ascending) {
        Comparator<Train> cmp = Comparator.comparingDouble(Train::getBaseFare);
        if (!ascending) {
            cmp = cmp.reversed();
        }
        return trainList.stream()
                .sorted(cmp.thenComparing(Train::getNumber))
                .collect(Collectors.collectingAndThen(Collectors.toList(), Collections::unmodifiableList));
    }

    /**
     * Returns all trains whose origin or destination matches {@code stationQuery} (case-insensitive),
     * sorted by train number.
     */
    public List<Train> getTrainsByEndpoint(String stationQuery) {
        if (stationQuery == null || stationQuery.trim().isEmpty()) {
            return Collections.emptyList();
        }
        return trainList.stream()
                .filter(t -> t.matchesEndpoint(stationQuery))
                .sorted(Comparator.comparing(Train::getNumber))
                .collect(Collectors.toList());
    }

    /**
     * Returns an unmodifiable list of registered trains that have an associated {@link TrainSchedule},
     * sorted by train number.
     */
    public List<Train> getTrainsWithSchedules() {
        return trainList.stream()
                .filter(t -> scheduleHashtable.containsKey(t.getNumber().toUpperCase()))
                .sorted(Comparator.comparing(Train::getNumber))
                .collect(Collectors.collectingAndThen(Collectors.toList(), Collections::unmodifiableList));
    }

    /**
     * Returns the average route distance in kilometers across all registered schedules,
     * or {@code 0.0} when no schedules are loaded.
     */
    public double getAverageScheduleDistanceKm() {
        if (scheduleHashtable.isEmpty()) {
            return 0.0;
        }
        double avg = scheduleHashtable.values().stream()
                .mapToInt(TrainSchedule::getTotalDistanceKm)
                .average()
                .orElse(0.0);
        return Math.round(avg * 100.0) / 100.0;
    }

    private void validateRoute(String source, String destination) throws InvalidInputException {
        if (source == null || source.trim().isEmpty()) {
            throw new InvalidInputException("Source station cannot be empty or blank.");
        }
        if (destination == null || destination.trim().isEmpty()) {
            throw new InvalidInputException("Destination station cannot be empty or blank.");
        }
        if (source.trim().equalsIgnoreCase(destination.trim())) {
            throw new InvalidInputException("Source and destination stations cannot be identical.");
        }
    }
}
