package railway.test;

import java.io.File;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import railway.ai.AiEvent;
import railway.ai.AiPassengerBot;
import railway.ai.AiSwarmManager;
import railway.model.AllocatedSeat;
import railway.model.BerthType;
import railway.model.Booking;
import railway.model.BookingStatus;
import railway.model.DivyangPassenger;
import railway.model.GeneralTicket;
import railway.model.Passenger;
import railway.model.Quota;
import railway.model.SeniorPassenger;
import railway.model.SleeperTicket;
import railway.model.StationStop;
import railway.model.Ticket;
import railway.model.TicketClass;
import railway.model.Train;
import railway.model.TrainSchedule;
import railway.model.TrainType;
import railway.model.VandeBharatTicket;
import railway.repository.FileBookingRepository;
import railway.repository.JdbcBookingRepository;
import railway.service.BookingService;
import railway.service.DemoPaymentService;
import railway.service.NetworkCatalogService;
import railway.service.TrainService;
import railway.web.dto.ApiResponse;
import railway.web.dto.BookingRequest;
import railway.web.util.JsonUtil;

/**
 * Focused unit test runner covering edge cases and helper methods across
 * domain models, JSON utilities, repositories, AI swarm telemetry, and payment services.
 */
public class EdgeCaseUnitTestRunner {
    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        System.out.println("================================================================");
        System.out.println("   RUNNING EDGE-CASE UNIT TEST SUITE (DOMAIN / REPO / AI / JSON) ");
        System.out.println("================================================================\n");

        testPassengerHelpers();
        testQuotaAndAllocatedSeatHelpers();
        testStationStopAndScheduleHelpers();
        testTrainAndVandeBharatHelpers();
        testBookingStatusAndTrainTypeHelpers();
        testJsonUtilExtensions();
        testRepositoryQueriesAndGuards();
        testAiSwarmAndEventHelpers();
        testPaymentServiceAndApiResponse();
        testNetworkCatalogTrainServiceAndBookingRequest();

        System.out.println("\n================================================================");
        System.out.printf("   EDGE-CASE TEST SUMMARY: %d PASSED, %d FAILED (TOTAL %d)%n",
                passed, failed, (passed + failed));
        System.out.println("================================================================");

        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void check(String name, boolean condition, String details) {
        if (condition) {
            System.out.printf("[PASS] %-44s - %s%n", name, details);
            passed++;
        } else {
            System.err.printf("[FAIL] %-44s - %s%n", name, details);
            failed++;
        }
    }

    private static void testPassengerHelpers() {
        Passenger child = new Passenger("Aarav", 8);
        Passenger adult = new Passenger("Meera", 32);
        SeniorPassenger senior = new SeniorPassenger("Raghav", 66);
        DivyangPassenger divyang = new DivyangPassenger("Kiran", 28, "udid-98765432");

        boolean ok = child.isChild()
                && "Child".equals(child.getAgeGroupLabel())
                && !adult.hasConcession()
                && "Adult".equals(adult.getAgeGroupLabel())
                && senior.hasConcession()
                && Math.abs(senior.getDiscountPercent() - 40.0) < 0.01
                && SeniorPassenger.isEligibleAge(60)
                && !SeniorPassenger.isEligibleAge(59)
                && "Senior Citizen".equals(senior.getAgeGroupLabel())
                && Math.abs(divyang.getDiscountPercent() - 50.0) < 0.01
                && "*********5432".equals(divyang.getMaskedDisabilityCardNumber())
                && divyang.isConcessionEligibleForQuota(Quota.GENERAL)
                && !divyang.isConcessionEligibleForQuota(Quota.TATKAL);

        check("Passenger/Senior/Divyang helpers", ok,
                "Verified age brackets, discount %, UDID masking, and quota concession checks");
    }

    private static void testQuotaAndAllocatedSeatHelpers() {
        Passenger adult = new Passenger("Neha", 29);
        SeniorPassenger senior = new SeniorPassenger("Suresh", 65);
        DivyangPassenger divyang = new DivyangPassenger("Anil", 35, "UDID-12345");

        boolean quotaOk = Math.abs(Quota.TATKAL.getSurgeMultiplier() - 1.30) < 0.001
                && Math.abs(Quota.PREMIUM_TATKAL.getSurgeMultiplier() - 1.50) < 0.001
                && Quota.SENIOR_CITIZEN.isPassengerEligible(senior)
                && !Quota.SENIOR_CITIZEN.isPassengerEligible(adult)
                && Quota.DIVYANGJAN.isPassengerEligible(divyang)
                && !Quota.DIVYANGJAN.isPassengerEligible(adult)
                && Quota.TATKAL.getBadgeLabel().contains("TQ");

        AllocatedSeat parsedLb = AllocatedSeat.parse("b1-12 (LB)");
        AllocatedSeat parsedSu = AllocatedSeat.parse("S4-64 (SU)");
        AllocatedSeat parsedDefault = AllocatedSeat.parse("C2-5");
        AllocatedSeat invalidNull = AllocatedSeat.parse("bad-input");
        AllocatedSeat zeroSeat = AllocatedSeat.parse("B1-0 (LB)");

        boolean seatOk = parsedLb != null
                && "B1".equals(parsedLb.getCoach())
                && parsedLb.getSeatNumber() == 12
                && parsedLb.getBerthType() == BerthType.LOWER
                && !parsedLb.isSideBerth()
                && parsedSu != null
                && parsedSu.isSideBerth()
                && parsedSu.isUpperBerth()
                && parsedDefault != null
                && parsedDefault.getBerthType() == BerthType.LOWER
                && invalidNull == null
                && zeroSeat == null;

        check("Quota eligibility & AllocatedSeat.parse", quotaOk && seatOk,
                "Verified quota eligibility, surge multiplier, badge label, and seat string parsing");
    }

    private static void testStationStopAndScheduleHelpers() {
        TrainSchedule schedule = new TrainSchedule("DEMO999", "Test Corridor Express");
        StationStop stop1 = new StationStop(1, "SBC", "KSR Bengaluru", "--", "06:00", 0, 0, 1);
        StationStop stop2 = new StationStop(2, "KPD", "Katpadi Jn", "09:10", "09:15", 5, 229, 1);
        StationStop stop3 = new StationStop(3, "MAS", "MGR Chennai Central", "11:45", "--", 0, 359, 1);
        schedule.addStop(stop3);
        schedule.addStop(stop1);
        schedule.addStop(stop2);

        List<StationStop> segment = schedule.getStopsBetween("sbc", "katpadi");
        List<StationStop> reversed = schedule.getStopsBetween("MAS", "SBC");

        boolean ok = stop1.matchesCodeOrName("sbc")
                && stop2.matchesCodeOrName("katpadi")
                && !stop2.matchesCodeOrName(null)
                && "06:00".equals(stop1.getEffectiveTime())
                && "11:45".equals(stop3.getEffectiveTime())
                && schedule.getTotalHaltMinutes() == 5
                && schedule.getJourneyDays() == 1
                && segment.size() == 2
                && "SBC".equals(segment.get(0).getStationCode())
                && "KPD".equals(segment.get(1).getStationCode())
                && reversed.isEmpty()
                && schedule.getNextStopAfter(0) != null
                && "KPD".equals(schedule.getNextStopAfter(0).getStationCode())
                && schedule.getNextStopAfter(100) == null;

        check("StationStop & TrainSchedule helpers", ok,
                "Verified stop matching, halt sum, journey days, segment slice, and next-stop lookup");
    }

    private static void testTrainAndVandeBharatHelpers() {
        try {
            Train train = new Train("VB900", "Vande Bharat Express", "Bengaluru", "Chennai", "06:00", "10:30", 10, 1000.0);
            boolean initial = train.matchesEndpoint("bengaluru")
                    && train.matchesEndpoint("CHENNAI")
                    && !train.matchesEndpoint("Mumbai")
                    && "AVAILABLE".equals(train.getAvailabilityStatusLabel())
                    && !train.isLowAvailability();

            train.reserveSeats(6); // 60% occupied, 4 seats left (40%)
            Passenger p = new Passenger("Riya", 27);
            VandeBharatTicket vbMid = new VandeBharatTicket("PNR-VB1", p, train, 2, TicketClass.CHAIR_CAR);
            boolean midSurge = Math.abs(vbMid.getOccupancySurgeMultiplier() - 1.15) < 0.001
                    && Math.abs(vbMid.getTotalCateringCharges() - 370.0) < 0.01;

            train.reserveSeats(2); // 80% occupied, 2 seats left (20% -> LIMITED)
            boolean lowAvail = train.isLowAvailability()
                    && "LIMITED".equals(train.getAvailabilityStatusLabel())
                    && Math.abs(vbMid.getOccupancySurgeMultiplier() - 1.25) < 0.001;

            train.reserveSeats(2); // 100% occupied -> FULL
            boolean fullState = "FULL".equals(train.getAvailabilityStatusLabel()) && train.isFull();

            check("Train capacity & VandeBharat surge", initial && midSurge && lowAvail && fullState,
                    "Verified endpoint match, LIMITED/FULL labels, surge tiers (1.15/1.25), and catering");
        } catch (Exception e) {
            check("Train capacity & VandeBharat surge", false, "Exception: " + e.getMessage());
        }
    }

    private static void testBookingStatusAndTrainTypeHelpers() {
        Train train = new Train("22691", "Rajdhani Express", "Bengaluru", "New Delhi", "20:00", "05:30", 50, 1500.0);
        Passenger p = new Passenger("Vikram", 34);
        Ticket t = new SleeperTicket("PNR-B01", p, train, 2);
        Booking b = new Booking("PNR-B01", p, train, 2, TicketClass.SLEEPER, t, 900.0,
                LocalDateTime.now(), BookingStatus.WAITING_LIST, 4, "TATKAL");

        boolean beforeCancel = b.isActive()
                && !b.hasRefundRecorded()
                && "TQWL-4".equals(b.getWaitingListRankLabel())
                && b.matchesSearchQuery("vikram")
                && b.matchesSearchQuery("22691")
                && !b.matchesSearchQuery("Kolkata")
                && BookingStatus.CONFIRMED.isActiveState()
                && !BookingStatus.CONFIRMED.isTerminal()
                && BookingStatus.CANCELLED.isTerminal()
                && TrainType.VANDE_BHARAT.isPremiumService()
                && !TrainType.MAIL_EXPRESS.isPremiumService()
                && TrainType.VANDE_BHARAT.estimateDurationMinutes(360) > 0
                && TrainType.MAIL_EXPRESS.estimateDurationMinutes(360) > TrainType.VANDE_BHARAT.estimateDurationMinutes(360);

        b.setRefund(450.0, 450.0);
        boolean afterRefund = b.hasRefundRecorded()
                && Math.abs(b.getNetRetainedAmount() - 450.0) < 0.01;

        check("Booking, BookingStatus & TrainType", beforeCancel && afterRefund,
                "Verified search filter, WL rank label, net retained amount, status state, and duration estimate");
    }

    private static void testJsonUtilExtensions() {
        StationStop s1 = new StationStop(1, "SBC", "Bengaluru", "--", "06:00", 0, 0, 1);
        StationStop s2 = new StationStop(2, "MAS", "Chennai", "11:00", "--", 0, 360, 1);
        TrainSchedule schedule = new TrainSchedule("DEMO101", "Campus Express");
        schedule.addStop(s1);
        schedule.addStop(s2);

        String stopsJson = JsonUtil.toStationStopsJson(Arrays.asList(s1, null, s2));
        String emptyStops = JsonUtil.toStationStopsJson(Collections.emptyList());
        String stringsJson = JsonUtil.stringsToJson(Arrays.asList("GN", null, "TQ\"1"));
        String liveJson = JsonUtil.toLiveStatusJson(schedule, 0);
        long extractedId = JsonUtil.extractJsonLong("{\"timestamp\":1765580000123,\"ok\":true}", "timestamp", -1L);
        long fallbackId = JsonUtil.extractJsonLong("{\"ok\":true}", "timestamp", 42L);

        boolean ok = stopsJson.startsWith("[{")
                && stopsJson.contains("\"SBC\"")
                && stopsJson.contains("\"MAS\"")
                && "[]".equals(emptyStops)
                && "[\"GN\",\"TQ\\\"1\"]".equals(stringsJson)
                && liveJson.contains("\"currentStop\":{")
                && liveJson.contains("\"nextStop\":{")
                && extractedId == 1765580000123L
                && fallbackId == 42L;

        check("JsonUtil stops, strings & long parse", ok,
                "Verified null-safe stop/string JSON arrays, live status nextStop, and extractJsonLong");
    }

    private static void testRepositoryQueriesAndGuards() {
        String csvPath = "data/test_edge_repo.csv";
        String dbPath = "data/test_edge_jdbc.db";
        new File(csvPath).delete();
        new File(dbPath).delete();

        try {
            TrainService ts = new TrainService();
            Train demo101 = ts.getTrainByNumber("DEMO101");
            Train demo202 = ts.getTrainByNumber("DEMO202");
            Passenger p = new Passenger("Ananya", 25);

            Booking b1 = new Booking("PNR-E1", p, demo101, 1, TicketClass.GENERAL,
                    new GeneralTicket("PNR-E1", p, demo101, 1), 250.0, LocalDateTime.now(), BookingStatus.CONFIRMED);
            Booking b2 = new Booking("PNR-E2", p, demo202, 1, TicketClass.SLEEPER,
                    new SleeperTicket("PNR-E2", p, demo202, 1), 400.0, LocalDateTime.now(), BookingStatus.CANCELLED);

            FileBookingRepository fileRepo = new FileBookingRepository(csvPath, ts);
            fileRepo.save(null);
            fileRepo.update(null);
            fileRepo.save(b1);
            fileRepo.save(b2);

            boolean fileOk = csvPath.equals(fileRepo.getFilePath())
                    && fileRepo.getRecordCount() == 2
                    && fileRepo.countByStatus(null) == 2
                    && fileRepo.countByStatus(BookingStatus.CONFIRMED) == 1
                    && fileRepo.countByStatus(BookingStatus.CANCELLED) == 1
                    && fileRepo.findByTrainNumber("demo101").size() == 1
                    && fileRepo.findByTrainNumber(" ").isEmpty();

            JdbcBookingRepository jdbcRepo = new JdbcBookingRepository("jdbc:sqlite:" + dbPath, ts);
            jdbcRepo.save(null);
            jdbcRepo.update(null);
            jdbcRepo.save(b1);
            jdbcRepo.save(b2);

            boolean jdbcOk = ("jdbc:sqlite:" + dbPath).equals(jdbcRepo.getDbUrl())
                    && jdbcRepo.countByStatus(null) == 2
                    && jdbcRepo.countByStatus(BookingStatus.CONFIRMED) == 1
                    && jdbcRepo.countByStatus(BookingStatus.CANCELLED) == 1
                    && jdbcRepo.findByTrainNumber("DEMO202").size() == 1
                    && jdbcRepo.findByTrainNumber(null).isEmpty();

            check("File & JDBC Repository query helpers", fileOk && jdbcOk,
                    "Verified countByStatus, findByTrainNumber, and null-safe save/update guards");
        } finally {
            new File(csvPath).delete();
            new File(dbPath).delete();
        }
    }

    private static void testAiSwarmAndEventHelpers() {
        String csvPath = "data/test_edge_ai.csv";
        new File(csvPath).delete();
        TrainService ts = new TrainService();
        FileBookingRepository repo = new FileBookingRepository(csvPath, ts);
        BookingService bs = new BookingService(ts, new DemoPaymentService(), repo);
        AiSwarmManager swarm = new AiSwarmManager(ts, bs);

        try {
            AiPassengerBot clampedBot = new AiPassengerBot("  ", 200, null, 0, "tatkal");
            AiEvent confirmedEv = new AiEvent(1L, "BOOKING_CONFIRMED", "Test", 30, "DEMO101", "Express", "AC", "TATKAL", 1, "PNR-1", "OK");
            AiEvent wlEv = new AiEvent(2L, "WAITING_LIST", "Test", 30, "DEMO101", "Express", "AC", "GENERAL", 1, "PNR-2", "WL");

            swarm.startContinuousSwarm(null);
            boolean nullSwarmSafe = !swarm.isSwarmActive() && "OFF".equals(swarm.getSwarmSpeedMode());
            int initialEvents = swarm.getTotalEventCount();
            int infoCount = swarm.getEventCountByType("SYSTEM_INFO");
            swarm.clearHistory();

            boolean ok = "AI Traveler".equals(clampedBot.getName())
                    && clampedBot.getAge() == 120
                    && clampedBot.getPreferredClass() == TicketClass.SLEEPER
                    && clampedBot.getSeatsToBook() == 1
                    && "TQ".equals(clampedBot.getQuotaCode())
                    && confirmedEv.isBookingConfirmed()
                    && !confirmedEv.isWaitingListEvent()
                    && wlEv.isWaitingListEvent()
                    && nullSwarmSafe
                    && initialEvents >= 1
                    && infoCount >= 1
                    && swarm.getTotalEventCount() == 0;

            check("AiSwarmManager, AiEvent & Bot guards", ok,
                    "Verified bot validation, event predicates, null swarm guard, and telemetry counters");
        } finally {
            swarm.shutdown();
            new File(csvPath).delete();
        }
    }

    private static void testPaymentServiceAndApiResponse() {
        DemoPaymentService pay = new DemoPaymentService();
        boolean r1 = pay.pay(450.50);
        boolean r2 = pay.pay(-10.0);
        boolean r3 = pay.pay(Double.NaN);
        pay.setSimulateFailure(true);
        boolean r4 = pay.pay(100.0);

        boolean payOk = r1 && !r2 && !r3 && !r4
                && pay.isSimulateFailure()
                && pay.getSuccessfulTransactionCount() == 1
                && pay.getFailedTransactionCount() == 3
                && Math.abs(pay.getTotalProcessedAmount() - 450.50) < 0.01;

        pay.resetMetrics();
        boolean resetOk = pay.getSuccessfulTransactionCount() == 0
                && pay.getFailedTransactionCount() == 0
                && Math.abs(pay.getTotalProcessedAmount()) < 0.001;

        ApiResponse<String> okResp = ApiResponse.ok("payload");
        ApiResponse<String> errResp = ApiResponse.error("failed");
        boolean apiOk = okResp.isSuccess()
                && okResp.hasData()
                && "OK".equals(okResp.getMessage())
                && !errResp.isSuccess()
                && !errResp.hasData();

        check("DemoPaymentService & ApiResponse", payOk && resetOk && apiOk,
                "Verified payment counters, NaN/negative guards, resetMetrics, and ApiResponse.ok/hasData");
    }

    private static void testNetworkCatalogTrainServiceAndBookingRequest() {
        TrainService ts = new TrainService();
        NetworkCatalogService catalog = new NetworkCatalogService("jdbc:sqlite:data/railway.db", ts);

        boolean catalogOk = catalog.getStationByCode("sbc") != null
                && catalog.getStationByCode("  ") == null
                && catalog.hasCatalogTrain("12658")
                && !catalog.hasCatalogTrain(null);

        BookingRequest req = new BookingRequest();
        req.setTrainNumber(" vb20607 ");
        req.setPassengerName("  Vikram ");
        req.setQuota(null);
        req.setDisabilityCard(" udid-99 ");
        req.normalize();

        boolean reqOk = "VB20607".equals(req.getTrainNumber())
                && "Vikram".equals(req.getPassengerName())
                && "GENERAL".equals(req.getEffectiveQuota())
                && req.hasDisabilityCard()
                && !req.hasPreferredSeats()
                && ts.getNetworkOccupancyPercent() == 0;

        check("NetworkCatalog & BookingRequest helpers", catalogOk && reqOk,
                "Verified catalog station/train lookups, BookingRequest.normalize, and TrainService occupancy");
    }
}
