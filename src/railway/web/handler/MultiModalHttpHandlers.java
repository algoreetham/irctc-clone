package railway.web.handler;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import railway.model.CoachLayout;
import railway.model.InterchangeRoute;
import railway.model.StationInfo;
import railway.service.MultiModalService;
import railway.service.NetworkCatalogService;
import railway.service.VacationPlannerService;
import railway.web.util.JsonUtil;
import railway.web.util.MultiModalJsonUtil;

/**
 * Modular HTTP handlers for the expanded multi-modal portal:
 * - /api/stations/* (8,990+ stations autocomplete & stats)
 * - /api/trains/network-search & /api/trains/{num}/coaches/*
 * - /api/flights/*, /api/buses/*, /api/metro/*, /api/cab/*
 * - /api/vacation/*, /api/multimodal/*
 */
public class MultiModalHttpHandlers {

    private final NetworkCatalogService catalogService;
    private final MultiModalService multiModalService;
    private final VacationPlannerService vacationService;

    public MultiModalHttpHandlers(NetworkCatalogService catalogService,
                                  MultiModalService multiModalService,
                                  VacationPlannerService vacationService) {
        this.catalogService = catalogService;
        this.multiModalService = multiModalService;
        this.vacationService = vacationService;
    }

    public HttpHandler stationsHandler() {
        return exchange -> {
            if (handlePreflight(exchange)) return;
            String path = exchange.getRequestURI().getPath();
            Map<String, String> q = parseQuery(exchange.getRequestURI().getQuery());
            if (path.endsWith("/stats")) {
                String data = String.format(Locale.ROOT,
                        "{\"stations\":%d,\"trains\":%d,\"loaded\":%b}",
                        catalogService.getStationCount(), catalogService.getTrainCatalogCount(), catalogService.isLoaded());
                sendJson(exchange, 200, JsonUtil.toApiResponseJson(true, "Network catalog stats", data));
                return;
            }
            String query = q.getOrDefault("q", "");
            int limit = parseIntSafe(q.get("limit"), 15);
            List<StationInfo> matches = catalogService.searchStations(query, limit);
            sendJson(exchange, 200, JsonUtil.toApiResponseJson(true,
                    "Found " + matches.size() + " station(s)", MultiModalJsonUtil.stationsToJson(matches)));
        };
    }

    public void handleNetworkTrainSearch(HttpExchange exchange, Map<String, String> q) throws IOException {
        String src = q.get("source");
        String dst = q.get("destination");
        if (src == null || src.trim().isEmpty() || dst == null || dst.trim().isEmpty()) {
            sendJson(exchange, 400, JsonUtil.toApiResponseJson(false, "Source and destination are required.", null));
            return;
        }
        String date = q.getOrDefault("date", "");
        boolean strictDay = !"false".equalsIgnoreCase(q.get("strictDay"));
        boolean includeInterchange = !"false".equalsIgnoreCase(q.get("includeInterchange"));
        int minLayover = parseIntSafe(q.get("minLayover"), 45);
        int maxLayover = parseIntSafe(q.get("maxLayover"), 480);

        List<NetworkCatalogService.DirectTrainResult> direct = catalogService.searchDirectRoutes(src, dst, date, strictDay);
        // If strict day returns 0, also check all-days direct trains as fallback hint
        List<NetworkCatalogService.DirectTrainResult> relaxedDirect = (direct.isEmpty() && strictDay)
                ? catalogService.searchDirectRoutes(src, dst, date, false) : direct;

        List<InterchangeRoute> interchanges = (includeInterchange && direct.size() < 4)
                ? catalogService.searchInterchangeRoutes(src, dst, date, strictDay, minLayover, maxLayover, 12)
                : java.util.Collections.emptyList();

        String data = String.format(Locale.ROOT,
                "{\"directTrains\":%s,\"allDayDirectCount\":%d,\"interchangeRoutes\":%s,\"strictDay\":%b}",
                MultiModalJsonUtil.directTrainsToJson(direct),
                relaxedDirect.size(),
                MultiModalJsonUtil.interchangeRoutesToJson(interchanges),
                strictDay);
        sendJson(exchange, 200, JsonUtil.toApiResponseJson(true,
                String.format("Found %d direct and %d interchange route(s)", direct.size(), interchanges.size()), data));
    }

    public void handleTrainCoaches(HttpExchange exchange, String path, Map<String, String> q) throws IOException {
        // /api/trains/{num}/coaches or /api/trains/{num}/coaches/{coachId}/seats
        String[] parts = path.split("/");
        if (parts.length >= 7 && "seats".equalsIgnoreCase(parts[6])) {
            String trainNum = parts[3];
            String coachId = parts[5];
            String classCode = q.getOrDefault("classCode", "");
            CoachLayout layout = catalogService.getCoachSeatMap(trainNum, coachId, classCode);
            sendJson(exchange, 200, JsonUtil.toApiResponseJson(true, "Coach seat layout", MultiModalJsonUtil.toJson(layout)));
            return;
        }
        if (parts.length >= 5) {
            String trainNum = parts[3];
            List<Map<String, String>> coaches = catalogService.getCoachComposition(trainNum);
            NetworkCatalogService.CatalogTrain ct = catalogService.getCatalogTrain(trainNum);
            String rake = ct != null ? ct.coachComposition : "LOCO - EOG - D1 - S1-S4 - B1-B3 - A1 - SLR";
            String data = String.format("{\"trainNumber\":\"%s\",\"coachComposition\":\"%s\",\"coaches\":%s}",
                    JsonUtil.escape(trainNum.toUpperCase()), JsonUtil.escape(rake), MultiModalJsonUtil.coachesToJson(coaches));
            sendJson(exchange, 200, JsonUtil.toApiResponseJson(true, "Train coach composition", data));
            return;
        }
        sendJson(exchange, 400, JsonUtil.toApiResponseJson(false, "Invalid coach path", null));
    }

    public HttpHandler flightsHandler() {
        return exchange -> {
            if (handlePreflight(exchange)) return;
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();
            Map<String, String> q = parseQuery(exchange.getRequestURI().getQuery());
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/book")) {
                String body = readBody(exchange);
                String flightCode = JsonUtil.extractJsonString(body, "flightCode");
                String airline = JsonUtil.extractJsonString(body, "airlineName");
                String src = JsonUtil.extractJsonString(body, "source");
                String dst = JsonUtil.extractJsonString(body, "destination");
                String date = JsonUtil.extractJsonString(body, "travelDate");
                String pax = JsonUtil.extractJsonString(body, "passengerName");
                String cls = JsonUtil.extractJsonString(body, "cabinClass");
                double fare = JsonUtil.extractJsonDouble(body, "fare", 4200.0);
                String title = (airline != null ? airline : "Domestic Flight") + " " + (flightCode != null ? flightCode : "") + " (" + (cls != null ? cls : "Economy") + ")";
                MultiModalService.MultiModalBooking b = multiModalService.bookMultiModal("FLIGHT", title.trim(), src, dst, date, pax, body, fare);
                sendJson(exchange, 201, JsonUtil.toApiResponseJson(true, "Flight e-Boarding Pass issued: " + b.bookingRef, MultiModalJsonUtil.toJson(b)));
                return;
            }
            List<MultiModalService.FlightOption> list = multiModalService.searchFlights(q.get("source"), q.get("destination"));
            sendJson(exchange, 200, JsonUtil.toApiResponseJson(true, "Found " + list.size() + " flight(s)", MultiModalJsonUtil.flightsToJson(list)));
        };
    }

    public HttpHandler busesHandler() {
        return exchange -> {
            if (handlePreflight(exchange)) return;
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();
            Map<String, String> q = parseQuery(exchange.getRequestURI().getQuery());
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/book")) {
                String body = readBody(exchange);
                String busId = JsonUtil.extractJsonString(body, "busId");
                String operator = JsonUtil.extractJsonString(body, "operator");
                String seats = JsonUtil.extractJsonString(body, "seats");
                String src = JsonUtil.extractJsonString(body, "source");
                String dst = JsonUtil.extractJsonString(body, "destination");
                String date = JsonUtil.extractJsonString(body, "travelDate");
                String pax = JsonUtil.extractJsonString(body, "passengerName");
                double fare = JsonUtil.extractJsonDouble(body, "fare", 750.0);
                String title = (operator != null ? operator : "Bus") + " [" + (busId != null ? busId : "RTC") + "] Seats: " + (seats != null ? seats : "L1");
                MultiModalService.MultiModalBooking b = multiModalService.bookMultiModal("BUS", title, src, dst, date, pax, body, fare);
                sendJson(exchange, 201, JsonUtil.toApiResponseJson(true, "Bus Ticket confirmed: " + b.bookingRef, MultiModalJsonUtil.toJson(b)));
                return;
            }
            List<MultiModalService.BusOption> list = multiModalService.searchBuses(q.get("source"), q.get("destination"));
            sendJson(exchange, 200, JsonUtil.toApiResponseJson(true, "Found " + list.size() + " bus(es)", MultiModalJsonUtil.busesToJson(list)));
        };
    }

    public HttpHandler metroHandler() {
        return exchange -> {
            if (handlePreflight(exchange)) return;
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();
            Map<String, String> q = parseQuery(exchange.getRequestURI().getQuery());
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/book")) {
                String body = readBody(exchange);
                String city = JsonUtil.extractJsonString(body, "city");
                String from = JsonUtil.extractJsonString(body, "from");
                String to = JsonUtil.extractJsonString(body, "to");
                String pax = JsonUtil.extractJsonString(body, "passengerName");
                double fare = JsonUtil.extractJsonDouble(body, "fare", 30.0);
                String title = (city != null ? city : "City") + " Metro QR Pass";
                MultiModalService.MultiModalBooking b = multiModalService.bookMultiModal("METRO", title, from, to, "", pax, body, fare);
                sendJson(exchange, 201, JsonUtil.toApiResponseJson(true, "Metro QR Ticket issued: " + b.bookingRef, MultiModalJsonUtil.toJson(b)));
                return;
            }
            if (path.endsWith("/cities")) {
                List<String> cities = multiModalService.getMetroCities();
                StringBuilder sb = new StringBuilder("[");
                for (int i = 0; i < cities.size(); i++) {
                    if (i > 0) sb.append(",");
                    sb.append("\"").append(JsonUtil.escape(cities.get(i))).append("\"");
                }
                sb.append("]");
                sendJson(exchange, 200, JsonUtil.toApiResponseJson(true, "Metro cities", sb.toString()));
                return;
            }
            if (path.endsWith("/stations")) {
                List<Map<String, String>> sts = multiModalService.getMetroStations(q.get("city"));
                StringBuilder sb = new StringBuilder("[");
                for (int i = 0; i < sts.size(); i++) {
                    if (i > 0) sb.append(",");
                    Map<String, String> m = sts.get(i);
                    sb.append(String.format("{\"name\":\"%s\",\"lines\":\"%s\",\"layout\":\"%s\"}",
                            JsonUtil.escape(m.get("name")), JsonUtil.escape(m.get("lines")), JsonUtil.escape(m.get("layout"))));
                }
                sb.append("]");
                sendJson(exchange, 200, JsonUtil.toApiResponseJson(true, "Metro stations", sb.toString()));
                return;
            }
            if (path.endsWith("/route")) {
                MultiModalService.MetroRouteResult r = multiModalService.findMetroRoute(q.get("city"), q.get("from"), q.get("to"));
                if (r == null) {
                    sendJson(exchange, 404, JsonUtil.toApiResponseJson(false, "No metro path found between selected stations.", null));
                    return;
                }
                sendJson(exchange, 200, JsonUtil.toApiResponseJson(true, "Metro shortest path", MultiModalJsonUtil.toJson(r)));
                return;
            }
            sendJson(exchange, 404, JsonUtil.toApiResponseJson(false, "Unknown metro endpoint", null));
        };
    }

    public HttpHandler cabHandler() {
        return exchange -> {
            if (handlePreflight(exchange)) return;
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();
            Map<String, String> q = parseQuery(exchange.getRequestURI().getQuery());
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/book")) {
                String body = readBody(exchange);
                String vehicle = JsonUtil.extractJsonString(body, "vehicleType");
                String from = JsonUtil.extractJsonString(body, "from");
                String to = JsonUtil.extractJsonString(body, "to");
                String date = JsonUtil.extractJsonString(body, "travelDate");
                String pax = JsonUtil.extractJsonString(body, "passengerName");
                double fare = JsonUtil.extractJsonDouble(body, "fare", 280.0);
                String title = (vehicle != null ? vehicle : "SEDAN") + " Cab Ride";
                MultiModalService.MultiModalBooking b = multiModalService.bookMultiModal("CAB", title, from, to, date, pax, body, fare);
                sendJson(exchange, 201, JsonUtil.toApiResponseJson(true, "Cab Ride confirmed (OTP: 4829): " + b.bookingRef, MultiModalJsonUtil.toJson(b)));
                return;
            }
            double fLat = parseDoubleSafe(q.get("fromLat"), 0.0);
            double fLng = parseDoubleSafe(q.get("fromLng"), 0.0);
            double tLat = parseDoubleSafe(q.get("toLat"), 0.0);
            double tLng = parseDoubleSafe(q.get("toLng"), 0.0);
            MultiModalService.CabEstimate est = multiModalService.estimateCab(
                    q.get("from"), q.get("to"), q.get("vehicle"), fLat, fLng, tLat, tLng);
            sendJson(exchange, 200, JsonUtil.toApiResponseJson(true, "Cab fare estimate", MultiModalJsonUtil.toJson(est)));
        };
    }

    public HttpHandler vacationHandler() {
        return exchange -> {
            if (handlePreflight(exchange)) return;
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();
            Map<String, String> q = parseQuery(exchange.getRequestURI().getQuery());
            if ("POST".equalsIgnoreCase(method) && path.endsWith("/book-room")) {
                String body = readBody(exchange);
                String hotel = JsonUtil.extractJsonString(body, "hotelName");
                String roomType = JsonUtil.extractJsonString(body, "roomType");
                String city = JsonUtil.extractJsonString(body, "city");
                String checkIn = JsonUtil.extractJsonString(body, "checkInDate");
                String pax = JsonUtil.extractJsonString(body, "passengerName");
                int nights = JsonUtil.extractJsonInt(body, "nights", 2);
                double fare = JsonUtil.extractJsonDouble(body, "fare", 3200.0);
                String title = (hotel != null ? hotel : "Hotel Stay") + " (" + (roomType != null ? roomType : "Deluxe") + ", " + nights + "N)";
                MultiModalService.MultiModalBooking b = multiModalService.bookMultiModal("HOTEL", title, city, city, checkIn, pax, body, fare);
                sendJson(exchange, 201, JsonUtil.toApiResponseJson(true, "Hotel Room confirmed: " + b.bookingRef, MultiModalJsonUtil.toJson(b)));
                return;
            }
            String src = q.getOrDefault("source", "Bengaluru");
            String dst = q.getOrDefault("destination", "Mysuru");
            int days = parseIntSafe(q.get("days"), 3);
            int travelers = parseIntSafe(q.get("travelers"), 2);
            String budget = q.getOrDefault("budget", "COMFORT");
            String date = q.getOrDefault("date", "");
            VacationPlannerService.VacationPlan plan = vacationService.planVacation(src, dst, days, budget, travelers, date);
            sendJson(exchange, 200, JsonUtil.toApiResponseJson(true, "Vacation plan generated for " + plan.destCity, MultiModalJsonUtil.toJson(plan)));
        };
    }

    public HttpHandler multiModalHandler() {
        return exchange -> {
            if (handlePreflight(exchange)) return;
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();
            Map<String, String> q = parseQuery(exchange.getRequestURI().getQuery());
            if (path.endsWith("/compare")) {
                String src = q.getOrDefault("source", "Bengaluru");
                String dst = q.getOrDefault("destination", "Chennai");
                Map<String, Object> cmp = multiModalService.compareAllModes(src, dst);
                StringBuilder sb = new StringBuilder("{");
                sb.append("\"source\":\"").append(JsonUtil.escape(src)).append("\",");
                sb.append("\"destination\":\"").append(JsonUtil.escape(dst)).append("\",");
                sb.append("\"directTrainCount\":").append(cmp.get("directTrainCount")).append(",");
                sb.append("\"interchangeCount\":").append(cmp.get("interchangeCount")).append(",");
                sb.append("\"flightCount\":").append(cmp.get("flightCount")).append(",");
                sb.append("\"busCount\":").append(cmp.get("busCount")).append(",");
                NetworkCatalogService.DirectTrainResult dt = (NetworkCatalogService.DirectTrainResult) cmp.get("bestDirectTrain");
                sb.append("\"bestDirectTrain\":").append(dt != null
                        ? MultiModalJsonUtil.directTrainsToJson(java.util.Collections.singletonList(dt)).replaceAll("^\\[|\\]$", "")
                        : "null").append(",");
                railway.model.InterchangeRoute ic = (railway.model.InterchangeRoute) cmp.get("bestInterchange");
                sb.append("\"bestInterchange\":").append(ic != null
                        ? MultiModalJsonUtil.interchangeRoutesToJson(java.util.Collections.singletonList(ic)).replaceAll("^\\[|\\]$", "")
                        : "null").append(",");
                MultiModalService.FlightOption fl = (MultiModalService.FlightOption) cmp.get("bestFlight");
                sb.append("\"bestFlight\":").append(fl != null
                        ? MultiModalJsonUtil.flightsToJson(java.util.Collections.singletonList(fl)).replaceAll("^\\[|\\]$", "")
                        : "null").append(",");
                MultiModalService.BusOption bs = (MultiModalService.BusOption) cmp.get("bestBus");
                sb.append("\"bestBus\":").append(bs != null
                        ? MultiModalJsonUtil.busesToJson(java.util.Collections.singletonList(bs)).replaceAll("^\\[|\\]$", "")
                        : "null").append(",");
                MultiModalService.CabEstimate cab = (MultiModalService.CabEstimate) cmp.get("cabEstimate");
                sb.append("\"cabEstimate\":").append(MultiModalJsonUtil.toJson(cab));
                sb.append("}");
                sendJson(exchange, 200, JsonUtil.toApiResponseJson(true, "Mode comparison", sb.toString()));
                return;
            }
            if ("GET".equalsIgnoreCase(method) && path.endsWith("/bookings")) {
                List<MultiModalService.MultiModalBooking> list = multiModalService.getMultiModalBookings(q.get("mode"));
                sendJson(exchange, 200, JsonUtil.toApiResponseJson(true, "Multi-modal bookings", MultiModalJsonUtil.multiModalBookingsToJson(list)));
                return;
            }
            sendJson(exchange, 404, JsonUtil.toApiResponseJson(false, "Unknown multimodal endpoint", null));
        };
    }

    private boolean handlePreflight(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type, Authorization");
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(204, -1);
            return true;
        }
        return false;
    }

    private void sendJson(HttpExchange exchange, int code, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(code, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private String readBody(HttpExchange exchange) throws IOException {
        try (InputStream is = exchange.getRequestBody()) {
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private Map<String, String> parseQuery(String query) {
        Map<String, String> map = new HashMap<>();
        if (query == null || query.isEmpty()) return map;
        for (String param : query.split("&")) {
            String[] pair = param.split("=", 2);
            if (pair.length == 2) {
                map.put(URLDecoder.decode(pair[0], StandardCharsets.UTF_8),
                        URLDecoder.decode(pair[1], StandardCharsets.UTF_8));
            } else if (pair.length == 1) {
                map.put(URLDecoder.decode(pair[0], StandardCharsets.UTF_8), "");
            }
        }
        return map;
    }

    private int parseIntSafe(String raw, int def) {
        if (raw == null || raw.trim().isEmpty()) return def;
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ex) {
            return def;
        }
    }

    private double parseDoubleSafe(String raw, double def) {
        if (raw == null || raw.trim().isEmpty()) return def;
        try {
            return Double.parseDouble(raw.trim());
        } catch (NumberFormatException ex) {
            return def;
        }
    }
}
