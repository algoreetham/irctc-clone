package railway.service;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import railway.model.InterchangeRoute;
import railway.model.StationInfo;

/**
 * Multi-modal transport service covering Flights (OpenFlights + MMT), Buses (RTC + Volvo),
 * 8 Indian Metro networks (Dijkstra shortest-path with line interchanges), and Cab fare/booking.
 */
public class MultiModalService {
    private static final AtomicInteger REF_COUNTER = new AtomicInteger(5000);
    private static final DateTimeFormatter ISO_FMT = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final String dbUrl;
    private final NetworkCatalogService catalogService;

    public static class FlightOption {
        public final String flightCode;
        public final String airlineName;
        public final String sourceIata;
        public final String sourceCity;
        public final String destIata;
        public final String destCity;
        public final String departure24h;
        public final String arrival24h;
        public final int durationMinutes;
        public final double economyFare;
        public final double businessFare;
        public final int stops;
        public final String viaIata;

        public FlightOption(String flightCode, String airlineName, String sourceIata, String sourceCity,
                            String destIata, String destCity, String departure24h, String arrival24h,
                            int durationMinutes, double economyFare, double businessFare, int stops, String viaIata) {
            this.flightCode = flightCode;
            this.airlineName = airlineName;
            this.sourceIata = sourceIata;
            this.sourceCity = sourceCity;
            this.destIata = destIata;
            this.destCity = destCity;
            this.departure24h = departure24h;
            this.arrival24h = arrival24h;
            this.durationMinutes = durationMinutes;
            this.economyFare = economyFare;
            this.businessFare = businessFare;
            this.stops = stops;
            this.viaIata = viaIata;
        }

        /**
         * Returns true if this flight operates non-stop between origin and destination.
         */
        public boolean isNonStop() {
            return stops == 0;
        }

        /**
         * Formats flight duration as a readable string (e.g., {@code "2h 15m"}).
         */
        public String getFormattedDuration() {
            return formatDurationMinutes(durationMinutes);
        }
    }

    public static class BusOption {
        public final String busId;
        public final String operator;
        public final String busType;
        public final String sourceCity;
        public final String destCity;
        public final String departure24h;
        public final String arrival24h;
        public final int durationMinutes;
        public final int distanceKm;
        public final double fare;
        public final int availableSeats;
        public final String amenities;
        public final String boardingPoints;
        public final String droppingPoints;

        public BusOption(String busId, String operator, String busType, String sourceCity, String destCity,
                         String departure24h, String arrival24h, int durationMinutes, int distanceKm,
                         double fare, int availableSeats, String amenities, String boardingPoints, String droppingPoints) {
            this.busId = busId;
            this.operator = operator;
            this.busType = busType;
            this.sourceCity = sourceCity;
            this.destCity = destCity;
            this.departure24h = departure24h;
            this.arrival24h = arrival24h;
            this.durationMinutes = durationMinutes;
            this.distanceKm = distanceKm;
            this.fare = fare;
            this.availableSeats = availableSeats;
            this.amenities = amenities;
            this.boardingPoints = boardingPoints;
            this.droppingPoints = droppingPoints;
        }

        /**
         * Returns true if at least one seat or berth is currently available on this bus.
         */
        public boolean isAvailable() {
            return availableSeats > 0;
        }

        /**
         * Formats bus duration as a readable string (e.g., {@code "6h 30m"}).
         */
        public String getFormattedDuration() {
            return formatDurationMinutes(durationMinutes);
        }
    }

    public static class MetroLeg {
        public final String lineName;
        public final String fromStation;
        public final String toStation;
        public final int stops;
        public final double minutes;

        public MetroLeg(String lineName, String fromStation, String toStation, int stops, double minutes) {
            this.lineName = lineName;
            this.fromStation = fromStation;
            this.toStation = toStation;
            this.stops = stops;
            this.minutes = minutes;
        }

        /**
         * Formats this leg's travel time rounded up to the nearest minute (e.g., {@code "14m"}).
         */
        public String getFormattedDuration() {
            return formatDurationMinutes((int) Math.ceil(Math.max(0.0, minutes)));
        }
    }

    public static class MetroRouteResult {
        public final String city;
        public final String fromStation;
        public final String toStation;
        public final int totalStations;
        public final int interchanges;
        public final int estimatedMinutes;
        public final double distanceKm;
        public final double fare;
        public final List<String> stationPath;
        public final List<MetroLeg> legs;

        public MetroRouteResult(String city, String fromStation, String toStation, int totalStations,
                                int interchanges, int estimatedMinutes, double distanceKm, double fare,
                                List<String> stationPath, List<MetroLeg> legs) {
            this.city = city;
            this.fromStation = fromStation;
            this.toStation = toStation;
            this.totalStations = totalStations;
            this.interchanges = interchanges;
            this.estimatedMinutes = estimatedMinutes;
            this.distanceKm = distanceKm;
            this.fare = fare;
            this.stationPath = stationPath;
            this.legs = legs;
        }

        /**
         * Returns true if this metro route requires zero line interchanges.
         */
        public boolean isDirectLine() {
            return interchanges == 0;
        }

        /**
         * Formats estimated metro travel time as a readable string.
         */
        public String getFormattedDuration() {
            return formatDurationMinutes(estimatedMinutes);
        }
    }

    public static class CabEstimate {
        public final String fromLabel;
        public final String toLabel;
        public final String vehicleType;
        public final double distanceKm;
        public final int estimatedMinutes;
        public final double baseFare;
        public final double distanceCharge;
        public final double totalFare;
        public final String pickupType;

        public CabEstimate(String fromLabel, String toLabel, String vehicleType, double distanceKm,
                           int estimatedMinutes, double baseFare, double distanceCharge,
                           double totalFare, String pickupType) {
            this.fromLabel = fromLabel;
            this.toLabel = toLabel;
            this.vehicleType = vehicleType;
            this.distanceKm = distanceKm;
            this.estimatedMinutes = estimatedMinutes;
            this.baseFare = baseFare;
            this.distanceCharge = distanceCharge;
            this.totalFare = totalFare;
            this.pickupType = pickupType;
        }

        /**
         * Returns the effective per-kilometer distance rate charged for this cab trip.
         */
        public double getEffectiveRatePerKm() {
            if (distanceKm <= 0.0) {
                return 0.0;
            }
            return Math.round((distanceCharge / distanceKm) * 100.0) / 100.0;
        }

        /**
         * Formats estimated cab journey duration as a readable string.
         */
        public String getFormattedDuration() {
            return formatDurationMinutes(estimatedMinutes);
        }
    }

    public static class MultiModalBooking {
        public final String bookingRef;
        public final String mode;
        public final String title;
        public final String source;
        public final String destination;
        public final String travelDate;
        public final String passengerName;
        public final String detailsJson;
        public final double fare;
        public final String status;
        public final String createdAt;

        public MultiModalBooking(String bookingRef, String mode, String title, String source, String destination,
                                 String travelDate, String passengerName, String detailsJson,
                                 double fare, String status, String createdAt) {
            this.bookingRef = bookingRef;
            this.mode = mode;
            this.title = title;
            this.source = source;
            this.destination = destination;
            this.travelDate = travelDate;
            this.passengerName = passengerName;
            this.detailsJson = detailsJson;
            this.fare = fare;
            this.status = status;
            this.createdAt = createdAt;
        }

        /**
         * Returns true when this multi-modal booking has status {@code CONFIRMED}.
         */
        public boolean isConfirmed() {
            return "CONFIRMED".equalsIgnoreCase(status);
        }

        /**
         * Returns a concise display badge label for the transport mode.
         */
        public String getModeBadge() {
            if (mode == null) {
                return "TRANSIT";
            }
            switch (mode.trim().toUpperCase()) {
                case "FLIGHT": return "AIR";
                case "METRO": return "METRO";
                case "CAB": return "CAB";
                case "HOTEL": return "STAY";
                case "INTERCHANGE_TRAIN": return "RAIL+";
                case "BUS": return "BUS";
                default: return mode.trim().toUpperCase();
            }
        }
    }

    public MultiModalService(String dbUrl, NetworkCatalogService catalogService) {
        this.dbUrl = dbUrl;
        this.catalogService = catalogService;
        ensureTable();
    }

    private void ensureTable() {
        try (Connection conn = DriverManager.getConnection(dbUrl);
             Statement stmt = conn.createStatement()) {
            stmt.executeUpdate(
                    "CREATE TABLE IF NOT EXISTS multimodal_bookings (" +
                    "booking_ref TEXT PRIMARY KEY, mode TEXT NOT NULL, title TEXT NOT NULL, " +
                    "source TEXT, destination TEXT, travel_date TEXT, passenger_name TEXT NOT NULL, " +
                    "details_json TEXT, fare REAL NOT NULL, status TEXT NOT NULL, created_at TEXT NOT NULL)");
            try (ResultSet rs = stmt.executeQuery("SELECT booking_ref FROM multimodal_bookings")) {
                while (rs.next()) {
                    String ref = rs.getString(1);
                    if (ref != null && ref.contains("-")) {
                        try {
                            int n = Integer.parseInt(ref.substring(ref.indexOf('-') + 1).trim());
                            REF_COUNTER.updateAndGet(cur -> Math.max(cur, n));
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
            }
        } catch (Exception ex) {
            System.err.println("[MultiModal Warning] DB init notice: " + ex.getMessage());
        }
    }

    public List<FlightOption> searchFlights(String sourceQuery, String destQuery) {
        List<FlightOption> results = new ArrayList<>();
        String srcNorm = normalizeCityQuery(sourceQuery);
        String dstNorm = normalizeCityQuery(destQuery);
        if (srcNorm.isEmpty() || dstNorm.isEmpty()) {
            return results;
        }
        try (Connection conn = DriverManager.getConnection(dbUrl)) {
            String srcIata = resolveAirportIata(conn, srcNorm);
            String dstIata = resolveAirportIata(conn, dstNorm);
            if (srcIata == null || dstIata == null || srcIata.equals(dstIata)) {
                return results;
            }
            String sql = "SELECT airline_name, flight_code, source_iata, source_city, dest_iata, dest_city, " +
                         "departure_24h, arrival_24h, duration_minutes, economy_fare, business_fare " +
                         "FROM flight_routes WHERE source_iata = ? AND dest_iata = ? ORDER BY economy_fare ASC LIMIT 25";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, srcIata);
                ps.setString(2, dstIata);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        results.add(new FlightOption(
                                rs.getString("flight_code"),
                                rs.getString("airline_name"),
                                rs.getString("source_iata"),
                                rs.getString("source_city"),
                                rs.getString("dest_iata"),
                                rs.getString("dest_city"),
                                rs.getString("departure_24h"),
                                rs.getString("arrival_24h"),
                                rs.getInt("duration_minutes"),
                                rs.getDouble("economy_fare"),
                                rs.getDouble("business_fare"),
                                0, ""
                        ));
                    }
                }
            }

            // 1-stop connecting flights via major hubs if direct flights are sparse
            if (results.size() < 3) {
                String hopSql = "SELECT f1.airline_name, f1.flight_code, f1.source_iata, f1.source_city, " +
                        "f1.dest_iata AS hub_iata, f1.departure_24h, f2.arrival_24h, f2.dest_iata, f2.dest_city, " +
                        "(f1.duration_minutes + f2.duration_minutes + 75) AS total_dur, " +
                        "ROUND((f1.economy_fare + f2.economy_fare) * 0.92, 2) AS combo_econ, " +
                        "ROUND((f1.business_fare + f2.business_fare) * 0.92, 2) AS combo_biz " +
                        "FROM flight_routes f1 JOIN flight_routes f2 ON f1.dest_iata = f2.source_iata " +
                        "WHERE f1.source_iata = ? AND f2.dest_iata = ? AND f1.dest_iata IN ('DEL','BOM','BLR','HYD','MAA','CCU') " +
                        "ORDER BY combo_econ ASC LIMIT 8";
                try (PreparedStatement ps = conn.prepareStatement(hopSql)) {
                    ps.setString(1, srcIata);
                    ps.setString(2, dstIata);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            results.add(new FlightOption(
                                    rs.getString("flight_code"),
                                    rs.getString("airline_name"),
                                    rs.getString("source_iata"),
                                    rs.getString("source_city"),
                                    rs.getString("dest_iata"),
                                    rs.getString("dest_city"),
                                    rs.getString("departure_24h"),
                                    rs.getString("arrival_24h"),
                                    rs.getInt("total_dur"),
                                    rs.getDouble("combo_econ"),
                                    rs.getDouble("combo_biz"),
                                    1, rs.getString("hub_iata")
                            ));
                        }
                    }
                }
            }
        } catch (Exception ex) {
            System.err.println("[MultiModal Flight Warning] " + ex.getMessage());
        }
        return results;
    }

    public List<BusOption> searchBuses(String sourceQuery, String destQuery) {
        List<BusOption> results = new ArrayList<>();
        String srcNorm = normalizeCityQuery(sourceQuery);
        String dstNorm = normalizeCityQuery(destQuery);
        if (srcNorm.isEmpty() || dstNorm.isEmpty()) {
            return results;
        }
        try (Connection conn = DriverManager.getConnection(dbUrl)) {
            String sql = "SELECT bus_id, operator, bus_type, source_city, dest_city, departure_24h, arrival_24h, " +
                         "duration_minutes, distance_km, fare, total_seats, amenities, boarding_points, dropping_points " +
                         "FROM bus_routes WHERE (UPPER(source_code) = ? OR LOWER(source_city) LIKE ?) " +
                         "AND (UPPER(dest_code) = ? OR LOWER(dest_city) LIKE ?) ORDER BY fare ASC";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, srcNorm.toUpperCase());
                ps.setString(2, "%" + srcNorm.toLowerCase() + "%");
                ps.setString(3, dstNorm.toUpperCase());
                ps.setString(4, "%" + dstNorm.toLowerCase() + "%");
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        results.add(new BusOption(
                                rs.getString("bus_id"),
                                rs.getString("operator"),
                                rs.getString("bus_type"),
                                rs.getString("source_city"),
                                rs.getString("dest_city"),
                                rs.getString("departure_24h"),
                                rs.getString("arrival_24h"),
                                rs.getInt("duration_minutes"),
                                rs.getInt("distance_km"),
                                rs.getDouble("fare"),
                                rs.getInt("total_seats"),
                                rs.getString("amenities"),
                                rs.getString("boarding_points"),
                                rs.getString("dropping_points")
                        ));
                    }
                }
            }
        } catch (Exception ex) {
            System.err.println("[MultiModal Bus Warning] " + ex.getMessage());
        }

        // Dynamic state-RTC highway corridor synthesis for any of the 8,990+ station pairs within 1,000 km
        if (results.isEmpty() && catalogService != null && catalogService.isLoaded()) {
            StationInfo s1 = firstResolvedStation(sourceQuery);
            StationInfo s2 = firstResolvedStation(destQuery);
            if (s1 != null && s2 != null && !s1.getCode().equals(s2.getCode())) {
                double airDist = s1.distanceKmTo(s2);
                int roadKm = (airDist > 0) ? Math.max(35, (int) Math.round(airDist * 1.25)) : 220;
                if (roadKm <= 1100) {
                    int durMin = Math.max(60, (int) Math.round((roadKm / 52.0) * 60));
                    String sCity = s1.getCity().isEmpty() ? s1.getName() : s1.getCity();
                    String dCity = s2.getCity().isEmpty() ? s2.getName() : s2.getCity();
                    results.add(new BusOption("RTC-" + s1.getCode() + s2.getCode() + "1",
                            "State RTC Express", "AC Seater (2+2)", sCity, dCity,
                            "07:00", addMinutes24h("07:00", durMin), durMin, roadKm,
                            Math.round(Math.max(120.0, roadKm * 1.65)), 40,
                            "AC,Pushback,Luggage Bay",
                            sCity + " Central Bus Stand", dCity + " Main Bus Terminal"));
                    results.add(new BusOption("VLV-" + s1.getCode() + s2.getCode() + "2",
                            "National Volvo Multi-Axle", "AC Sleeper (2+1)", sCity, dCity,
                            "21:45", addMinutes24h("21:45", durMin), durMin, roadKm,
                            Math.round(Math.max(280.0, roadKm * 2.45)), 30,
                            "AC Sleeper,WiFi,Blanket,Charging",
                            sCity + " Railway Junction", dCity + " City Center"));
                }
            }
        }
        return results;
    }

    public List<String> getMetroCities() {
        List<String> cities = new ArrayList<>();
        try (Connection conn = DriverManager.getConnection(dbUrl);
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT DISTINCT city FROM metro_stations ORDER BY city")) {
            while (rs.next()) {
                cities.add(rs.getString(1));
            }
        } catch (Exception ignored) {
        }
        return cities;
    }

    public List<Map<String, String>> getMetroStations(String city) {
        List<Map<String, String>> list = new ArrayList<>();
        if (city == null || city.trim().isEmpty()) return list;
        try (Connection conn = DriverManager.getConnection(dbUrl);
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT station_name, lines_csv, layout FROM metro_stations WHERE LOWER(city) = ? ORDER BY station_name")) {
            ps.setString(1, normalizeCityQuery(city).toLowerCase());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, String> m = new LinkedHashMap<>();
                    m.put("name", rs.getString("station_name"));
                    m.put("lines", rs.getString("lines_csv"));
                    m.put("layout", rs.getString("layout"));
                    list.add(m);
                }
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    /**
     * Dijkstra shortest path across Indian Metro graphs with line-change detection.
     */
    public MetroRouteResult findMetroRoute(String city, String fromQuery, String toQuery) {
        String cityNorm = normalizeCityQuery(city);
        if (cityNorm.isEmpty() || fromQuery == null || toQuery == null) return null;

        Map<String, List<MetroEdge>> graph = new HashMap<>();
        List<String> allNames = new ArrayList<>();
        try (Connection conn = DriverManager.getConnection(dbUrl)) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT station_name FROM metro_stations WHERE LOWER(city) = ?")) {
                ps.setString(1, cityNorm.toLowerCase());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) allNames.add(rs.getString(1));
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT from_station, to_station, line_name, distance_m, travel_minutes FROM metro_edges WHERE LOWER(city) = ?")) {
                ps.setString(1, cityNorm.toLowerCase());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String u = rs.getString("from_station");
                        String v = rs.getString("to_station");
                        String ln = rs.getString("line_name");
                        int dm = rs.getInt("distance_m");
                        double tm = rs.getDouble("travel_minutes");
                        graph.computeIfAbsent(u, k -> new ArrayList<>()).add(new MetroEdge(v, ln, dm, tm));
                    }
                }
            }
        } catch (Exception ex) {
            return null;
        }

        String start = matchMetroStation(allNames, fromQuery);
        String end = matchMetroStation(allNames, toQuery);
        if (start == null || end == null || start.equals(end)) {
            return null;
        }

        Map<String, Double> dist = new HashMap<>();
        Map<String, String> prevNode = new HashMap<>();
        Map<String, MetroEdge> prevEdge = new HashMap<>();
        PriorityQueue<String> pq = new PriorityQueue<>(Comparator.comparingDouble(n -> dist.getOrDefault(n, 1e9)));
        Set<String> visited = new HashSet<>();

        dist.put(start, 0.0);
        pq.add(start);

        while (!pq.isEmpty()) {
            String u = pq.poll();
            if (!visited.add(u)) continue;
            if (u.equals(end)) break;
            for (MetroEdge e : graph.getOrDefault(u, Collections.emptyList())) {
                MetroEdge pe = prevEdge.get(u);
                double interchangePenalty = (pe != null && !pe.line.equals(e.line)) ? 4.0 : 0.0;
                double nd = dist.get(u) + e.minutes + interchangePenalty;
                if (nd < dist.getOrDefault(e.to, 1e9)) {
                    dist.put(e.to, nd);
                    prevNode.put(e.to, u);
                    prevEdge.put(e.to, e);
                    pq.add(e.to);
                }
            }
        }

        if (!prevNode.containsKey(end)) {
            return null;
        }

        List<String> path = new ArrayList<>();
        List<MetroEdge> edges = new ArrayList<>();
        String cur = end;
        while (cur != null) {
            path.add(cur);
            MetroEdge pe = prevEdge.get(cur);
            if (pe != null) edges.add(pe);
            cur = prevNode.get(cur);
        }
        Collections.reverse(path);
        Collections.reverse(edges);

        List<MetroLeg> legs = new ArrayList<>();
        int totalMeters = 0;
        double totalMin = 0;
        int interchanges = 0;
        if (!edges.isEmpty()) {
            String curLine = edges.get(0).line;
            String legStart = path.get(0);
            int legStops = 0;
            double legMin = 0;
            for (int i = 0; i < edges.size(); i++) {
                MetroEdge e = edges.get(i);
                totalMeters += e.meters;
                totalMin += e.minutes;
                if (!e.line.equals(curLine)) {
                    legs.add(new MetroLeg(curLine, legStart, path.get(i), legStops, Math.round(legMin * 10.0) / 10.0));
                    interchanges++;
                    curLine = e.line;
                    legStart = path.get(i);
                    legStops = 1;
                    legMin = e.minutes + 4.0;
                    totalMin += 4.0;
                } else {
                    legStops++;
                    legMin += e.minutes;
                }
            }
            legs.add(new MetroLeg(curLine, legStart, path.get(path.size() - 1), legStops, Math.round(legMin * 10.0) / 10.0));
        }

        double distKm = Math.round((totalMeters / 1000.0) * 10.0) / 10.0;
        double fare = (distKm <= 2) ? 10 : (distKm <= 5 ? 20 : (distKm <= 12 ? 30 : (distKm <= 21 ? 40 : (distKm <= 32 ? 50 : 60))));
        return new MetroRouteResult(cityNorm, start, end, path.size(), interchanges,
                (int) Math.ceil(totalMin), distKm, fare, path, legs);
    }

    public CabEstimate estimateCab(String fromQuery, String toQuery, String vehicleType) {
        return estimateCab(fromQuery, toQuery, vehicleType, 0.0, 0.0, 0.0, 0.0);
    }

    public CabEstimate estimateCab(String fromQuery, String toQuery, String vehicleType,
                                   double fromLat, double fromLng, double toLat, double toLng) {
        String vehicle = (vehicleType != null && !vehicleType.trim().isEmpty())
                ? vehicleType.trim().toUpperCase() : "SEDAN";
        double distKm = 14.0;
        String fromLabel = fromQuery != null ? fromQuery.trim() : "City Sector";
        String toLabel = toQuery != null ? toQuery.trim() : "Destination Sector";

        boolean hasExactCoords = (fromLat != 0.0 && fromLng != 0.0 && toLat != 0.0 && toLng != 0.0);
        if (hasExactCoords) {
            StationInfo z1 = new StationInfo("Z1", fromLabel, "", "", "", "", fromLat, fromLng, 1, true);
            StationInfo z2 = new StationInfo("Z2", toLabel, "", "", "", "", toLat, toLng, 1, true);
            double airKm = z1.distanceKmTo(z2);
            distKm = Math.max(2.2, Math.round(airKm * 1.28 * 10.0) / 10.0);
        } else {
            StationInfo s1 = firstResolvedStation(fromQuery);
            StationInfo s2 = firstResolvedStation(toQuery);
            if (s1 != null && s2 != null) {
                if (!s1.getCode().equals(s2.getCode())) {
                    double d = s1.distanceKmTo(s2);
                    if (d > 0.5) distKm = Math.round(d * 1.28 * 10.0) / 10.0;
                }
                fromLabel = s1.getName() + " (" + s1.getCode() + ")";
                toLabel = s2.getName() + " (" + s2.getCode() + ")";
            } else if (toQuery != null && toQuery.toLowerCase().contains("airport")) {
                distKm = 28.0;
            } else if (toQuery != null && toQuery.toLowerCase().contains("hotel")) {
                distKm = 6.5;
            }
        }

        double base;
        double perKm;
        switch (vehicle) {
            case "AUTO": base = 30.0; perKm = 13.0; break;
            case "MINI": base = 55.0; perKm = 15.0; break;
            case "EV": base = 65.0; perKm = 16.0; break;
            case "SUV": base = 110.0; perKm = 23.0; break;
            case "SEDAN":
            default: vehicle = "SEDAN"; base = 75.0; perKm = 18.0; break;
        }
        double distCharge = Math.round(distKm * perKm * 100.0) / 100.0;
        double total = Math.round((base + distCharge) * 100.0) / 100.0;
        int etaMin = Math.max(10, (int) Math.round((distKm / 30.0) * 60));
        String pickupType = distKm > 55 ? "Outstation Inter-City Transfer" : "Area-Zoned Metro Cab / OpenStreetMap Dispatch";
        return new CabEstimate(fromLabel, toLabel, vehicle, distKm, etaMin, base, distCharge, total, pickupType);
    }

    public Map<String, Object> compareAllModes(String source, String destination) {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("source", source);
        summary.put("destination", destination);

        List<NetworkCatalogService.DirectTrainResult> direct = (catalogService != null)
                ? catalogService.searchDirectRoutes(source, destination, null, false) : Collections.emptyList();
        List<InterchangeRoute> interchange = (catalogService != null)
                ? catalogService.searchInterchangeRoutes(source, destination, null, false, 45, 480, 5) : Collections.emptyList();
        List<FlightOption> flights = searchFlights(source, destination);
        List<BusOption> buses = searchBuses(source, destination);
        CabEstimate cab = estimateCab(source, destination, "SEDAN");

        summary.put("directTrainCount", direct.size());
        summary.put("bestDirectTrain", direct.isEmpty() ? null : direct.get(0));
        summary.put("interchangeCount", interchange.size());
        summary.put("bestInterchange", interchange.isEmpty() ? null : interchange.get(0));
        summary.put("flightCount", flights.size());
        summary.put("bestFlight", flights.isEmpty() ? null : flights.get(0));
        summary.put("busCount", buses.size());
        summary.put("bestBus", buses.isEmpty() ? null : buses.get(0));
        summary.put("cabEstimate", cab);
        return summary;
    }

    public synchronized MultiModalBooking bookMultiModal(
            String mode, String title, String source, String destination,
            String travelDate, String passengerName, String detailsJson, double fare) {
        String m = (mode != null && !mode.trim().isEmpty()) ? mode.trim().toUpperCase() : "BUS";
        String prefix;
        switch (m) {
            case "FLIGHT": prefix = "FLT-"; break;
            case "METRO": prefix = "MTR-"; break;
            case "CAB": prefix = "CAB-"; break;
            case "HOTEL": prefix = "HTL-"; break;
            case "INTERCHANGE_TRAIN": prefix = "ICT-"; break;
            case "BUS":
            default: prefix = "BUS-"; break;
        }
        String ref = prefix + REF_COUNTER.incrementAndGet();
        String now = LocalDateTime.now().format(ISO_FMT);
        String pName = (passengerName != null && !passengerName.trim().isEmpty()) ? passengerName.trim() : "Guest Traveller";
        String tDate = (travelDate != null && !travelDate.trim().isEmpty()) ? travelDate.trim() : LocalDateTime.now().toLocalDate().toString();
        MultiModalBooking rec = new MultiModalBooking(ref, m, title, source, destination, tDate, pName,
                detailsJson != null ? detailsJson : "{}", Math.round(Math.max(0.0, fare) * 100.0) / 100.0, "CONFIRMED", now);

        try (Connection conn = DriverManager.getConnection(dbUrl);
             PreparedStatement ps = conn.prepareStatement(
                     "INSERT OR REPLACE INTO multimodal_bookings (booking_ref, mode, title, source, destination, travel_date, passenger_name, details_json, fare, status, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setString(1, rec.bookingRef);
            ps.setString(2, rec.mode);
            ps.setString(3, rec.title);
            ps.setString(4, rec.source);
            ps.setString(5, rec.destination);
            ps.setString(6, rec.travelDate);
            ps.setString(7, rec.passengerName);
            ps.setString(8, rec.detailsJson);
            ps.setDouble(9, rec.fare);
            ps.setString(10, rec.status);
            ps.setString(11, rec.createdAt);
            ps.executeUpdate();
        } catch (Exception ex) {
            System.err.println("[MultiModal Booking Warning] " + ex.getMessage());
        }
        return rec;
    }

    public List<MultiModalBooking> getMultiModalBookings(String modeFilter) {
        List<MultiModalBooking> list = new ArrayList<>();
        String sql = (modeFilter != null && !modeFilter.trim().isEmpty() && !"ALL".equalsIgnoreCase(modeFilter))
                ? "SELECT * FROM multimodal_bookings WHERE UPPER(mode) = ? ORDER BY created_at DESC"
                : "SELECT * FROM multimodal_bookings ORDER BY created_at DESC";
        try (Connection conn = DriverManager.getConnection(dbUrl);
             PreparedStatement ps = conn.prepareStatement(sql)) {
            if (sql.contains("WHERE")) {
                ps.setString(1, modeFilter.trim().toUpperCase());
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new MultiModalBooking(
                            rs.getString("booking_ref"),
                            rs.getString("mode"),
                            rs.getString("title"),
                            rs.getString("source"),
                            rs.getString("destination"),
                            rs.getString("travel_date"),
                            rs.getString("passenger_name"),
                            rs.getString("details_json"),
                            rs.getDouble("fare"),
                            rs.getString("status"),
                            rs.getString("created_at")
                    ));
                }
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    private StationInfo firstResolvedStation(String query) {
        if (catalogService == null || query == null || query.trim().isEmpty()) return null;
        Set<String> codes = catalogService.resolveStationCodes(query);
        for (String c : codes) {
            StationInfo si = catalogService.getStation(c);
            if (si != null) return si;
        }
        return null;
    }

    private String resolveAirportIata(Connection conn, String cityOrIata) throws Exception {
        String clean = cityOrIata.trim();
        String lower = clean.toLowerCase();
        Map<String, String> knownIata = new HashMap<>();
        knownIata.put("bengaluru", "BLR");
        knownIata.put("bangalore", "BLR");
        knownIata.put("delhi", "DEL");
        knownIata.put("new delhi", "DEL");
        knownIata.put("mumbai", "BOM");
        knownIata.put("chennai", "MAA");
        knownIata.put("kolkata", "CCU");
        knownIata.put("hyderabad", "HYD");
        knownIata.put("goa", "GOI");
        knownIata.put("kochi", "COK");
        knownIata.put("pune", "PNQ");
        knownIata.put("jaipur", "JAI");
        knownIata.put("ahmedabad", "AMD");
        knownIata.put("lucknow", "LKO");
        knownIata.put("varanasi", "VNS");
        knownIata.put("guwahati", "GAU");
        knownIata.put("mysuru", "MYQ");
        knownIata.put("mysore", "MYQ");
        String mapped = knownIata.get(lower);
        if (mapped != null) {
            try (PreparedStatement ps = conn.prepareStatement("SELECT iata FROM airports WHERE iata = ?")) {
                ps.setString(1, mapped);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return rs.getString(1);
                }
            }
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT iata FROM airports WHERE UPPER(iata) = ? OR LOWER(city) LIKE ? ORDER BY CASE WHEN UPPER(iata) = ? THEN 0 ELSE 1 END LIMIT 1")) {
            ps.setString(1, clean.toUpperCase());
            ps.setString(2, "%" + lower + "%");
            ps.setString(3, clean.toUpperCase());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getString(1);
            }
        }
        return null;
    }

    private static String matchMetroStation(List<String> all, String query) {
        String q = query.trim().toLowerCase();
        for (String s : all) {
            if (s.equalsIgnoreCase(q)) return s;
        }
        for (String s : all) {
            if (s.toLowerCase().contains(q)) return s;
        }
        return null;
    }

    private static String normalizeCityQuery(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.contains("(") && s.endsWith(")")) {
            s = s.substring(0, s.lastIndexOf('(')).trim();
        }
        String low = s.toLowerCase();
        if (low.equals("bangalore") || low.equals("sbc") || low.equals("ksr bengaluru") || low.equals("ypr")) return "Bengaluru";
        if (low.equals("new delhi") || low.equals("ndls") || low.equals("dli") || low.equals("nzm")) return "Delhi";
        if (low.equals("bombay") || low.equals("csmt") || low.equals("bct") || low.equals("ltt")) return "Mumbai";
        if (low.equals("madras") || low.equals("mas") || low.equals("mgr chennai central")) return "Chennai";
        if (low.equals("calcutta") || low.equals("hwh") || low.equals("koaa") || low.equals("sdah")) return "Kolkata";
        if (low.equals("hyb") || low.equals("sc") || low.equals("hyderabad deccan")) return "Hyderabad";
        if (low.equals("mysore") || low.equals("mys")) return "Mysuru";
        if (low.equals("mao")) return "Goa";
        if (low.equals("mnr")) return "Munnar";
        return s;
    }

    public static String formatDurationMinutes(int totalMinutes) {
        int safe = Math.max(0, totalMinutes);
        int hours = safe / 60;
        int mins = safe % 60;
        if (hours == 0) {
            return mins + "m";
        }
        return mins == 0 ? (hours + "h") : (hours + "h " + mins + "m");
    }

    private static String addMinutes24h(String hhmm, int addMin) {
        try {
            String[] p = hhmm.split(":");
            int total = (Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]) + addMin) % 1440;
            return String.format(Locale.ROOT, "%02d:%02d", total / 60, total % 60);
        } catch (Exception ex) {
            return "12:00";
        }
    }

    private static class MetroEdge {
        final String to;
        final String line;
        final int meters;
        final double minutes;

        MetroEdge(String to, String line, int meters, double minutes) {
            this.to = to;
            this.line = line;
            this.meters = meters;
            this.minutes = minutes;
        }
    }
}
