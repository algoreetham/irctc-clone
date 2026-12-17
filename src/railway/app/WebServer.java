package railway.app;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import railway.ai.AiSwarmManager;
import railway.ai.DishaChatbotService;
import railway.exception.BookingNotFoundException;
import railway.exception.RailwayException;
import railway.model.Booking;
import railway.model.BookingStatus;
import railway.model.CoachLayout;
import railway.model.Quota;
import railway.model.StationStop;
import railway.model.TicketClass;
import railway.model.Train;
import railway.model.TrainSchedule;
import railway.model.TrainType;
import railway.repository.BookingRepository;
import railway.repository.FileBookingRepository;
import railway.repository.JdbcBookingRepository;
import railway.service.BookingService;
import railway.service.CancellationPolicy;
import railway.service.DemoPaymentService;
import railway.service.FareCalculatorService;
import railway.service.MultiModalService;
import railway.service.NetworkCatalogService;
import railway.service.TrainService;
import railway.service.VacationPlannerService;
import railway.service.WaitingListWorker;
import railway.web.handler.MultiModalHttpHandlers;
import railway.web.util.JsonUtil;

/**
 * Built-in HTTP Web Server that powers the web UI and REST API.
 * Uses JDK built-in HttpServer (com.sun.net.httpserver).
 * Integrates:
 * - Local AI Concurrent Passenger Swarm ("Tatkal Rush" Simulation)
 * - Ask DISHA 2.0 Local Conversational Assistant
 * Demonstrates Servlets / HTTP Request-Response handling (CO-5, PrO-14, PrO-15).
 */
public class WebServer {
    private static final int PORT = 8080;
    private static final String STATIC_DIR = "src/railway/web/static";

    private final TrainService trainService;
    private final BookingService bookingService;
    private final DemoPaymentService paymentService;
    private final WaitingListWorker waitingListWorker;
    private final AiSwarmManager swarmManager;
    private final DishaChatbotService dishaService;
    private final NetworkCatalogService catalogService;
    private final MultiModalService multiModalService;
    private final VacationPlannerService vacationService;
    private final MultiModalHttpHandlers multiModalHandlers;
    private HttpServer server;

    public WebServer(TrainService trainService, BookingService bookingService, DemoPaymentService paymentService, BookingRepository repo) {
        this.trainService = trainService;
        this.bookingService = bookingService;
        this.paymentService = paymentService;
        String dbUrl = "jdbc:sqlite:data/railway.db";
        this.catalogService = (trainService.getCatalogService() != null)
                ? trainService.getCatalogService()
                : new NetworkCatalogService(dbUrl, trainService);
        this.trainService.setCatalogService(this.catalogService);
        this.multiModalService = new MultiModalService(dbUrl, this.catalogService);
        this.vacationService = new VacationPlannerService(dbUrl, this.catalogService, this.multiModalService);
        this.multiModalHandlers = new MultiModalHttpHandlers(this.catalogService, this.multiModalService, this.vacationService);
        // Multithreaded background worker (CO-3, PrO-8, PrO-9)
        this.waitingListWorker = new WaitingListWorker(bookingService.getAllocationLock(), bookingService, repo);
        // Local AI Swarm & Ask DISHA local chatbot
        this.swarmManager = new AiSwarmManager(trainService, bookingService);
        this.dishaService = new DishaChatbotService(trainService, bookingService, this.swarmManager);
        this.dishaService.setMultiModalServices(this.catalogService, this.multiModalService, this.vacationService);
    }

    public static void main(String[] args) throws IOException {
        TrainService trainService = new TrainService();
        DemoPaymentService paymentService = new DemoPaymentService();

        // Seed additional authentic IRCTC trains & schedules for the web portal
        seedWebPortalTrainsAndSchedules(trainService);
        trainService.setCatalogService(new NetworkCatalogService("jdbc:sqlite:data/railway.db", trainService));

        // Demonstrates JDBC persistence (CO-5, PrO-13)
        BookingRepository repository;
        try {
            Class.forName("org.sqlite.JDBC");
            repository = new JdbcBookingRepository("jdbc:sqlite:data/railway.db", trainService);
        } catch (Throwable t) {
            System.out.println("[Notice] SQLite driver not found in classpath. Falling back to FileBookingRepository.");
            repository = new FileBookingRepository("data/bookings.csv", trainService);
        }

        BookingService bookingService = new BookingService(trainService, paymentService, repository);

        WebServer webServer = new WebServer(trainService, bookingService, paymentService, repository);
        webServer.start(PORT);
    }

    public void start(int port) throws IOException {
        server = HttpServer.create(new InetSocketAddress(port), 0);
        server.setExecutor(Executors.newFixedThreadPool(16));

        // Start background multithreaded worker
        waitingListWorker.start();

        // Start AI passenger swarm in Normal mode
        swarmManager.startContinuousSwarm("NORMAL");

        // API Contexts
        server.createContext("/api/trains", new TrainsHandler());
        server.createContext("/api/bookings", new BookingsHandler());
        server.createContext("/api/ai", new AiHandler());
        server.createContext("/api/stations", multiModalHandlers.stationsHandler());
        server.createContext("/api/flights", multiModalHandlers.flightsHandler());
        server.createContext("/api/buses", multiModalHandlers.busesHandler());
        server.createContext("/api/metro", multiModalHandlers.metroHandler());
        server.createContext("/api/cab", multiModalHandlers.cabHandler());
        server.createContext("/api/vacation", multiModalHandlers.vacationHandler());
        server.createContext("/api/multimodal", multiModalHandlers.multiModalHandler());

        // Static Web UI Context
        server.createContext("/", new StaticFileHandler());

        server.start();
        System.out.println("================================================================");
        System.out.println("   IRCTC-INSPIRED RAILWAY RESERVATION SYSTEM (WEB PORTAL)       ");
        System.out.println("      Alliance University Course Code: E1CSA25306               ");
        System.out.println("================================================================");
        System.out.printf("   🚀 Web Server running at: http://localhost:%d%n", port);
        System.out.printf("   🚆 API Documentation  at: http://localhost:%d/api/trains%n", port);
        System.out.println("   🤖 Local AI Swarm & Ask DISHA 2.0 active!");
        System.out.println("   Press Ctrl+C to stop the server.");
        System.out.println("================================================================\n");
    }

    private static void seedWebPortalTrainsAndSchedules(TrainService trainService) {
        trainService.addTrain(new Train("12007", "Shatabdi Express", "Bengaluru", "Chennai",
                "06:00 AM", "11:00 AM", 60, 420.0));
        trainService.addTrain(new Train("20607", "Vande Bharat Express", "Bengaluru", "Mysuru",
                "05:45 AM", "07:35 AM", 40, 360.0));
        trainService.addTrain(new Train("12658", "Chennai Central Mail", "Bengaluru", "Chennai",
                "10:40 PM", "04:30 AM", 55, 290.0));
        trainService.addTrain(new Train("12610", "Mysuru Express", "Mysuru", "Bengaluru",
                "07:00 AM", "09:40 AM", 50, 180.0));
        trainService.addTrain(new Train("12760", "Charminar Express", "Chennai", "Hyderabad",
                "06:10 PM", "08:00 AM", 45, 520.0));

        TrainSchedule s12007 = new TrainSchedule("12007", "Shatabdi Express");
        s12007.addStop(new StationStop(1, "SBC", "KSR Bengaluru", "--", "06:00 AM", 0, 0, 1));
        s12007.addStop(new StationStop(2, "KJM", "Krishnarajapuram", "06:15 AM", "06:17 AM", 2, 14, 1));
        s12007.addStop(new StationStop(3, "KPD", "Katpadi Jn", "08:48 AM", "08:50 AM", 2, 229, 1));
        s12007.addStop(new StationStop(4, "MAS", "MGR Chennai Central", "11:00 AM", "--", 0, 362, 1));
        trainService.addSchedule(s12007);

        TrainSchedule s20607 = new TrainSchedule("20607", "Vande Bharat Express");
        s20607.addStop(new StationStop(1, "SBC", "KSR Bengaluru", "--", "05:45 AM", 0, 0, 1));
        s20607.addStop(new StationStop(2, "MYA", "Mandya", "06:45 AM", "06:47 AM", 2, 93, 1));
        s20607.addStop(new StationStop(3, "MYS", "Mysuru Jn", "07:35 AM", "--", 0, 139, 1));
        trainService.addSchedule(s20607);

        TrainSchedule s12658 = new TrainSchedule("12658", "Chennai Central Mail");
        s12658.addStop(new StationStop(1, "SBC", "KSR Bengaluru", "--", "10:40 PM", 0, 0, 1));
        s12658.addStop(new StationStop(2, "BWT", "Bangarapet Jn", "11:48 PM", "11:50 PM", 2, 70, 1));
        s12658.addStop(new StationStop(3, "KPD", "Katpadi Jn", "02:13 AM", "02:15 AM", 2, 229, 2));
        s12658.addStop(new StationStop(4, "AJJ", "Arakkonam Jn", "03:13 AM", "03:15 AM", 2, 290, 2));
        s12658.addStop(new StationStop(5, "MAS", "MGR Chennai Central", "04:30 AM", "--", 0, 362, 2));
        trainService.addSchedule(s12658);

        TrainSchedule s12610 = new TrainSchedule("12610", "Mysuru Express");
        s12610.addStop(new StationStop(1, "MYS", "Mysuru Jn", "--", "07:00 AM", 0, 0, 1));
        s12610.addStop(new StationStop(2, "MYA", "Mandya", "07:40 AM", "07:42 AM", 2, 46, 1));
        s12610.addStop(new StationStop(3, "SBC", "KSR Bengaluru", "09:40 AM", "--", 0, 139, 1));
        trainService.addSchedule(s12610);

        TrainSchedule s12760 = new TrainSchedule("12760", "Charminar Express");
        s12760.addStop(new StationStop(1, "MAS", "MGR Chennai Central", "--", "06:10 PM", 0, 0, 1));
        s12760.addStop(new StationStop(2, "NLR", "Nellore", "08:35 PM", "08:37 PM", 2, 176, 1));
        s12760.addStop(new StationStop(3, "BZA", "Vijayawada Jn", "12:15 AM", "12:25 AM", 10, 431, 2));
        s12760.addStop(new StationStop(4, "WL", "Warangal", "03:40 AM", "03:42 AM", 2, 639, 2));
        s12760.addStop(new StationStop(5, "HYB", "Hyderabad Deccan", "08:00 AM", "--", 0, 790, 2));
        trainService.addSchedule(s12760);
    }

    public void stop() {
        if (waitingListWorker != null) {
            waitingListWorker.shutdown();
        }
        if (swarmManager != null) {
            swarmManager.shutdown();
        }
        if (server != null) {
            server.stop(0);
        }
    }

    private class TrainsHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            addCorsHeaders(exchange);
            String method = exchange.getRequestMethod();

            if ("OPTIONS".equalsIgnoreCase(method)) {
                exchange.sendResponseHeaders(204, -1);
                return;
            }

            if (!"GET".equalsIgnoreCase(method)) {
                sendJsonResponse(exchange, 405, JsonUtil.toApiResponseJson(false, "Method not allowed", null));
                return;
            }

            String path = exchange.getRequestURI().getPath();
            Map<String, String> query = parseQueryParams(exchange.getRequestURI().getQuery());

            if (path.equals("/api/trains/network-search")) {
                multiModalHandlers.handleNetworkTrainSearch(exchange, query);
            } else if (path.contains("/coaches")) {
                multiModalHandlers.handleTrainCoaches(exchange, path, query);
            } else if (path.equals("/api/trains/search")) {
                String source = query.get("source");
                String destination = query.get("destination");
                try {
                    List<Train> results = trainService.searchTrains(source, destination);
                    String dataJson = JsonUtil.trainsToJson(results);
                    sendJsonResponse(exchange, 200, JsonUtil.toApiResponseJson(true, "Found " + results.size() + " train(s)", dataJson));
                } catch (RailwayException ex) {
                    sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, ex.getMessage(), null));
                }
            } else if (path.equals("/api/trains/station")) {
                String stationQuery = query.get("q");
                if (stationQuery == null || stationQuery.trim().isEmpty()) {
                    sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Missing station query parameter 'q'.", null));
                    return;
                }
                List<Train> results = trainService.searchTrainsByStation(stationQuery);
                sendJsonResponse(exchange, 200, JsonUtil.toApiResponseJson(true, "Found " + results.size() + " train(s) halting at " + stationQuery.trim(), JsonUtil.trainsToJson(results)));
            } else if (path.equals("/api/trains/corridor")) {
                String from = query.get("from");
                String to = query.get("to");
                if (from == null || from.trim().isEmpty() || to == null || to.trim().isEmpty()) {
                    sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Query parameters 'from' and 'to' are required.", null));
                    return;
                }
                if (from.trim().equalsIgnoreCase(to.trim())) {
                    sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Origin and destination corridor stations cannot be identical.", null));
                    return;
                }
                List<Train> results = trainService.searchTrainsStoppingBetween(from, to);
                sendJsonResponse(exchange, 200, JsonUtil.toApiResponseJson(true,
                        "Found " + results.size() + " corridor train(s) between " + from.trim() + " and " + to.trim(),
                        JsonUtil.trainsToJson(results)));
            } else if (path.equals("/api/trains/fare")) {
                String trainNumber = query.get("trainNumber");
                if (trainNumber == null || trainNumber.trim().isEmpty()) {
                    sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Train number is required.", null));
                    return;
                }
                TicketClass ticketClass = TicketClass.GENERAL;
                if (query.get("ticketClass") != null && !query.get("ticketClass").trim().isEmpty()) {
                    ticketClass = TicketClass.fromString(query.get("ticketClass"));
                    if (ticketClass == null) {
                        sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Invalid ticketClass: " + query.get("ticketClass"), null));
                        return;
                    }
                }
                Quota quota = Quota.fromString(query.get("quota"));
                int age = 30;
                int seats = 1;
                try {
                    if (query.get("age") != null && !query.get("age").trim().isEmpty()) {
                        age = Integer.parseInt(query.get("age").trim());
                    }
                    if (query.get("seats") != null && !query.get("seats").trim().isEmpty()) {
                        seats = Integer.parseInt(query.get("seats").trim());
                    }
                } catch (NumberFormatException ex) {
                    sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Invalid numeric age or seats parameter.", null));
                    return;
                }
                if (age <= 0 || age > 120 || seats <= 0) {
                    sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Age must be 1-120 and seats must be positive.", null));
                    return;
                }
                String disabilityCard = query.get("disabilityCard");
                try {
                    FareCalculatorService.FareBreakdown breakdown = bookingService.estimateFare(
                            trainNumber, age, ticketClass, quota, seats, disabilityCard);
                    sendJsonResponse(exchange, 200, JsonUtil.toApiResponseJson(true, "Fare estimate", JsonUtil.toJson(breakdown)));
                } catch (RailwayException ex) {
                    sendJsonResponse(exchange, 404, JsonUtil.toApiResponseJson(false, ex.getMessage(), null));
                }
            } else if (path.endsWith("/schedule")) {
                // /api/trains/{number}/schedule
                String trainNum = extractTrainNumberFromSubPath(path);
                if (trainNum == null) {
                    sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Invalid schedule URL", null));
                    return;
                }
                TrainSchedule schedule = trainService.getTrainSchedule(trainNum);
                if (schedule != null) {
                    sendJsonResponse(exchange, 200, JsonUtil.toApiResponseJson(true, "Schedule for " + trainNum, JsonUtil.toJson(schedule)));
                } else {
                    sendJsonResponse(exchange, 404, JsonUtil.toApiResponseJson(false, "No schedule found for " + trainNum, null));
                }
            } else if (path.endsWith("/live")) {
                // /api/trains/{number}/live
                String trainNum = extractTrainNumberFromSubPath(path);
                if (trainNum == null) {
                    sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Invalid live status URL", null));
                    return;
                }
                TrainSchedule schedule = trainService.getTrainSchedule(trainNum);
                if (schedule != null) {
                    int progress = 45;
                    if (query.containsKey("progress") && !query.get("progress").trim().isEmpty()) {
                        try {
                            progress = Integer.parseInt(query.get("progress").trim());
                        } catch (NumberFormatException ex) {
                            sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Invalid progress value; expected integer 0-100.", null));
                            return;
                        }
                    }
                    progress = Math.max(0, Math.min(100, progress));
                    String dataJson = JsonUtil.toLiveStatusJson(schedule, progress);
                    sendJsonResponse(exchange, 200, JsonUtil.toApiResponseJson(true, "Live status", dataJson));
                } else {
                    sendJsonResponse(exchange, 404, JsonUtil.toApiResponseJson(false, "No schedule found for " + trainNum, null));
                }
            } else if (path.endsWith("/segment")) {
                // /api/trains/{number}/segment?from=...&to=...
                String trainNum = extractTrainNumberFromSubPath(path);
                if (trainNum == null) {
                    sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Invalid segment URL", null));
                    return;
                }
                String from = query.get("from");
                String to = query.get("to");
                if (from == null || from.trim().isEmpty() || to == null || to.trim().isEmpty()) {
                    sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Query parameters 'from' and 'to' are required.", null));
                    return;
                }
                TrainSchedule schedule = trainService.getTrainSchedule(trainNum);
                if (schedule == null) {
                    sendJsonResponse(exchange, 404, JsonUtil.toApiResponseJson(false, "No schedule found for " + trainNum, null));
                    return;
                }
                String segmentJson = JsonUtil.toScheduleSegmentJson(schedule, from, to);
                if (segmentJson == null) {
                    sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Invalid or reversed station segment: " + from + " -> " + to, null));
                    return;
                }
                sendJsonResponse(exchange, 200, JsonUtil.toApiResponseJson(true, "Schedule segment", segmentJson));
            } else if (path.endsWith("/fare-matrix")) {
                // /api/trains/{number}/fare-matrix?quota=...&age=...&seats=...&disabilityCard=...
                String trainNum = extractTrainNumberFromSubPath(path);
                if (trainNum == null) {
                    sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Invalid fare-matrix URL", null));
                    return;
                }
                Train train = trainService.getTrainByNumber(trainNum);
                if (train == null) {
                    sendJsonResponse(exchange, 404, JsonUtil.toApiResponseJson(false, "Train not found: " + trainNum, null));
                    return;
                }
                Quota quota = Quota.fromString(query.get("quota"));
                int age = 30;
                int seats = 1;
                try {
                    if (query.get("age") != null && !query.get("age").trim().isEmpty()) {
                        age = Integer.parseInt(query.get("age").trim());
                    }
                    if (query.get("seats") != null && !query.get("seats").trim().isEmpty()) {
                        seats = Integer.parseInt(query.get("seats").trim());
                    }
                } catch (NumberFormatException ex) {
                    sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Invalid numeric age or seats parameter.", null));
                    return;
                }
                if (age <= 0 || age > 120 || seats <= 0) {
                    sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Age must be 1-120 and seats must be positive.", null));
                    return;
                }
                try {
                    java.util.Map<TicketClass, FareCalculatorService.FareBreakdown> matrix =
                            bookingService.estimateFareMatrix(trainNum, age, quota, seats, query.get("disabilityCard"));
                    sendJsonResponse(exchange, 200, JsonUtil.toApiResponseJson(true, "Fare matrix", JsonUtil.toFareMatrixJson(train, matrix)));
                } catch (RailwayException ex) {
                    sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, ex.getMessage(), null));
                }
            } else if (path.endsWith("/coach-preview")) {
                // /api/trains/{number}/coach-preview?ticketClass=3A&coachId=B1
                String trainNum = extractTrainNumberFromSubPath(path);
                if (trainNum == null) {
                    sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Invalid coach-preview URL", null));
                    return;
                }
                Train train = trainService.getTrainByNumber(trainNum);
                if (train == null) {
                    sendJsonResponse(exchange, 404, JsonUtil.toApiResponseJson(false, "Train not found: " + trainNum, null));
                    return;
                }
                TicketClass tc = train.getTrainType().isChairCarService() ? TicketClass.CHAIR_CAR : TicketClass.AC;
                String classParam = query.get("ticketClass");
                if (classParam != null && !classParam.trim().isEmpty()) {
                    TicketClass parsed = TicketClass.fromString(classParam);
                    if (parsed == null) {
                        sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Invalid ticketClass: " + classParam, null));
                        return;
                    }
                    tc = parsed;
                }
                CoachLayout layout = CoachLayout.buildForClass(query.get("coachId"), tc, train.getOccupancyPercent() / 100.0);
                sendJsonResponse(exchange, 200, JsonUtil.toApiResponseJson(true, "Coach preview", JsonUtil.toCoachSummaryJson(layout)));
            } else if (path.endsWith("/waiting-list")) {
                // /api/trains/{number}/waiting-list
                String trainNum = extractTrainNumberFromSubPath(path);
                if (trainNum == null) {
                    sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Invalid waiting list URL", null));
                    return;
                }
                List<Booking> wl = bookingService.getWaitingList(trainNum);
                sendJsonResponse(exchange, 200, JsonUtil.toApiResponseJson(true, "Waiting list for " + trainNum, JsonUtil.bookingsToJson(wl)));
            } else if (path.startsWith("/api/trains/")) {
                String trainNum = path.substring("/api/trains/".length()).trim();
                Train t = trainService.getTrainByNumber(trainNum);
                if (t != null) {
                    sendJsonResponse(exchange, 200, JsonUtil.toApiResponseJson(true, "Train details", JsonUtil.toJson(t)));
                } else {
                    sendJsonResponse(exchange, 404, JsonUtil.toApiResponseJson(false, "Train not found: " + trainNum, null));
                }
            } else {
                String typeParam = query.get("type");
                boolean availableOnly = "true".equalsIgnoreCase(query.get("availableOnly"));
                if (typeParam != null && !typeParam.trim().isEmpty() && !"ALL".equalsIgnoreCase(typeParam.trim())) {
                    TrainType filterType = TrainType.fromString(typeParam);
                    if (filterType != null) {
                        List<Train> filtered = trainService.getTrainsByType(filterType, availableOnly);
                        sendJsonResponse(exchange, 200, JsonUtil.toApiResponseJson(true, filterType.getDisplayName() + " trains", JsonUtil.trainsToJson(filtered)));
                    } else {
                        sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Invalid train type: " + typeParam, null));
                    }
                } else {
                    List<Train> all = trainService.getTrainsByType(null, availableOnly);
                    sendJsonResponse(exchange, 200, JsonUtil.toApiResponseJson(true, "All demo trains", JsonUtil.trainsToJson(all)));
                }
            }
        }

        private String extractTrainNumberFromSubPath(String path) {
            String[] parts = path.split("/");
            if (parts.length < 5) {
                return null;
            }
            String trainNum = parts[parts.length - 2].trim();
            return trainNum.isEmpty() ? null : trainNum;
        }
    }

    private class BookingsHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            addCorsHeaders(exchange);
            String method = exchange.getRequestMethod();

            if ("OPTIONS".equalsIgnoreCase(method)) {
                exchange.sendResponseHeaders(204, -1);
                return;
            }

            String path = exchange.getRequestURI().getPath();
            Map<String, String> query = parseQueryParams(exchange.getRequestURI().getQuery());

            if ("POST".equalsIgnoreCase(method)) {
                if (path.endsWith("/cancel")) {
                    String[] parts = path.split("/");
                    if (parts.length >= 4) {
                        String pnr = parts[parts.length - 2].trim();
                        String body = readRequestBody(exchange);
                        double hours = 72.0;
                        if (query.containsKey("hours") && !query.get("hours").trim().isEmpty()) {
                            try {
                                hours = Double.parseDouble(query.get("hours").trim());
                            } catch (NumberFormatException ex) {
                                sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Invalid hours parameter.", null));
                                return;
                            }
                        } else if (body != null && body.contains("\"hours\"")) {
                            hours = JsonUtil.extractJsonDouble(body, "hours", 72.0);
                        }
                        if (hours < 0) {
                            sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Hours before departure cannot be negative.", null));
                            return;
                        }
                        try {
                            Booking cancelled = bookingService.cancelBooking(pnr, hours);
                            sendJsonResponse(exchange, 200, JsonUtil.toApiResponseJson(true, "Booking cancelled successfully", JsonUtil.toJson(cancelled)));
                        } catch (BookingNotFoundException ex) {
                            sendJsonResponse(exchange, 404, JsonUtil.toApiResponseJson(false, ex.getMessage(), null));
                        } catch (RailwayException ex) {
                            sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, ex.getMessage(), null));
                        }
                    } else {
                        sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Invalid cancellation URL", null));
                    }
                } else {
                    String body = readRequestBody(exchange);
                    String trainNumber = JsonUtil.extractJsonString(body, "trainNumber");
                    String passengerName = JsonUtil.extractJsonString(body, "passengerName");
                    int passengerAge = JsonUtil.extractJsonInt(body, "passengerAge", 0);
                    int seatCount = JsonUtil.extractJsonInt(body, "seatCount", 0);
                    String ticketClassStr = JsonUtil.extractJsonString(body, "ticketClass");
                    String quota = JsonUtil.extractJsonString(body, "quota");
                    String disabilityCard = JsonUtil.extractJsonString(body, "disabilityCard");
                    String preferredSeats = JsonUtil.extractJsonString(body, "preferredSeats");
                    boolean simulateFailure = JsonUtil.extractJsonBool(body, "simulateFailure", false);

                    TicketClass ticketClass = TicketClass.GENERAL;
                    if (ticketClassStr != null && !ticketClassStr.trim().isEmpty()) {
                        TicketClass parsed = TicketClass.fromString(ticketClassStr);
                        if (parsed == null) {
                            sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Invalid ticketClass: " + ticketClassStr, null));
                            return;
                        }
                        ticketClass = parsed;
                    }

                    paymentService.setSimulateFailure(simulateFailure);

                    try {
                        Booking booking = bookingService.bookTicket(
                                trainNumber, passengerName, passengerAge, seatCount, ticketClass, quota, disabilityCard, preferredSeats);
                        String msg = booking.isWaitingList()
                                ? ("Booking registered on WAITING LIST (Rank: " + booking.getStatusLabel() + ")")
                                : (booking.isTatkal() ? "⚡ Tatkal booking confirmed!" : "Booking confirmed!");
                        sendJsonResponse(exchange, 201, JsonUtil.toApiResponseJson(true, msg, JsonUtil.toJson(booking)));
                    } catch (RailwayException ex) {
                        sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, ex.getMessage(), null));
                    } finally {
                        paymentService.setSimulateFailure(false);
                    }
                }
            } else if ("GET".equalsIgnoreCase(method)) {
                if (path.equals("/api/bookings") || path.equals("/api/bookings/")) {
                    String statusParam = query.get("status");
                    String trainParam = query.get("trainNumber");
                    List<Booking> results;
                    if (statusParam != null && !statusParam.trim().isEmpty() && !"ALL".equalsIgnoreCase(statusParam.trim())) {
                        BookingStatus statusFilter = BookingStatus.fromString(statusParam);
                        if (statusFilter == null) {
                            sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Invalid booking status: " + statusParam, null));
                            return;
                        }
                        results = bookingService.getBookingsByStatus(statusFilter);
                    } else if (trainParam != null && !trainParam.trim().isEmpty()) {
                        results = bookingService.getBookingsByTrain(trainParam);
                    } else {
                        results = bookingService.getBookingHistory();
                    }
                    sendJsonResponse(exchange, 200, JsonUtil.toApiResponseJson(true, "Booking history", JsonUtil.bookingsToJson(results)));
                } else if (path.equals("/api/bookings/stats")) {
                    int confirmed = bookingService.getBookingCountByStatus(BookingStatus.CONFIRMED);
                    int wl = bookingService.getBookingCountByStatus(BookingStatus.WAITING_LIST);
                    int cancelled = bookingService.getBookingCountByStatus(BookingStatus.CANCELLED);
                    int active = bookingService.getActiveBookingCount();
                    int total = confirmed + wl + cancelled;
                    int tatkalCount = bookingService.getBookingCountByQuota(Quota.TATKAL)
                            + bookingService.getBookingCountByQuota(Quota.PREMIUM_TATKAL);
                    int seniorCount = bookingService.getBookingCountByQuota(Quota.SENIOR_CITIZEN);
                    int divyangCount = bookingService.getBookingCountByQuota(Quota.DIVYANGJAN);
                    Booking latest = bookingService.getLatestBooking();
                    String latestPnr = latest != null ? JsonUtil.escape(latest.getPnr()) : "";
                    double netRevenue = bookingService.getTotalCollectedRevenue();
                    String statsJson = String.format(Locale.ROOT,
                            "{\"total\":%d,\"confirmed\":%d,\"waitingList\":%d,\"cancelled\":%d,\"active\":%d,"
                            + "\"tatkalCount\":%d,\"seniorCount\":%d,\"divyangCount\":%d,\"latestPnr\":\"%s\",\"netRevenue\":%.2f}",
                            total, confirmed, wl, cancelled, active,
                            tatkalCount, seniorCount, divyangCount, latestPnr, netRevenue);
                    sendJsonResponse(exchange, 200, JsonUtil.toApiResponseJson(true, "Booking stats", statsJson));
                } else if (path.endsWith("/refund-preview")) {
                    String[] parts = path.split("/");
                    if (parts.length < 5) {
                        sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Invalid refund preview URL", null));
                        return;
                    }
                    String pnr = parts[parts.length - 2].trim();
                    double hours = 72.0;
                    if (query.containsKey("hours") && !query.get("hours").trim().isEmpty()) {
                        try {
                            hours = Double.parseDouble(query.get("hours").trim());
                        } catch (NumberFormatException ex) {
                            sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, "Invalid numeric hours parameter.", null));
                            return;
                        }
                    }
                    try {
                        CancellationPolicy.RefundResult refund = bookingService.previewRefund(pnr, hours);
                        sendJsonResponse(exchange, 200, JsonUtil.toApiResponseJson(true, "Refund preview", JsonUtil.toJson(refund)));
                    } catch (BookingNotFoundException ex) {
                        sendJsonResponse(exchange, 404, JsonUtil.toApiResponseJson(false, ex.getMessage(), null));
                    } catch (RailwayException ex) {
                        sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, ex.getMessage(), null));
                    }
                } else {
                    String pnr = path.substring("/api/bookings/".length()).trim();
                    try {
                        Booking b = bookingService.getBooking(pnr);
                        sendJsonResponse(exchange, 200, JsonUtil.toApiResponseJson(true, "Booking details", JsonUtil.toJson(b)));
                    } catch (BookingNotFoundException ex) {
                        sendJsonResponse(exchange, 404, JsonUtil.toApiResponseJson(false, ex.getMessage(), null));
                    } catch (RailwayException ex) {
                        sendJsonResponse(exchange, 400, JsonUtil.toApiResponseJson(false, ex.getMessage(), null));
                    }
                }
            } else {
                sendJsonResponse(exchange, 405, JsonUtil.toApiResponseJson(false, "Method not allowed", null));
            }
        }
    }

    private class AiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            addCorsHeaders(exchange);
            String method = exchange.getRequestMethod();

            if ("OPTIONS".equalsIgnoreCase(method)) {
                exchange.sendResponseHeaders(204, -1);
                return;
            }

            String path = exchange.getRequestURI().getPath();
            Map<String, String> query = parseQueryParams(exchange.getRequestURI().getQuery());

            if (path.equals("/api/ai/feed")) {
                if (!"GET".equalsIgnoreCase(method)) {
                    sendJsonResponse(exchange, 405, JsonUtil.toApiResponseJson(false, "Method not allowed", null));
                    return;
                }
                int limit = 30;
                if (query.containsKey("limit")) {
                    try { limit = Integer.parseInt(query.get("limit")); } catch (Exception ignored) {}
                }
                sendJsonResponse(exchange, 200, JsonUtil.toApiResponseJson(true, "AI Activity Feed", swarmManager.getFeedJson(limit)));

            } else if (path.equals("/api/ai/rush")) {
                if (!"POST".equalsIgnoreCase(method)) {
                    sendJsonResponse(exchange, 405, JsonUtil.toApiResponseJson(false, "Method not allowed", null));
                    return;
                }
                String body = readRequestBody(exchange);
                String trainNumber = query.get("trainNumber");
                if (trainNumber == null) trainNumber = JsonUtil.extractJsonString(body, "trainNumber");
                if (trainNumber == null || trainNumber.trim().isEmpty()) trainNumber = "DEMO101";

                int calculated = swarmManager.calculateTatkalBotCount(trainNumber);
                int count = calculated;
                if (query.containsKey("count")) {
                    try { 
                        int c = Integer.parseInt(query.get("count")); 
                        if (c > 15) count = c;
                    } catch (Exception ignored) {}
                } else {
                    int bodyCount = JsonUtil.extractJsonInt(body, "count", 0);
                    if (bodyCount > 15) count = bodyCount;
                }

                swarmManager.triggerTatkalRush(trainNumber, count);
                String msg = String.format("⚡ 10:00 AM TATKAL RUSH LIVE! Dispatched %d AI passengers exclusively on TATKAL quota for %s (50%% of capacity, min >15 bots)!",
                        count, trainNumber);
                String data = String.format("{\"trainNumber\":\"%s\",\"botCount\":%d,\"quota\":\"TATKAL\"}", trainNumber, count);
                sendJsonResponse(exchange, 200, JsonUtil.toApiResponseJson(true, msg, data));

            } else if (path.equals("/api/ai/toggle")) {
                if (!"POST".equalsIgnoreCase(method)) {
                    sendJsonResponse(exchange, 405, JsonUtil.toApiResponseJson(false, "Method not allowed", null));
                    return;
                }
                String body = readRequestBody(exchange);
                String mode = query.get("mode");
                if (mode == null) mode = JsonUtil.extractJsonString(body, "mode");
                if (mode == null) mode = "NORMAL";

                swarmManager.startContinuousSwarm(mode);
                String statusJson = String.format("{\"active\":%b,\"mode\":\"%s\"}", swarmManager.isSwarmActive(), swarmManager.getSwarmSpeedMode());
                sendJsonResponse(exchange, 200, JsonUtil.toApiResponseJson(true, "Swarm mode updated to " + mode, statusJson));

            } else if (path.equals("/api/ai/status")) {
                String statusJson = String.format("{\"active\":%b,\"mode\":\"%s\"}", swarmManager.isSwarmActive(), swarmManager.getSwarmSpeedMode());
                sendJsonResponse(exchange, 200, JsonUtil.toApiResponseJson(true, "Swarm status", statusJson));

            } else if (path.equals("/api/ai/disha")) {
                if (!"POST".equalsIgnoreCase(method)) {
                    sendJsonResponse(exchange, 405, JsonUtil.toApiResponseJson(false, "Method not allowed", null));
                    return;
                }
                String body = readRequestBody(exchange);
                String message = JsonUtil.extractJsonString(body, "message");
                if (message == null || message.trim().isEmpty()) {
                    message = query.get("message");
                }

                DishaChatbotService.ChatResponse reply = dishaService.processMessage(message);
                sendJsonResponse(exchange, 200, JsonUtil.toApiResponseJson(true, "Ask DISHA Response", reply.toJson()));

            } else {
                sendJsonResponse(exchange, 404, JsonUtil.toApiResponseJson(false, "Unknown AI endpoint: " + path, null));
            }
        }
    }

    private class StaticFileHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            if (path.equals("/") || path.isEmpty()) {
                path = "/index.html";
            }

            File file = new File(STATIC_DIR, path);
            if (!file.exists() || file.isDirectory()) {
                file = new File(STATIC_DIR, "index.html");
            }

            if (!file.exists()) {
                String notFound = "<h1>404 Not Found</h1>";
                exchange.sendResponseHeaders(404, notFound.length());
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(notFound.getBytes(StandardCharsets.UTF_8));
                }
                return;
            }

            String contentType = "text/html; charset=UTF-8";
            if (path.endsWith(".css")) {
                contentType = "text/css; charset=UTF-8";
            } else if (path.endsWith(".js") || path.endsWith(".mjs")) {
                contentType = "application/javascript; charset=UTF-8";
            } else if (path.endsWith(".glb")) {
                contentType = "model/gltf-binary";
            } else if (path.endsWith(".gltf")) {
                contentType = "model/gltf+json; charset=UTF-8";
            } else if (path.endsWith(".json")) {
                contentType = "application/json; charset=UTF-8";
            } else if (path.endsWith(".png")) {
                contentType = "image/png";
            } else if (path.endsWith(".jpg") || path.endsWith(".jpeg")) {
                contentType = "image/jpeg";
            } else if (path.endsWith(".svg")) {
                contentType = "image/svg+xml";
            }

            byte[] bytes = Files.readAllBytes(file.toPath());
            exchange.getResponseHeaders().set("Content-Type", contentType);
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        }
    }

    private void addCorsHeaders(HttpExchange exchange) {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type, Authorization");
    }

    private void sendJsonResponse(HttpExchange exchange, int statusCode, String responseJson) throws IOException {
        byte[] bytes = responseJson.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private String readRequestBody(HttpExchange exchange) throws IOException {
        try (InputStream is = exchange.getRequestBody()) {
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private Map<String, String> parseQueryParams(String query) {
        Map<String, String> map = new HashMap<>();
        if (query == null || query.isEmpty()) {
            return map;
        }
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
}
