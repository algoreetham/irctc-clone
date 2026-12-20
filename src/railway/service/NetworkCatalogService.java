package railway.service;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import railway.model.CoachLayout;
import railway.model.InterchangeRoute;
import railway.model.StationInfo;
import railway.model.StationStop;
import railway.model.TicketClass;
import railway.model.Train;
import railway.model.TrainSchedule;
import railway.model.TrainType;

/**
 * High-speed hybrid SQLite + in-memory Adjacency Graph engine powering:
 * - 8,990+ real Indian Railway stations autocomplete & coordinate resolution
 * - 5,180+ real Indian Railways trains & 104,000+ passenger halts (24-hour HH:MM)
 * - Segment route matching (A -> B on longer trains) with strict running-day filtering
 * - 1-interchange (2-leg) alternate route finding with same-city hub transfers
 * - Complete Indian Railways coach compositions & bay-by-bay seat maps
 */
public class NetworkCatalogService {

    public static class CatalogTrain {
        public final String number;
        public final String name;
        public final TrainType trainType;
        public final String rawType;
        public final String zone;
        public final String sourceCode;
        public final String sourceName;
        public final String destCode;
        public final String destName;
        public final String departure24h;
        public final String arrival24h;
        public final int durationMinutes;
        public final int distanceKm;
        public final String runningDays;
        public final String runningDaysLabel;
        public final String classesCsv;
        public final String coachComposition;
        public final double baseFare;
        public final int totalSeats;

        public CatalogTrain(String number, String name, TrainType trainType, String rawType, String zone,
                            String sourceCode, String sourceName, String destCode, String destName,
                            String departure24h, String arrival24h, int durationMinutes, int distanceKm,
                            String runningDays, String runningDaysLabel, String classesCsv,
                            String coachComposition, double baseFare, int totalSeats) {
            this.number = number;
            this.name = name;
            this.trainType = trainType;
            this.rawType = rawType;
            this.zone = zone;
            this.sourceCode = sourceCode;
            this.sourceName = sourceName;
            this.destCode = destCode;
            this.destName = destName;
            this.departure24h = departure24h;
            this.arrival24h = arrival24h;
            this.durationMinutes = durationMinutes;
            this.distanceKm = distanceKm;
            this.runningDays = runningDays;
            this.runningDaysLabel = runningDaysLabel;
            this.classesCsv = classesCsv;
            this.coachComposition = coachComposition;
            this.baseFare = baseFare;
            this.totalSeats = totalSeats;
        }

        public boolean runsOnDayIndex(int dayIdx0Mon) {
            if (runningDays == null || runningDays.length() != 7 || dayIdx0Mon < 0 || dayIdx0Mon > 6) {
                return true;
            }
            return runningDays.charAt(dayIdx0Mon) == '1';
        }

        /**
         * Formats the full journey duration in hours and minutes (e.g., {@code "5h 30m"}).
         */
        public String getFormattedDuration() {
            int safe = Math.max(0, durationMinutes);
            int hours = safe / 60;
            int mins = safe % 60;
            if (hours == 0) {
                return mins + "m";
            }
            return mins == 0 ? (hours + "h") : (hours + "h " + mins + "m");
        }

        /**
         * Returns true if this catalog train supports the requested {@link TicketClass}.
         */
        public boolean hasClass(TicketClass tc) {
            if (tc == null || classesCsv == null || classesCsv.trim().isEmpty()) {
                return false;
            }
            for (String token : classesCsv.split(",")) {
                TicketClass parsed = TicketClass.fromString(token.trim());
                if (parsed == tc) {
                    return true;
                }
            }
            return false;
        }
    }

    public static class DirectTrainResult {
        public final Train train;
        public final CatalogTrain catalog;
        public final StationStop boardStop;
        public final StationStop deboardStop;
        public final int segmentDistanceKm;
        public final int segmentDurationMinutes;
        public final double segmentBaseFare;
        public final boolean runsOnRequestedDate;

        public DirectTrainResult(Train train, CatalogTrain catalog, StationStop boardStop, StationStop deboardStop,
                                 int segmentDistanceKm, int segmentDurationMinutes, double segmentBaseFare,
                                 boolean runsOnRequestedDate) {
            this.train = train;
            this.catalog = catalog;
            this.boardStop = boardStop;
            this.deboardStop = deboardStop;
            this.segmentDistanceKm = segmentDistanceKm;
            this.segmentDurationMinutes = segmentDurationMinutes;
            this.segmentBaseFare = segmentBaseFare;
            this.runsOnRequestedDate = runsOnRequestedDate;
        }
    }

    private static class StopRef {
        final String trainNumber;
        final int stopIndex; // 0-based index in stopsByTrain
        final StationStop stop;

        StopRef(String trainNumber, int stopIndex, StationStop stop) {
            this.trainNumber = trainNumber;
            this.stopIndex = stopIndex;
            this.stop = stop;
        }
    }

    private final String dbUrl;
    private final TrainService trainService;
    private final Map<String, StationInfo> stationsByCode = new LinkedHashMap<>();
    private final List<StationInfo> stationsSortedByImportance = new ArrayList<>();
    private final Map<String, List<String>> cityToStationCodes = new HashMap<>();
    private final Map<String, CatalogTrain> trainsByNumber = new LinkedHashMap<>();
    private final Map<String, List<StationStop>> stopsByTrain = new HashMap<>();
    private final Map<String, List<StopRef>> stationStopIndex = new HashMap<>();
    private final Map<String, List<StationInfo>> nearbyHubCache = new HashMap<>();
    private volatile boolean loaded = false;

    public NetworkCatalogService(String dbUrl, TrainService trainService) {
        this.dbUrl = dbUrl;
        this.trainService = trainService;
        loadCatalog();
    }

    private void loadCatalog() {
        long start = System.currentTimeMillis();
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (Throwable t) {
            System.err.println("[NetworkCatalog] SQLite JDBC driver unavailable; running with base trains only.");
            return;
        }

        try (Connection conn = DriverManager.getConnection(dbUrl);
             Statement stmt = conn.createStatement()) {

            // Check if catalog tables exist
            try (ResultSet chk = stmt.executeQuery("SELECT name FROM sqlite_master WHERE type='table' AND name='stations'")) {
                if (!chk.next()) {
                    return;
                }
            }

            try (ResultSet rs = stmt.executeQuery(
                    "SELECT code, name, city, state, zone, address, lat, lng, halt_count, is_major FROM stations")) {
                while (rs.next()) {
                    StationInfo st = new StationInfo(
                            rs.getString("code"),
                            rs.getString("name"),
                            rs.getString("city"),
                            rs.getString("state"),
                            rs.getString("zone"),
                            rs.getString("address"),
                            rs.getDouble("lat"),
                            rs.getDouble("lng"),
                            rs.getInt("halt_count"),
                            rs.getInt("is_major") == 1
                    );
                    stationsByCode.put(st.getCode(), st);
                    stationsSortedByImportance.add(st);
                    if (!st.getCity().isEmpty()) {
                        cityToStationCodes.computeIfAbsent(st.getCity().toLowerCase(), k -> new ArrayList<>()).add(st.getCode());
                    }
                }
            }
            stationsSortedByImportance.sort(Comparator.comparingInt(StationInfo::getHaltCount).reversed()
                    .thenComparing(StationInfo::getName));

            try (ResultSet rs = stmt.executeQuery(
                    "SELECT number, name, train_type, raw_type, zone, source_code, source_name, dest_code, dest_name, " +
                    "departure_24h, arrival_24h, duration_minutes, distance_km, running_days, running_days_label, " +
                    "classes_csv, coach_composition, base_fare, total_seats FROM trains_catalog")) {
                while (rs.next()) {
                    TrainType tt = TrainType.fromString(rs.getString("train_type"));
                    if (tt == null) tt = TrainType.MAIL_EXPRESS;
                    CatalogTrain ct = new CatalogTrain(
                            rs.getString("number").trim().toUpperCase(),
                            rs.getString("name"),
                            tt,
                            rs.getString("raw_type"),
                            rs.getString("zone"),
                            rs.getString("source_code"),
                            rs.getString("source_name"),
                            rs.getString("dest_code"),
                            rs.getString("dest_name"),
                            rs.getString("departure_24h"),
                            rs.getString("arrival_24h"),
                            rs.getInt("duration_minutes"),
                            rs.getInt("distance_km"),
                            rs.getString("running_days"),
                            rs.getString("running_days_label"),
                            rs.getString("classes_csv"),
                            rs.getString("coach_composition"),
                            rs.getDouble("base_fare"),
                            rs.getInt("total_seats")
                    );
                    trainsByNumber.put(ct.number, ct);
                }
            }

            try (ResultSet rs = stmt.executeQuery(
                    "SELECT train_number, stop_number, station_code, station_name, arrival_24h, departure_24h, " +
                    "halt_minutes, distance_km, day_number FROM train_stops ORDER BY train_number, stop_number")) {
                while (rs.next()) {
                    String tn = rs.getString("train_number").trim().toUpperCase();
                    StationStop stop = new StationStop(
                            rs.getInt("stop_number"),
                            rs.getString("station_code"),
                            rs.getString("station_name"),
                            rs.getString("arrival_24h"),
                            rs.getString("departure_24h"),
                            rs.getInt("halt_minutes"),
                            rs.getInt("distance_km"),
                            rs.getInt("day_number")
                    );
                    List<StationStop> list = stopsByTrain.computeIfAbsent(tn, k -> new ArrayList<>());
                    int idx = list.size();
                    list.add(stop);
                    stationStopIndex.computeIfAbsent(stop.getStationCode(), k -> new ArrayList<>())
                            .add(new StopRef(tn, idx, stop));
                }
            }

            loaded = true;
            long ms = System.currentTimeMillis() - start;
            System.out.printf("[NetworkCatalog] Loaded %d stations, %d trains, %d schedules in %d ms.%n",
                    stationsByCode.size(), trainsByNumber.size(), stopsByTrain.size(), ms);
        } catch (Exception ex) {
            System.err.println("[NetworkCatalog Warning] Failed to load SQLite catalog: " + ex.getMessage());
        }
    }

    public boolean isLoaded() {
        return loaded;
    }

    public int getStationCount() {
        return stationsByCode.size();
    }

    /**
     * Looks up a station in the loaded catalog by its station code (case-insensitive), or null if absent.
     */
    public StationInfo getStationByCode(String code) {
        if (code == null || code.trim().isEmpty()) {
            return null;
        }
        return stationsByCode.get(code.trim().toUpperCase());
    }

    /**
     * Returns true if a train exists in the loaded SQLite network catalog.
     */
    public boolean hasCatalogTrain(String trainNumber) {
        if (trainNumber == null || trainNumber.trim().isEmpty()) {
            return false;
        }
        return trainsByNumber.containsKey(trainNumber.trim().toUpperCase());
    }

    public int getTrainCatalogCount() {
        return trainsByNumber.size();
    }

    public StationInfo getStation(String code) {
        if (code == null) return null;
        return stationsByCode.get(code.trim().toUpperCase());
    }

    public CatalogTrain getCatalogTrain(String trainNumber) {
        if (trainNumber == null) return null;
        return trainsByNumber.get(trainNumber.trim().toUpperCase());
    }

    /**
     * Ensures a catalog train & schedule are materialized in TrainService for booking/PNR/Swarm compatibility.
     */
    public synchronized Train ensureTrainMaterialized(String trainNumber) {
        if (trainNumber == null) return null;
        String tn = trainNumber.trim().toUpperCase();
        Train existing = trainService.getRegisteredTrainByNumber(tn);
        if (existing != null) {
            return existing;
        }
        CatalogTrain ct = trainsByNumber.get(tn);
        if (ct == null) {
            return null;
        }
        Train created = new Train(
                ct.number,
                ct.name,
                ct.sourceName,
                ct.destName,
                ct.departure24h,
                ct.arrival24h,
                ct.totalSeats,
                ct.baseFare,
                ct.trainType
        );
        trainService.addTrain(created);

        List<StationStop> stops = stopsByTrain.get(tn);
        if (stops != null && !stops.isEmpty()) {
            TrainSchedule sched = new TrainSchedule(ct.number, ct.name);
            for (StationStop s : stops) {
                sched.addStop(s);
            }
            trainService.addSchedule(sched);
        }
        return created;
    }

    /**
     * Autocomplete search across all 8,990+ Indian Railway stations by code, city, name, or state.
     */
    public List<StationInfo> searchStations(String query, int limit) {
        int max = Math.max(1, Math.min(50, limit));
        if (query == null || query.trim().isEmpty()) {
            return stationsSortedByImportance.stream().limit(max).collect(Collectors.toList());
        }
        String q = query.trim().toLowerCase();
        String qUpper = q.toUpperCase();

        List<StationInfo> exact = new ArrayList<>();
        List<StationInfo> prefix = new ArrayList<>();
        List<StationInfo> contains = new ArrayList<>();

        if (q.equals("goa") || q.equals("panaji") || q.equals("panjim")) {
            for (String gCode : new String[]{"MAO", "VSG", "KRMI", "THVM"}) {
                StationInfo gs = stationsByCode.get(gCode);
                if (gs != null) exact.add(gs);
            }
        }

        for (StationInfo st : stationsSortedByImportance) {
            if (q.equals("goa") && st.getCode().equals("GOA")) {
                continue;
            }
            if (st.getCode().equals(qUpper) || st.getCity().equalsIgnoreCase(q) || st.getName().equalsIgnoreCase(q)) {
                exact.add(st);
            } else if (st.getCode().toLowerCase().startsWith(q)
                    || st.getCity().toLowerCase().startsWith(q)
                    || st.getName().toLowerCase().startsWith(q)) {
                prefix.add(st);
            } else if (st.getName().toLowerCase().contains(q)
                    || st.getCity().toLowerCase().contains(q)
                    || st.getState().toLowerCase().contains(q)) {
                contains.add(st);
            }
            if (exact.size() + prefix.size() >= max * 2) {
                break;
            }
        }

        List<StationInfo> merged = new ArrayList<>(max);
        for (StationInfo s : exact) {
            if (merged.size() < max) merged.add(s);
        }
        for (StationInfo s : prefix) {
            if (merged.size() < max) merged.add(s);
        }
        for (StationInfo s : contains) {
            if (merged.size() < max) merged.add(s);
        }
        return merged;
    }

    /**
     * Resolves a station code, city name, or station name into matching station codes (with city-cluster support).
     */
    public Set<String> resolveStationCodes(String query) {
        Set<String> codes = new LinkedHashSet<>();
        if (query == null || query.trim().isEmpty()) {
            return codes;
        }
        String raw = query.trim();
        // Handle "Bengaluru (SBC)" format from autocomplete
        if (raw.contains("(") && raw.endsWith(")")) {
            String inner = raw.substring(raw.lastIndexOf('(') + 1, raw.length() - 1).trim().toUpperCase();
            if (stationsByCode.containsKey(inner)) {
                codes.add(inner);
                StationInfo si = stationsByCode.get(inner);
                if (si != null && !si.getCity().isEmpty()) {
                    List<String> cityCodes = cityToStationCodes.get(si.getCity().toLowerCase());
                    if (cityCodes != null) {
                        for (String cc : cityCodes) {
                            StationInfo other = stationsByCode.get(cc);
                            if (other != null && other.getHaltCount() >= 5) codes.add(cc);
                        }
                    }
                }
                return codes;
            }
        }

        String upper = raw.toUpperCase();
        if (upper.equals("GOA") || upper.equals("PANAJI") || upper.equals("PANJIM") || upper.equals("MADGAON")) {
            for (String gCode : new String[]{"MAO", "VSG", "KRMI", "THVM"}) {
                if (stationsByCode.containsKey(gCode)) {
                    codes.add(gCode);
                }
            }
            if (!codes.isEmpty()) {
                return codes;
            }
        }
        if (stationsByCode.containsKey(upper)) {
            codes.add(upper);
            StationInfo si = stationsByCode.get(upper);
            if (si != null && !si.getCity().isEmpty()) {
                List<String> cityCodes = cityToStationCodes.get(si.getCity().toLowerCase());
                if (cityCodes != null) {
                    for (String cc : cityCodes) {
                        StationInfo other = stationsByCode.get(cc);
                        if (other != null && other.getHaltCount() >= 10) codes.add(cc);
                    }
                }
            }
            return codes;
        }

        String lower = normalizeCityInput(raw).toLowerCase();
        List<String> cityList = cityToStationCodes.get(lower);
        if (cityList != null && !cityList.isEmpty()) {
            List<String> sorted = new ArrayList<>(cityList);
            sorted.sort((a, b) -> Integer.compare(
                    stationsByCode.get(b).getHaltCount(),
                    stationsByCode.get(a).getHaltCount()));
            for (int i = 0; i < Math.min(8, sorted.size()); i++) {
                codes.add(sorted.get(i));
            }
            return codes;
        }

        for (StationInfo st : searchStations(raw, 5)) {
            codes.add(st.getCode());
        }
        return codes;
    }

    /**
     * Searches direct trains passing through any origin station and later any destination station.
     */
    public List<DirectTrainResult> searchDirectRoutes(String srcQuery, String dstQuery, String isoDate, boolean strictDay) {
        Set<String> srcCodes = resolveStationCodes(srcQuery);
        Set<String> dstCodes = resolveStationCodes(dstQuery);
        if (srcCodes.isEmpty() || dstCodes.isEmpty()) {
            return Collections.emptyList();
        }

        int dayIdx = parseDayIndex0Mon(isoDate);
        Map<String, DirectTrainResult> bestByTrain = new LinkedHashMap<>();

        for (String sc : srcCodes) {
            List<StopRef> refs = stationStopIndex.get(sc);
            if (refs == null) continue;
            for (StopRef srcRef : refs) {
                CatalogTrain ct = trainsByNumber.get(srcRef.trainNumber);
                if (ct == null) continue;
                boolean runsToday = ct.runsOnDayIndex(dayIdx);
                if (strictDay && dayIdx >= 0 && !runsToday) {
                    continue;
                }
                List<StationStop> stops = stopsByTrain.get(srcRef.trainNumber);
                if (stops == null) continue;
                for (int j = srcRef.stopIndex + 1; j < stops.size(); j++) {
                    StationStop dstStop = stops.get(j);
                    if (dstCodes.contains(dstStop.getStationCode())) {
                        int segDist = Math.max(10, dstStop.getDistanceKm() - srcRef.stop.getDistanceKm());
                        int segDur = computeDurationMinutes(
                                srcRef.stop.getDepartureTime(), srcRef.stop.getDayNumber(),
                                dstStop.getArrivalTime(), dstStop.getDayNumber());
                        double segFare = computeSegmentFare(ct, segDist);
                        Train materialized = ensureTrainMaterialized(ct.number);
                        DirectTrainResult existing = bestByTrain.get(ct.number);
                        if (existing == null || segDist < existing.segmentDistanceKm) {
                            bestByTrain.put(ct.number, new DirectTrainResult(
                                    materialized, ct, srcRef.stop, dstStop,
                                    segDist, segDur, segFare, runsToday));
                        }
                        break;
                    }
                }
            }
        }

        List<DirectTrainResult> results = new ArrayList<>(bestByTrain.values());
        results.sort(Comparator.comparingInt((DirectTrainResult r) -> r.segmentDurationMinutes)
                .thenComparingDouble(r -> r.segmentBaseFare));
        return results;
    }

    /**
     * Finds 1-interchange (2-leg) connecting train routes: A -> Hub -> B.
     * Supports same-station transfers as well as same-city nearby station transfers (<= 18 km).
     */
    public List<InterchangeRoute> searchInterchangeRoutes(
            String srcQuery, String dstQuery, String isoDate, boolean strictDay,
            int minLayoverMin, int maxLayoverMin, int maxResults) {
        Set<String> srcCodes = resolveStationCodes(srcQuery);
        Set<String> dstCodes = resolveStationCodes(dstQuery);
        if (srcCodes.isEmpty() || dstCodes.isEmpty()) {
            return Collections.emptyList();
        }
        int dayIdx = parseDayIndex0Mon(isoDate);
        int minWait = Math.max(20, minLayoverMin);
        int maxWait = Math.max(minWait + 60, maxLayoverMin);

        // Step 1: Index all incoming legs from srcCodes to any intermediate station H
        Map<String, List<LegCandidate>> inboundToHub = new HashMap<>();
        int leg1Scanned = 0;
        for (String sc : srcCodes) {
            List<StopRef> refs = stationStopIndex.get(sc);
            if (refs == null) continue;
            for (StopRef srcRef : refs) {
                CatalogTrain ct = trainsByNumber.get(srcRef.trainNumber);
                if (ct == null) continue;
                if (strictDay && dayIdx >= 0 && !ct.runsOnDayIndex(dayIdx)) continue;
                List<StationStop> stops = stopsByTrain.get(srcRef.trainNumber);
                if (stops == null) continue;
                for (int j = srcRef.stopIndex + 1; j < stops.size(); j++) {
                    StationStop hubStop = stops.get(j);
                    if (dstCodes.contains(hubStop.getStationCode())) {
                        break; // already a direct route
                    }
                    StationInfo hubInfo = stationsByCode.get(hubStop.getStationCode());
                    // Only interchange at junctions/stations with >= 5 trains to keep search sub-50ms
                    if (hubInfo != null && hubInfo.getHaltCount() >= 5) {
                        inboundToHub.computeIfAbsent(hubStop.getStationCode(), k -> new ArrayList<>())
                                .add(new LegCandidate(ct, srcRef.stop, hubStop));
                    }
                }
                if (++leg1Scanned > 260) break;
            }
            if (leg1Scanned > 260) break;
        }

        if (inboundToHub.isEmpty()) {
            return Collections.emptyList();
        }

        // Step 2: Index outgoing legs reaching dstCodes from any intermediate hub H2
        // Exclude trains that already serve srcCodes directly (since they are direct trains, not interchanges)
        Map<String, List<LegCandidate>> outboundFromHub = new HashMap<>();
        int leg2Scanned = 0;
        for (String dc : dstCodes) {
            List<StopRef> refs = stationStopIndex.get(dc);
            if (refs == null) continue;
            for (StopRef dstRef : refs) {
                CatalogTrain ct = trainsByNumber.get(dstRef.trainNumber);
                if (ct == null) continue;
                List<StationStop> stops = stopsByTrain.get(dstRef.trainNumber);
                if (stops == null) continue;
                boolean alreadyDirectFromSrc = false;
                for (int i = 0; i < dstRef.stopIndex; i++) {
                    if (srcCodes.contains(stops.get(i).getStationCode())) {
                        alreadyDirectFromSrc = true;
                        break;
                    }
                }
                if (alreadyDirectFromSrc) continue;
                for (int i = 0; i < dstRef.stopIndex; i++) {
                    StationStop hubStop = stops.get(i);
                    outboundFromHub.computeIfAbsent(hubStop.getStationCode(), k -> new ArrayList<>())
                            .add(new LegCandidate(ct, hubStop, dstRef.stop));
                }
                if (++leg2Scanned > 300) break;
            }
            if (leg2Scanned > 300) break;
        }

        // Step 3: Join on exact hub OR nearby same-city hub within 18 km
        Map<String, InterchangeRoute> deduped = new LinkedHashMap<>();
        for (Map.Entry<String, List<LegCandidate>> entry : inboundToHub.entrySet()) {
            String hubCode = entry.getKey();
            List<LegCandidate> leg1List = entry.getValue();
            List<StationInfo> transferTargets = new ArrayList<>();
            StationInfo hubInfo = stationsByCode.get(hubCode);
            if (hubInfo != null) {
                transferTargets.add(hubInfo);
                transferTargets.addAll(getNearbyStations(hubCode, 18.0));
            }

            for (StationInfo targetHub : transferTargets) {
                List<LegCandidate> leg2List = outboundFromHub.get(targetHub.getCode());
                if (leg2List == null || leg2List.isEmpty()) continue;
                boolean sameCity = !hubCode.equals(targetHub.getCode());
                double transferKm = sameCity && hubInfo != null ? Math.round(hubInfo.distanceKmTo(targetHub) * 10.0) / 10.0 : 0.0;
                int effectiveMinWait = sameCity ? Math.max(minWait, 75) : minWait;

                for (LegCandidate l1 : leg1List) {
                    int arrMin = parseClockMinutes(l1.to.getArrivalTime());
                    if (arrMin < 0) continue;
                    for (LegCandidate l2 : leg2List) {
                        if (l1.train.number.equals(l2.train.number)) continue;
                        int depMin = parseClockMinutes(l2.from.getDepartureTime());
                        if (depMin < 0) continue;
                        int wait = depMin - arrMin;
                        if (wait < 0) wait += 1440;
                        if (wait < effectiveMinWait || wait > maxWait) continue;

                        String pairKey = l1.train.number + "->" + l2.train.number;
                        int d1 = computeDurationMinutes(l1.from.getDepartureTime(), l1.from.getDayNumber(), l1.to.getArrivalTime(), l1.to.getDayNumber());
                        int d2 = computeDurationMinutes(l2.from.getDepartureTime(), l2.from.getDayNumber(), l2.to.getArrivalTime(), l2.to.getDayNumber());
                        int totalDur = d1 + wait + d2;

                        InterchangeRoute prev = deduped.get(pairKey);
                        if (prev == null || totalDur < prev.getTotalDurationMinutes()) {
                            int dist1 = Math.max(10, l1.to.getDistanceKm() - l1.from.getDistanceKm());
                            int dist2 = Math.max(10, l2.to.getDistanceKm() - l2.from.getDistanceKm());
                            Train t1 = ensureTrainMaterialized(l1.train.number);
                            Train t2 = ensureTrainMaterialized(l2.train.number);
                            deduped.put(pairKey, new InterchangeRoute(
                                    l1.train.number, l1.train.name, l1.train.trainType.name(),
                                    l1.from.getStationCode(), l1.from.getStationName(), l1.from.getDepartureTime(),
                                    l1.to.getStationCode(), l1.to.getStationName(), l1.to.getArrivalTime(),
                                    d1, dist1, computeSegmentFare(l1.train, dist1),
                                    t1 != null ? t1.getAvailableSeats() : l1.train.totalSeats, l1.train.classesCsv,
                                    wait, sameCity, transferKm,
                                    l2.train.number, l2.train.name, l2.train.trainType.name(),
                                    l2.from.getStationCode(), l2.from.getStationName(), l2.from.getDepartureTime(),
                                    l2.to.getStationCode(), l2.to.getStationName(), l2.to.getArrivalTime(),
                                    d2, dist2, computeSegmentFare(l2.train, dist2),
                                    t2 != null ? t2.getAvailableSeats() : l2.train.totalSeats, l2.train.classesCsv
                            ));
                        }
                    }
                }
            }
            if (deduped.size() >= maxResults * 3) break;
        }

        return deduped.values().stream()
                .sorted(Comparator.comparingInt(InterchangeRoute::getTotalDurationMinutes)
                        .thenComparingDouble(InterchangeRoute::getTotalBaseFare))
                .limit(maxResults)
                .collect(Collectors.toList());
    }

    /**
     * Returns authentic Indian Railways coach slots (e.g. H1, A1, B1..B5, S1..S8, C1..C4, E1, D1) for a train.
     */
    public List<Map<String, String>> getCoachComposition(String trainNumber) {
        List<Map<String, String>> list = new ArrayList<>();
        CatalogTrain ct = getCatalogTrain(trainNumber);
        String classesCsv = (ct != null) ? ct.classesCsv : "2S,SL,3A,2A";
        if (ct == null) {
            Train t = trainService.getTrainByNumber(trainNumber);
            if (t != null && t.getTrainType().isChairCarService()) {
                classesCsv = "CC,EC";
            }
        }
        for (String code : classesCsv.split(",")) {
            TicketClass tc = TicketClass.fromString(code.trim());
            if (tc == null) continue;
            int coachCount = (tc == TicketClass.FIRST_AC || tc == TicketClass.EXECUTIVE_CHAIR_CAR) ? 1
                    : (tc == TicketClass.SLEEPER ? 4 : (tc == TicketClass.AC || tc == TicketClass.CHAIR_CAR ? 3 : 2));
            String prefix = CoachLayout.defaultCoachId(tc).substring(0, 1);
            for (int i = 1; i <= coachCount; i++) {
                Map<String, String> m = new LinkedHashMap<>();
                m.put("coachId", prefix + i);
                m.put("classCode", tc.getShortCode());
                m.put("className", tc.getDisplayName());
                list.add(m);
            }
        }
        return list;
    }

    public CoachLayout getCoachSeatMap(String trainNumber, String coachId, String classCode) {
        Train t = ensureTrainMaterialized(trainNumber);
        if (t == null) {
            t = trainService.getTrainByNumber(trainNumber);
        }
        double occ = (t != null) ? t.getOccupancyRatio() : 0.35;
        if (occ < 0.05) {
            // Seed realistic baseline berth reservations for visual seat map fidelity
            occ = 0.28;
        }
        TicketClass tc = TicketClass.fromString(classCode);
        if (tc == null) {
            tc = TicketClass.fromCoachPrefix(coachId);
        }
        return CoachLayout.buildForClass(coachId, tc, occ);
    }

    private List<StationInfo> getNearbyStations(String stationCode, double maxKm) {
        List<StationInfo> cached = nearbyHubCache.get(stationCode);
        if (cached != null) return cached;
        StationInfo origin = stationsByCode.get(stationCode);
        if (origin == null || origin.getLat() == 0.0) {
            return Collections.emptyList();
        }
        List<StationInfo> nearby = new ArrayList<>();
        if (!origin.getCity().isEmpty()) {
            List<String> sameCity = cityToStationCodes.get(origin.getCity().toLowerCase());
            if (sameCity != null) {
                for (String sc : sameCity) {
                    if (sc.equals(stationCode)) continue;
                    StationInfo cand = stationsByCode.get(sc);
                    if (cand != null && cand.getHaltCount() >= 5) {
                        double d = origin.distanceKmTo(cand);
                        if (d >= 0 && d <= maxKm) {
                            nearby.add(cand);
                        }
                    }
                }
            }
        }
        nearbyHubCache.put(stationCode, nearby);
        return nearby;
    }

    private static class LegCandidate {
        final CatalogTrain train;
        final StationStop from;
        final StationStop to;

        LegCandidate(CatalogTrain train, StationStop from, StationStop to) {
            this.train = train;
            this.from = from;
            this.to = to;
        }
    }

    private static String normalizeCityInput(String raw) {
        String s = raw.trim().toLowerCase();
        if (s.equals("bangalore")) return "Bengaluru";
        if (s.equals("mysore")) return "Mysuru";
        if (s.equals("new delhi")) return "Delhi";
        if (s.equals("bombay")) return "Mumbai";
        if (s.equals("madras")) return "Chennai";
        if (s.equals("calcutta")) return "Kolkata";
        return raw.trim();
    }

    private static int parseDayIndex0Mon(String isoDate) {
        if (isoDate == null || isoDate.trim().isEmpty()) {
            return -1;
        }
        try {
            DayOfWeek dow = LocalDate.parse(isoDate.trim()).getDayOfWeek();
            return dow.getValue() - 1; // Mon=0 .. Sun=6
        } catch (Exception ex) {
            return -1;
        }
    }

    private static int parseClockMinutes(String hhmm) {
        if (hhmm == null || !hhmm.contains(":")) return -1;
        try {
            String[] p = hhmm.trim().split(":");
            return Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1].substring(0, 2));
        } catch (Exception ex) {
            return -1;
        }
    }

    private static int computeDurationMinutes(String depTime, int depDay, String arrTime, int arrDay) {
        int dm = parseClockMinutes(depTime);
        int am = parseClockMinutes(arrTime);
        if (dm < 0 || am < 0) return 180;
        int dayDiff = Math.max(0, arrDay - depDay);
        int total = (dayDiff * 1440) + (am - dm);
        if (total <= 0) total += 1440;
        return total;
    }

    private static double computeSegmentFare(CatalogTrain ct, int segDist) {
        double ratio = (ct.distanceKm > 0) ? Math.min(1.0, Math.max(0.15, (double) segDist / ct.distanceKm)) : 1.0;
        return Math.round(Math.max(45.0, ct.baseFare * ratio) * 100.0) / 100.0;
    }
}
