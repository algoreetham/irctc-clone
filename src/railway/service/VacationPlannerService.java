package railway.service;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import railway.model.InterchangeRoute;
import railway.model.StationInfo;

/**
 * Designated Vacation Planner Engine for complete A -> B trip orchestration:
 * - Transport recommendations (Direct/Interchange Train, Flight, Bus)
 * - Rooms available in destination B (real MakeMyTrip/hotel datasets + Station Retiring Rooms)
 * - Places to visit in B (real Kaggle Indian Tourist Places dataset)
 * - Auto-generated day-by-day itinerary, local food tips, and itemized trip budget
 */
public class VacationPlannerService {

    public static class HotelOption {
        public final int id;
        public final String name;
        public final String city;
        public final String location;
        public final String landmark;
        public final double distanceKm;
        public final int starRating;
        public final double reviewRating;
        public final int reviewCount;
        public final String roomType;
        public final double pricePerNight;
        public final double tax;
        public final String amenities;
        public final int availableRooms;

        public HotelOption(int id, String name, String city, String location, String landmark, double distanceKm,
                           int starRating, double reviewRating, int reviewCount, String roomType,
                           double pricePerNight, double tax, String amenities, int availableRooms) {
            this.id = id;
            this.name = name;
            this.city = city;
            this.location = location;
            this.landmark = landmark;
            this.distanceKm = distanceKm;
            this.starRating = starRating;
            this.reviewRating = reviewRating;
            this.reviewCount = reviewCount;
            this.roomType = roomType;
            this.pricePerNight = pricePerNight;
            this.tax = tax;
            this.amenities = amenities;
            this.availableRooms = availableRooms;
        }

        /**
         * Returns the nightly room tariff inclusive of applicable taxes.
         */
        public double getTotalNightlyRate() {
            return Math.round((pricePerNight + tax) * 100.0) / 100.0;
        }

        /**
         * Returns true when this property has at least one room available.
         */
        public boolean hasAvailableRooms() {
            return availableRooms > 0;
        }

        /**
         * Returns the effective tax percentage applied over the base nightly room tariff.
         */
        public double getTaxRatePercent() {
            if (pricePerNight <= 0.0) {
                return 0.0;
            }
            return Math.round((tax / pricePerNight) * 10000.0) / 100.0;
        }
    }

    public static class TouristPlace {
        public final int id;
        public final String name;
        public final String city;
        public final String state;
        public final String category;
        public final String significance;
        public final double rating;
        public final double reviewsLakhs;
        public final int entryFeeInr;
        public final double visitHours;
        public final String weeklyOff;
        public final String bestTime;

        public TouristPlace(int id, String name, String city, String state, String category, String significance,
                            double rating, double reviewsLakhs, int entryFeeInr, double visitHours,
                            String weeklyOff, String bestTime) {
            this.id = id;
            this.name = name;
            this.city = city;
            this.state = state;
            this.category = category;
            this.significance = significance;
            this.rating = rating;
            this.reviewsLakhs = reviewsLakhs;
            this.entryFeeInr = entryFeeInr;
            this.visitHours = visitHours;
            this.weeklyOff = weeklyOff;
            this.bestTime = bestTime;
        }

        /**
         * Returns true if this attraction has free public entry.
         */
        public boolean isFreeEntry() {
            return entryFeeInr <= 0;
        }

        /**
         * Returns a readable entry fee label (e.g., {@code "Free"} or {@code "₹100"}).
         */
        public String getFormattedEntryFee() {
            return isFreeEntry() ? "Free" : ("₹" + entryFeeInr);
        }
    }

    public static class ItineraryDay {
        public final int day;
        public final String title;
        public final List<Map<String, Object>> slots;

        public ItineraryDay(int day, String title, List<Map<String, Object>> slots) {
            this.day = day;
            this.title = title;
            this.slots = slots;
        }

        /**
         * Returns the number of scheduled activity slots on this day.
         */
        public int getSlotCount() {
            return slots == null ? 0 : slots.size();
        }

        /**
         * Sums planned sightseeing duration (in hours) across all slots on this day.
         */
        public double getTotalDurationHours() {
            if (slots == null || slots.isEmpty()) {
                return 0.0;
            }
            double total = 0.0;
            for (Map<String, Object> slot : slots) {
                Object hrs = slot != null ? slot.get("durationHrs") : null;
                if (hrs instanceof Number) {
                    total += ((Number) hrs).doubleValue();
                }
            }
            return Math.round(total * 100.0) / 100.0;
        }
    }

    public static class VacationPlan {
        public final String sourceCity;
        public final String destCity;
        public final String destState;
        public final double destLat;
        public final double destLng;
        public final int days;
        public final int travelers;
        public final String budgetTier;
        public final String travelDate;
        public final String arrivalSummary;
        public final List<HotelOption> rooms;
        public final List<TouristPlace> places;
        public final List<ItineraryDay> itinerary;
        public final List<String> localFoodTips;
        public final Map<String, Object> budgetBreakdown;
        public final Map<String, Object> transportSummary;

        public VacationPlan(String sourceCity, String destCity, String destState, double destLat, double destLng,
                            int days, int travelers, String budgetTier, String travelDate, String arrivalSummary,
                            List<HotelOption> rooms, List<TouristPlace> places, List<ItineraryDay> itinerary,
                            List<String> localFoodTips, Map<String, Object> budgetBreakdown,
                            Map<String, Object> transportSummary) {
            this.sourceCity = sourceCity;
            this.destCity = destCity;
            this.destState = destState;
            this.destLat = destLat;
            this.destLng = destLng;
            this.days = days;
            this.travelers = travelers;
            this.budgetTier = budgetTier;
            this.travelDate = travelDate;
            this.arrivalSummary = arrivalSummary;
            this.rooms = rooms;
            this.places = places;
            this.itinerary = itinerary;
            this.localFoodTips = localFoodTips;
            this.budgetBreakdown = budgetBreakdown;
            this.transportSummary = transportSummary;
        }

        /**
         * Returns the total estimated trip budget in INR, or {@code 0.0} if unavailable.
         */
        public double getEstimatedTotalCost() {
            return readBudgetValue("totalCost");
        }

        /**
         * Returns the per-traveler estimated cost in INR, or {@code 0.0} if unavailable.
         */
        public double getPerPersonCost() {
            return readBudgetValue("perPersonCost");
        }

        private double readBudgetValue(String key) {
            if (budgetBreakdown == null) {
                return 0.0;
            }
            Object val = budgetBreakdown.get(key);
            return (val instanceof Number) ? ((Number) val).doubleValue() : 0.0;
        }

        /**
         * Returns the highest-rated tourist attraction in this plan, or {@code null} if none exist.
         */
        public TouristPlace getTopRatedPlace() {
            if (places == null || places.isEmpty()) {
                return null;
            }
            TouristPlace best = null;
            for (TouristPlace p : places) {
                if (p != null && (best == null || p.rating > best.rating)) {
                    best = p;
                }
            }
            return best;
        }
    }

    private final String dbUrl;
    private final NetworkCatalogService catalogService;
    private final MultiModalService multiModalService;

    public VacationPlannerService(String dbUrl, NetworkCatalogService catalogService, MultiModalService multiModalService) {
        this.dbUrl = dbUrl;
        this.catalogService = catalogService;
        this.multiModalService = multiModalService;
    }

    public VacationPlan planVacation(String sourceQuery, String destQuery, int days, String budgetTier,
                                     int travelers, String travelDate) {
        int safeDays = Math.max(1, Math.min(10, days));
        int safeTravelers = Math.max(1, Math.min(12, travelers));
        String tier = (budgetTier != null && !budgetTier.trim().isEmpty()) ? budgetTier.trim().toUpperCase() : "COMFORT";

        StationInfo srcSt = resolvePrimaryStation(sourceQuery);
        StationInfo dstSt = resolvePrimaryStation(destQuery);

        String srcCity = (srcSt != null && !srcSt.getCity().isEmpty()) ? srcSt.getCity() : cleanCityLabel(sourceQuery);
        String dstCity = (dstSt != null && !dstSt.getCity().isEmpty()) ? dstSt.getCity() : cleanCityLabel(destQuery);
        String dstState = (dstSt != null && !dstSt.getState().isEmpty()) ? dstSt.getState() : "India";
        double dstLat = (dstSt != null) ? dstSt.getLat() : 12.9716;
        double dstLng = (dstSt != null) ? dstSt.getLng() : 77.5946;

        // 1. Transport A -> B
        List<NetworkCatalogService.DirectTrainResult> direct = (catalogService != null)
                ? catalogService.searchDirectRoutes(sourceQuery, destQuery, travelDate, false) : new ArrayList<>();
        List<InterchangeRoute> interchanges = (direct.isEmpty() && catalogService != null)
                ? catalogService.searchInterchangeRoutes(sourceQuery, destQuery, travelDate, false, 45, 480, 3) : new ArrayList<>();
        List<MultiModalService.FlightOption> flights = multiModalService != null
                ? multiModalService.searchFlights(srcCity, dstCity) : new ArrayList<>();
        List<MultiModalService.BusOption> buses = multiModalService != null
                ? multiModalService.searchBuses(sourceQuery, destQuery) : new ArrayList<>();

        double transportPerPerson = 650.0;
        String arrivalSummary = "Arrive at " + dstCity + " Junction • Suggested Hotel Check-in: 12:00";
        Map<String, Object> transportSummary = new LinkedHashMap<>();

        if (!direct.isEmpty()) {
            NetworkCatalogService.DirectTrainResult best = direct.get(0);
            transportPerPerson = best.segmentBaseFare * ("LUXURY".equals(tier) ? 3.2 : ("BACKPACKER".equals(tier) ? 1.0 : 2.2));
            arrivalSummary = String.format("Train %s (%s) arrives %s at %s • Station Retiring Room / Hotel Check-in synced",
                    best.catalog.number, best.catalog.name, best.deboardStop.getStationName(), best.deboardStop.getArrivalTime());
            transportSummary.put("recommendedMode", "DIRECT_TRAIN");
            transportSummary.put("label", best.catalog.number + " " + best.catalog.name);
            transportSummary.put("departure24h", best.boardStop.getDepartureTime());
            transportSummary.put("arrival24h", best.deboardStop.getArrivalTime());
            transportSummary.put("durationMinutes", best.segmentDurationMinutes);
        } else if (!interchanges.isEmpty()) {
            InterchangeRoute ic = interchanges.get(0);
            transportPerPerson = ic.getTotalBaseFare() * ("LUXURY".equals(tier) ? 2.8 : ("BACKPACKER".equals(tier) ? 1.0 : 2.0));
            arrivalSummary = String.format("Connecting Train (%s -> %s via %s) arrives %s",
                    ic.getLeg1TrainNumber(), ic.getLeg2TrainNumber(), ic.getDeboardStationName(), ic.getArriveArrival24h());
            transportSummary.put("recommendedMode", "INTERCHANGE_TRAIN");
            transportSummary.put("label", ic.getLeg1TrainNumber() + " -> " + ic.getDeboardStationCode() + " -> " + ic.getLeg2TrainNumber());
            transportSummary.put("departure24h", ic.getBoardDeparture24h());
            transportSummary.put("arrival24h", ic.getArriveArrival24h());
            transportSummary.put("durationMinutes", ic.getTotalDurationMinutes());
        } else if (!flights.isEmpty()) {
            MultiModalService.FlightOption fl = flights.get(0);
            transportPerPerson = "LUXURY".equals(tier) ? fl.businessFare : fl.economyFare;
            arrivalSummary = String.format("Flight %s (%s) lands %s at %s", fl.flightCode, fl.airlineName, fl.destIata, fl.arrival24h);
            transportSummary.put("recommendedMode", "FLIGHT");
            transportSummary.put("label", fl.airlineName + " " + fl.flightCode);
            transportSummary.put("departure24h", fl.departure24h);
            transportSummary.put("arrival24h", fl.arrival24h);
            transportSummary.put("durationMinutes", fl.durationMinutes);
        } else if (!buses.isEmpty()) {
            MultiModalService.BusOption bus = buses.get(0);
            transportPerPerson = bus.fare;
            arrivalSummary = String.format("Bus %s arrives %s at %s", bus.operator, bus.destCity, bus.arrival24h);
            transportSummary.put("recommendedMode", "BUS");
            transportSummary.put("label", bus.operator + " (" + bus.busType + ")");
            transportSummary.put("departure24h", bus.departure24h);
            transportSummary.put("arrival24h", bus.arrival24h);
            transportSummary.put("durationMinutes", bus.durationMinutes);
        } else {
            transportSummary.put("recommendedMode", "CAB");
            transportSummary.put("label", "Intercity Highway Cab");
            transportSummary.put("departure24h", "07:00");
            transportSummary.put("arrival24h", "12:00");
            transportSummary.put("durationMinutes", 300);
        }

        transportSummary.put("directTrainCount", direct.size());
        transportSummary.put("interchangeCount", interchanges.size());
        transportSummary.put("flightCount", flights.size());
        transportSummary.put("busCount", buses.size());

        // 2. Rooms Available in B
        List<HotelOption> rooms = loadHotelsForDestination(dstCity, dstSt != null ? dstSt.getCode() : "", tier);

        // 3. Places to See in B
        List<TouristPlace> places = loadPlacesForDestination(dstCity, dstState);

        // 4. Auto-generated Day-by-Day Itinerary
        List<ItineraryDay> itinerary = buildItinerary(dstCity, safeDays, places);

        // 5. Local Food & Travel Tips
        List<String> foodTips = buildLocalFoodTips(dstCity, dstState);

        // 6. Budget Breakdown
        int nights = Math.max(1, safeDays - 1);
        int roomsNeeded = (int) Math.ceil(safeTravelers / 2.0);
        double nightlyRate = rooms.isEmpty() ? 2200.0 : (rooms.get(0).pricePerNight + rooms.get(0).tax);
        double roundTripTransport = Math.round(transportPerPerson * 2.0 * safeTravelers * 100.0) / 100.0;
        double hotelTotal = Math.round(nightlyRate * nights * roomsNeeded * 100.0) / 100.0;
        double entryFees = places.stream().limit(safeDays * 3L).mapToDouble(p -> p.entryFeeInr * safeTravelers).sum();
        double localTransit = Math.round((safeDays * 550.0 * roomsNeeded) * 100.0) / 100.0;
        double foodEst = Math.round((safeDays * ("LUXURY".equals(tier) ? 1400.0 : ("BACKPACKER".equals(tier) ? 500.0 : 850.0)) * safeTravelers) * 100.0) / 100.0;
        double grandTotal = Math.round((roundTripTransport + hotelTotal + entryFees + localTransit + foodEst) * 100.0) / 100.0;

        Map<String, Object> budget = new LinkedHashMap<>();
        budget.put("nights", nights);
        budget.put("roomsNeeded", roomsNeeded);
        budget.put("roundTripTransport", roundTripTransport);
        budget.put("hotelStay", hotelTotal);
        budget.put("attractionFees", Math.round(entryFees * 100.0) / 100.0);
        budget.put("localMetroAndCab", localTransit);
        budget.put("foodAndDining", foodEst);
        budget.put("totalCost", grandTotal);
        budget.put("perPersonCost", Math.round((grandTotal / safeTravelers) * 100.0) / 100.0);

        return new VacationPlan(srcCity, dstCity, dstState, dstLat, dstLng, safeDays, safeTravelers, tier,
                travelDate != null ? travelDate : "", arrivalSummary, rooms, places, itinerary, foodTips, budget, transportSummary);
    }

    private List<HotelOption> loadHotelsForDestination(String city, String stationCode, String tier) {
        List<HotelOption> list = new ArrayList<>();
        String orderClause = "BACKPACKER".equals(tier)
                ? "ORDER BY price_per_night ASC"
                : ("LUXURY".equals(tier) ? "ORDER BY star_rating DESC, review_rating DESC" : "ORDER BY review_rating DESC, price_per_night ASC");
        try (Connection conn = DriverManager.getConnection(dbUrl);
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT * FROM hotels WHERE LOWER(city) LIKE ? OR UPPER(station_code) = ? " + orderClause + " LIMIT 18")) {
            ps.setString(1, "%" + city.toLowerCase() + "%");
            ps.setString(2, stationCode.toUpperCase());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new HotelOption(
                            rs.getInt("id"),
                            rs.getString("name"),
                            rs.getString("city"),
                            rs.getString("location"),
                            rs.getString("landmark"),
                            rs.getDouble("distance_km"),
                            rs.getInt("star_rating"),
                            rs.getDouble("review_rating"),
                            rs.getInt("review_count"),
                            rs.getString("room_type"),
                            rs.getDouble("price_per_night"),
                            rs.getDouble("tax"),
                            rs.getString("amenities"),
                            rs.getInt("available_rooms")
                    ));
                }
            }
        } catch (Exception ignored) {
        }

        if (list.isEmpty()) {
            // Guaranteed station-anchored inventory for any of the 8,990 Indian railway stations
            String sc = stationCode.isEmpty() ? city.substring(0, Math.min(3, city.length())).toUpperCase() : stationCode;
            list.add(new HotelOption(9001, "IRCTC Rail Yatri Niwas & Retiring Rooms (" + sc + ")", city,
                    "Platform 1 Complex, " + city, city + " Railway Station", 0.1, 3, 4.2, 340,
                    "Standard AC Room", 1100.0, 132.0, "Station Access,Free WiFi,Luggage Cloakroom", 12));
            list.add(new HotelOption(9002, city + " Grand Central Residency", city,
                    "Station Road, " + city, city + " Junction", 1.2, 4, 4.4, 620,
                    "Deluxe Double Room", 2650.0, 318.0, "Breakfast,Free WiFi,Cab Desk,24x7 Check-in", 8));
            list.add(new HotelOption(9003, "The Heritage Courtyard " + city, city,
                    "Civic Center, " + city, "Main Market", 2.8, 5, 4.7, 940,
                    "Executive Suite", 5800.0, 1044.0, "Pool,Breakfast,Spa,Airport/Station Transfer", 4));
        }
        return list;
    }

    private List<TouristPlace> loadPlacesForDestination(String city, String state) {
        List<TouristPlace> list = new ArrayList<>();
        try (Connection conn = DriverManager.getConnection(dbUrl)) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT * FROM tourist_places WHERE LOWER(city) LIKE ? ORDER BY rating DESC, reviews_lakhs DESC LIMIT 18")) {
                ps.setString(1, "%" + city.toLowerCase() + "%");
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(mapPlace(rs));
                    }
                }
            }
            if (city.toLowerCase().contains("mysur")) {
                List<TouristPlace> extraMysuru = Arrays.asList(
                        new TouristPlace(8101, "Sri Chamarajendra Zoological Gardens", "Mysuru", "Karnataka", "Zoo & Park", "Nature", 4.6, 0.85, 100, 2.5, "Tuesday", "Morning"),
                        new TouristPlace(8102, "St. Philomena's Cathedral", "Mysuru", "Karnataka", "Cathedral", "Gothic Heritage", 4.6, 0.35, 0, 1.0, "None", "Morning"),
                        new TouristPlace(8103, "Karanji Lake & Butterfly Park", "Mysuru", "Karnataka", "Lake", "Nature", 4.4, 0.25, 50, 1.5, "Tuesday", "Afternoon"),
                        new TouristPlace(8104, "Ranganathittu Bird Sanctuary", "Mysuru", "Karnataka", "Sanctuary", "Wildlife", 4.6, 0.40, 75, 2.0, "None", "Morning"),
                        new TouristPlace(8105, "Jaganmohan Palace Art Gallery", "Mysuru", "Karnataka", "Museum", "Heritage", 4.4, 0.20, 60, 1.5, "None", "Afternoon"),
                        new TouristPlace(8106, "Devaraja Market Heritage Walk", "Mysuru", "Karnataka", "Market", "Local Culture", 4.5, 0.30, 0, 1.5, "None", "Evening")
                );
                for (TouristPlace ep : extraMysuru) {
                    if (list.stream().noneMatch(x -> x.name.equalsIgnoreCase(ep.name))) {
                        list.add(ep);
                    }
                }
            }
            if (list.size() < 3 && state != null && !state.isEmpty() && !"India".equals(state)) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT * FROM tourist_places WHERE LOWER(state) LIKE ? ORDER BY rating DESC, reviews_lakhs DESC LIMIT 12")) {
                    ps.setString(1, "%" + state.toLowerCase() + "%");
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            TouristPlace tp = mapPlace(rs);
                            if (list.stream().noneMatch(x -> x.name.equalsIgnoreCase(tp.name))) {
                                list.add(tp);
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }

        if (list.isEmpty()) {
            list.add(new TouristPlace(8001, city + " Heritage Clock Tower & Old Town", city, state,
                    "Heritage", "Local Landmark", 4.5, 0.3, 0, 2.0, "None", "Morning"));
            list.add(new TouristPlace(8002, city + " Central Museum & Cultural Gallery", city, state,
                    "Museum", "Historical", 4.4, 0.2, 50, 2.0, "Monday", "Afternoon"));
            list.add(new TouristPlace(8003, city + " Botanical Park & Lake Promenade", city, state,
                    "Garden", "Nature", 4.6, 0.4, 30, 2.5, "None", "Evening"));
            list.add(new TouristPlace(8004, city + " Local Craft Bazaar & Food Street", city, state,
                    "Market", "Shopping & Cuisine", 4.5, 0.35, 0, 2.0, "None", "Evening"));
        }
        return list;
    }

    private TouristPlace mapPlace(ResultSet rs) throws Exception {
        return new TouristPlace(
                rs.getInt("id"),
                rs.getString("name"),
                rs.getString("city"),
                rs.getString("state"),
                rs.getString("category"),
                rs.getString("significance"),
                rs.getDouble("rating"),
                rs.getDouble("reviews_lakhs"),
                rs.getInt("entry_fee_inr"),
                rs.getDouble("visit_hours"),
                rs.getString("weekly_off"),
                rs.getString("best_time")
        );
    }

    private List<ItineraryDay> buildItinerary(String city, int days, List<TouristPlace> places) {
        List<ItineraryDay> plan = new ArrayList<>();
        String[] periods = {"09:00 Morning", "14:00 Afternoon", "18:00 Evening"};
        int idx = 0;
        for (int d = 1; d <= days; d++) {
            List<Map<String, Object>> slots = new ArrayList<>();
            for (String p : periods) {
                if (idx < places.size()) {
                    TouristPlace tp = places.get(idx++);
                    Map<String, Object> slot = new LinkedHashMap<>();
                    slot.put("time", p);
                    slot.put("place", tp.name);
                    slot.put("category", tp.category);
                    slot.put("durationHrs", tp.visitHours);
                    slot.put("entryFeeInr", tp.entryFeeInr);
                    slot.put("rating", tp.rating);
                    slots.add(slot);
                }
            }
            if (slots.isEmpty()) {
                Map<String, Object> relax = new LinkedHashMap<>();
                relax.put("time", "10:00 Morning");
                relax.put("place", city + " Local Heritage Walk & Souvenir Shopping");
                relax.put("category", "Leisure");
                relax.put("durationHrs", 3.0);
                relax.put("entryFeeInr", 0);
                relax.put("rating", 4.4);
                slots.add(relax);
            }
            String title = (d == 1) ? ("Arrival in " + city + " & Iconic Highlights")
                    : (d == days ? ("Morning Exploration & Return Departure") : (city + " Culture, Nature & Cuisine"));
            plan.add(new ItineraryDay(d, title, slots));
        }
        return plan;
    }

    private List<String> buildLocalFoodTips(String city, String state) {
        String low = city.toLowerCase();
        if (low.contains("bengaluru")) {
            return Arrays.asList("Masala Dosa & Filter Coffee at MTR / Vidyarthi Bhavan", "VV Puram Food Street evening chaat", "Namma Metro Purple/Green Line avoids peak traffic");
        }
        if (low.contains("delhi")) {
            return Arrays.asList("Chandni Chowk Parathe Wali Gali & Jalebi", "Connaught Place / Khan Market cafes", "Use DMRC Metro Tourist Card (₹200/day unlimited)");
        }
        if (low.contains("mumbai")) {
            return Arrays.asList("Vada Pav & Pav Bhaji at Juhu / Chowpatty", "Irani Chai & Bun Maska at South Mumbai cafes", "Suburban Rail + Metro Aqua/Blue Line for fast cross-city travel");
        }
        if (low.contains("chennai")) {
            return Arrays.asList("Filter Kaapi, Idli & Pongal at Mylapore", "Marina Beach sundal & Murugan Idli Shop", "Chennai Metro connects Central, Egmore & Airport directly");
        }
        if (low.contains("hyderabad")) {
            return Arrays.asList("Hyderabadi Dum Biryani & Irani Chai near Charminar", "Osmania Biscuits & Double Ka Meetha", "HMRL Metro links Secunderabad, Nampally & HITEC City");
        }
        if (low.contains("mysuru")) {
            return Arrays.asList("Authentic Mysore Pak at Guru Sweet Mart", "Mylari Dosa near Nazarbad", "Rent a city cab or KSRTC bus for Chamundi Hill & Brindavan Gardens");
        }
        return Arrays.asList(
                "Sample regional thali & street specialties near " + city + " Main Market",
                "Book verified Station/City Cab or local Metro/Auto for sightseeing loops",
                "Carry Govt. Photo ID for Railway Retiring Rooms & monument ticket counters"
        );
    }

    private StationInfo resolvePrimaryStation(String query) {
        if (catalogService == null || query == null || query.trim().isEmpty()) return null;
        Set<String> codes = catalogService.resolveStationCodes(query);
        for (String c : codes) {
            StationInfo si = catalogService.getStation(c);
            if (si != null) return si;
        }
        return null;
    }

    private static String cleanCityLabel(String q) {
        if (q == null || q.trim().isEmpty()) return "Destination";
        String s = q.trim();
        if (s.contains("(") && s.endsWith(")")) {
            s = s.substring(0, s.lastIndexOf('(')).trim();
        }
        return s.substring(0, 1).toUpperCase() + s.substring(1);
    }
}
