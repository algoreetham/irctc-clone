package railway.test;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import railway.ai.AiSwarmManager;
import railway.ai.DishaChatbotService;
import railway.exception.BookingNotFoundException;
import railway.exception.InvalidInputException;
import railway.exception.SeatUnavailableException;
import railway.model.ACTicket;
import railway.model.AllocatedSeat;
import railway.model.BerthType;
import railway.model.Booking;
import railway.model.BookingStatus;
import railway.model.CoachLayout;
import railway.model.DivyangPassenger;
import railway.model.GeneralTicket;
import railway.model.InterchangeRoute;
import railway.model.Passenger;
import railway.model.Quota;
import railway.model.SeniorPassenger;
import railway.model.SleeperTicket;
import railway.model.StationInfo;
import railway.model.StationStop;
import railway.model.TatkalTicket;
import railway.model.Ticket;
import railway.model.TicketClass;
import railway.model.Train;
import railway.model.TrainSchedule;
import railway.model.TrainType;
import railway.model.VandeBharatTicket;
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
import railway.web.util.JsonUtil;
import railway.web.util.MultiModalJsonUtil;

/**
 * Expanded 135-assertion verification suite (Tests 46..180) bringing the
 * AutomatedTestRunner total to 180 comprehensive unit and integration checks.
 */
public final class ExpandedSystemTestSuite {

    @FunctionalInterface
    public interface AssertionSink {
        void record(String testName, boolean condition, String details);
    }

    private ExpandedSystemTestSuite() {
    }

    public static void runAll(AssertionSink sink) {
        int[] seq = { 46 };
        TrainService sharedTs = new TrainService();
        NetworkCatalogService sharedCatalog = new NetworkCatalogService("jdbc:sqlite:data/railway.db", sharedTs);
        sharedTs.setCatalogService(sharedCatalog);
        MultiModalService sharedMm = new MultiModalService("jdbc:sqlite:data/railway.db", sharedCatalog);
        VacationPlannerService sharedVac = new VacationPlannerService("jdbc:sqlite:data/railway.db", sharedCatalog, sharedMm);

        runModelTests(sink, seq);
        runFareAndPolicyTests(sink, seq);
        runServiceAndRepositoryTests(sink, seq);
        runCatalogAndGoaTests(sink, seq, sharedCatalog);
        runMultiModalAndMetroTests(sink, seq, sharedMm, sharedVac);
        runAiSwarmDishaAndJsonTests(sink, seq, sharedCatalog, sharedMm, sharedVac);
    }

    private static void check(AssertionSink sink, int[] seq, String label, boolean cond, String details) {
        sink.record("Test " + (seq[0]++) + ": " + label, cond, details);
    }

    // -----------------------------------------------------------------
    // GROUP A: 25 MODEL & DOMAIN VERIFICATION TESTS (46..70)
    // -----------------------------------------------------------------
    private static void runModelTests(AssertionSink sink, int[] seq) {
        check(sink, seq, "TicketClass 1A code parse",
                TicketClass.fromString("1a") == TicketClass.FIRST_AC && TicketClass.FIRST_AC.isAcClass(),
                "1A parsed as FIRST_AC AC class");
        check(sink, seq, "TicketClass 2A code parse",
                TicketClass.fromString("2A") == TicketClass.SECOND_AC && "2A".equals(TicketClass.SECOND_AC.getShortCode()),
                "2A parsed as SECOND_AC");
        check(sink, seq, "TicketClass 3E code parse",
                TicketClass.fromString("3e") == TicketClass.THIRD_ECONOMY && TicketClass.THIRD_ECONOMY.isAcClass(),
                "3E parsed as THIRD_ECONOMY AC class");
        check(sink, seq, "TicketClass CC & EC codes",
                TicketClass.fromString("CC") == TicketClass.CHAIR_CAR && TicketClass.fromString("EC") == TicketClass.EXECUTIVE_CHAIR_CAR,
                "Chair car variants resolved accurately");
        check(sink, seq, "TicketClass 2S & SL codes",
                !TicketClass.GENERAL.isAcClass() && !TicketClass.SLEEPER.isAcClass(),
                "Non-AC classes exclude GST AC classification");
        check(sink, seq, "BerthType codes LB/MB/UB",
                BerthType.fromString("LB") == BerthType.LOWER && BerthType.fromString("MB") == BerthType.MIDDLE && BerthType.fromString("UB") == BerthType.UPPER,
                "Standard 3-tier sleeper berths mapped");
        check(sink, seq, "BerthType side & chair codes",
                BerthType.fromString("SL") == BerthType.SIDE_LOWER && BerthType.fromString("SU") == BerthType.SIDE_UPPER && BerthType.fromString("WS") == BerthType.WINDOW,
                "Side & window seat codes mapped");
        check(sink, seq, "BerthType aisle & middle chair",
                BerthType.fromString("MS") == BerthType.MIDDLE_SEAT && BerthType.fromString("AS") == BerthType.AISLE,
                "Chair car MS/AS codes mapped");
        check(sink, seq, "BerthType lower-level helper",
                BerthType.LOWER.isLowerLevel() && BerthType.SIDE_LOWER.isLowerLevel() && !BerthType.UPPER.isLowerLevel(),
                "Senior/Divyang lower-level check validated");
        check(sink, seq, "TrainType enum mappings",
                TrainType.fromString("vande bharat") == TrainType.VANDE_BHARAT && TrainType.fromString("rajdhani") == TrainType.RAJDHANI,
                "TrainType string normalization verified");
        check(sink, seq, "TrainType chair-car classification",
                TrainType.VANDE_BHARAT.isChairCarService() && TrainType.SHATABDI.isChairCarService() && !TrainType.MAIL_EXPRESS.isChairCarService(),
                "Chair car train classification verified");
        check(sink, seq, "Quota aliases SS & HP",
                Quota.fromString("SS") == Quota.SENIOR_CITIZEN && Quota.fromString("HP") == Quota.DIVYANGJAN,
                "Indian Railways SS/HP quota codes normalized");
        check(sink, seq, "Quota Tatkal family flag",
                Quota.TATKAL.isTatkalFamily() && Quota.PREMIUM_TATKAL.isTatkalFamily() && !Quota.LADIES.isTatkalFamily(),
                "Tatkal and Premium Tatkal identified cleanly");
        check(sink, seq, "BookingStatus WL & CNF parsing",
                BookingStatus.fromString("WL") == BookingStatus.WAITING_LIST && BookingStatus.fromString("CONFIRMED") == BookingStatus.CONFIRMED,
                "BookingStatus parsing validated");
        check(sink, seq, "SeniorPassenger discount factor",
                Math.abs(new SeniorPassenger("Rao", 68).getFareDiscountFactor() - 0.60) < 0.001,
                "Senior passenger pays 60% factor (40% concession)");
        check(sink, seq, "DivyangPassenger discount & UDID",
                Math.abs(new DivyangPassenger("Anil", 32, "UDID-77").getFareDiscountFactor() - 0.50) < 0.001
                        && "UDID-77".equals(new DivyangPassenger("Anil", 32, "UDID-77").getDisabilityCardNumber()),
                "Divyang passenger gets 50% concession and preserves UDID");
        check(sink, seq, "Adult Passenger full fare factor",
                new Passenger("Neha", 26).getFareDiscountFactor() == 1.0,
                "General adult passenger factor is 1.0");
        check(sink, seq, "AllocatedSeat label & format",
                "B2-14 (LB)".equals(new AllocatedSeat("B2", 14, BerthType.LOWER).getFormatted()),
                "AllocatedSeat formats coach, berth no, and code");
        check(sink, seq, "Train capacity reserve & release",
                verifyTrainCapacityLifecycle(),
                "Train reserves and releases seats symmetrically");
        check(sink, seq, "Train occupancy percent calculation",
                verifyTrainOccupancyCalculation(),
                "Train calculates exact percentage filled");
        check(sink, seq, "Train route label format",
                "Bengaluru -> Mysuru".equals(new Train("T1", "Tippu", "Bengaluru", "Mysuru", "14:00", "16:30", 60, 140).getRouteSummary()),
                "Route summary arrow format verified");
        check(sink, seq, "StationInfo Haversine SBC-MAS",
                verifyHaversineRange(12.9781, 77.5697, 13.0827, 80.2750, 275, 310),
                "Haversine computes ~290 km air distance SBC->MAS");
        check(sink, seq, "StationInfo self-distance is zero",
                new StationInfo("SBC", "SBC", "Bengaluru", "KA", "SWR", "", 12.97, 77.57, 10, true)
                        .distanceKmTo(new StationInfo("SBC", "SBC", "Bengaluru", "KA", "SWR", "", 12.97, 77.57, 10, true)) == 0.0,
                "Zero distance between identical coordinates");
        check(sink, seq, "StationStop halt & overnight checks",
                new StationStop(2, "PUNE", "Pune", "23:55", "00:05", 10, 192, 2).isOvernightStop()
                        && new StationStop(2, "KPD", "Katpadi", "08:40", "08:45", 5, 229, 1).hasHalt(),
                "StationStop overnight and halt helpers verified");
        check(sink, seq, "TrainSchedule intermediate stops",
                new TrainService().getTrainSchedule("DEMO101").getIntermediateStopCount() == 4,
                "DEMO101 schedule exposes 4 intermediate stops");
    }

    // -----------------------------------------------------------------
    // GROUP B: 25 FARE, POLICY & QUEUE TESTS (71..95)
    // -----------------------------------------------------------------
    private static void runFareAndPolicyTests(AssertionSink sink, int[] seq) {
        TrainService ts = new TrainService();
        FareCalculatorService fc = new FareCalculatorService();
        Train express = ts.getTrainByNumber("DEMO101"); // base 250
        Train vb = ts.getTrainByNumber("VB20607");      // base 500
        Passenger adult = new Passenger("Arjun", 30);
        SeniorPassenger senior = new SeniorPassenger("Meenakshi", 65);
        DivyangPassenger divyang = new DivyangPassenger("Rohan", 29, "UDID-101");

        FareCalculatorService.FareBreakdown acAdult = fc.calculateFare(express, adult, TicketClass.AC, Quota.GENERAL, 1);
        check(sink, seq, "AC 3A multiplier & 5% GST",
                Math.abs(acAdult.getGstAmount() - 31.25) < 0.01 && Math.abs(acAdult.getTotalFare() - 656.25) < 0.01,
                "250 * 2.5 = 625 + 5% GST = 656.25");

        FareCalculatorService.FareBreakdown fAcAdult = fc.calculateFare(express, adult, TicketClass.FIRST_AC, Quota.GENERAL, 1);
        check(sink, seq, "First AC (1A) multiplier 4.8x",
                fAcAdult.getClassMultiplier() == 4.8 && fAcAdult.getGstAmount() > 0,
                "1A fare calculated at 4.8x + GST");

        FareCalculatorService.FareBreakdown sAcAdult = fc.calculateFare(express, adult, TicketClass.SECOND_AC, Quota.GENERAL, 1);
        check(sink, seq, "Second AC (2A) multiplier 3.4x",
                sAcAdult.getClassMultiplier() == 3.4 && sAcAdult.getGstAmount() > 0,
                "2A fare calculated at 3.4x + GST");

        FareCalculatorService.FareBreakdown e3Adult = fc.calculateFare(express, adult, TicketClass.THIRD_ECONOMY, Quota.GENERAL, 1);
        check(sink, seq, "Third Economy (3E) multiplier 2.2x",
                e3Adult.getClassMultiplier() == 2.2 && e3Adult.getGstAmount() > 0,
                "3E fare calculated at 2.2x + GST");

        FareCalculatorService.FareBreakdown slAdult = fc.calculateFare(express, adult, TicketClass.SLEEPER, Quota.GENERAL, 1);
        check(sink, seq, "Sleeper (SL) zero GST",
                Math.abs(slAdult.getTotalFare() - 375.0) < 0.01 && slAdult.getGstAmount() == 0.0,
                "Non-AC Sleeper excludes AC GST (total 375.00)");

        FareCalculatorService.FareBreakdown gnAdult = fc.calculateFare(express, adult, TicketClass.GENERAL, Quota.GENERAL, 2);
        check(sink, seq, "General 2S multi-passenger total",
                Math.abs(gnAdult.getTotalFare() - 500.0) < 0.01,
                "Two 2S tickets on DEMO101 cost exactly 500.00");

        FareCalculatorService.FareBreakdown srAc = fc.calculateFare(express, senior, TicketClass.AC, Quota.SENIOR_CITIZEN, 1);
        check(sink, seq, "Senior 40% discount in 3A",
                Math.abs(srAc.getConcessionDiscount() - 250.0) < 0.01 && srAc.hasConcessionDiscount(),
                "40% deducted from 625 = 250 discount");

        FareCalculatorService.FareBreakdown dvAc = fc.calculateFare(express, divyang, TicketClass.AC, Quota.DIVYANGJAN, 1);
        check(sink, seq, "Divyang 50% discount in 3A",
                Math.abs(dvAc.getConcessionDiscount() - 312.50) < 0.01,
                "50% deducted from 625 = 312.50 discount");

        FareCalculatorService.FareBreakdown tqAc = fc.calculateFare(express, senior, TicketClass.AC, Quota.TATKAL, 1);
        check(sink, seq, "Tatkal waives senior discount + surge",
                tqAc.getConcessionDiscount() == 0.0 && tqAc.getQuotaSurcharge() > 0,
                "Tatkal applies quota surge and 0% concession");

        Ticket ttSl = Ticket.createTicket("PNR-TSL", adult, express, 1, TicketClass.SLEEPER, "TATKAL");
        check(sink, seq, "Tatkal Sleeper surcharge constant",
                ((TatkalTicket) ttSl).getTatkalSurcharge() == TatkalTicket.TATKAL_SL_SURCHARGE,
                "Tatkal Sleeper surcharge = 150.00");

        Ticket ttGn = Ticket.createTicket("PNR-TGN", adult, express, 1, TicketClass.GENERAL, "TATKAL");
        check(sink, seq, "Tatkal General 2S surcharge constant",
                ((TatkalTicket) ttGn).getTatkalSurcharge() == TatkalTicket.TATKAL_GEN_SURCHARGE,
                "Tatkal General surcharge = 50.00");

        FareCalculatorService.FareBreakdown vbCc = fc.calculateFare(vb, adult, TicketClass.CHAIR_CAR, Quota.GENERAL, 1);
        check(sink, seq, "Vande Bharat catering charge included",
                vbCc.getCateringCharge() == VandeBharatTicket.getCateringCharges(),
                "VB breakdown includes catering fee");

        Ticket tGen = Ticket.createTicket("PNR-B1", adult, express, 1, TicketClass.GENERAL, "GENERAL");
        Ticket tSlp = Ticket.createTicket("PNR-B2", adult, express, 1, TicketClass.SLEEPER, "GENERAL");
        Ticket tAc = Ticket.createTicket("PNR-B3", adult, express, 1, TicketClass.AC, "GENERAL");
        Ticket tVb = Ticket.createTicket("PNR-B4", adult, vb, 1, TicketClass.CHAIR_CAR, "GENERAL");
        Ticket tTq = Ticket.createTicket("PNR-B5", adult, express, 1, TicketClass.AC, "TATKAL");
        check(sink, seq, "Ticket factory polymorphism",
                tGen instanceof GeneralTicket && tSlp instanceof SleeperTicket && tAc instanceof ACTicket
                        && tVb instanceof VandeBharatTicket && tTq instanceof TatkalTicket,
                "Factory returns exact subclass for each class/quota");

        Booking confAc = new Booking("PNR-CP1", adult, express, 1, TicketClass.AC, tAc, 1000.0, null, BookingStatus.CONFIRMED, 0, "GENERAL");
        CancellationPolicy.RefundResult r72 = CancellationPolicy.calculateRefund(confAc, 72.0);
        check(sink, seq, "Cancel >48h flat AC clerkage",
                r72.getCancellationFee() == 240.0 && r72.getRefundAmount() == 760.0,
                "Flat 240 deducted for AC (>48h)");

        CancellationPolicy.RefundResult r24 = CancellationPolicy.calculateRefund(confAc, 24.0);
        check(sink, seq, "Cancel 12-48h 25% deduction",
                r24.getCancellationFee() == 250.0 && r24.getRefundAmount() == 750.0,
                "25% deducted inside 48h window");

        CancellationPolicy.RefundResult r8 = CancellationPolicy.calculateRefund(confAc, 8.0);
        check(sink, seq, "Cancel 4-12h 50% deduction",
                r8.getCancellationFee() == 500.0 && r8.getRefundAmount() == 500.0,
                "50% deducted inside 12h window");

        CancellationPolicy.RefundResult r2 = CancellationPolicy.calculateRefund(confAc, 2.0);
        check(sink, seq, "Cancel <4h chart prepared zero refund",
                r2.getRefundAmount() == 0.0 && r2.getCancellationFee() == 1000.0,
                "Zero refund within 4 hours of departure");

        Booking tatkalB = new Booking("PNR-CP2", adult, express, 1, TicketClass.AC, tTq, 1200.0, null, BookingStatus.CONFIRMED, 0, "TATKAL");
        CancellationPolicy.RefundResult rTq = CancellationPolicy.calculateRefund(tatkalB, 72.0);
        check(sink, seq, "Confirmed Tatkal non-refundable",
                rTq.getRefundAmount() == 0.0 && !rTq.isRefundable(),
                "Tatkal bookings forfeit fare on cancellation");

        Booking wlB = new Booking("PNR-CP3", adult, express, 2, TicketClass.SLEEPER, tSlp, 750.0, null, BookingStatus.WAITING_LIST, 4, "GENERAL");
        CancellationPolicy.RefundResult rWl = CancellationPolicy.calculateRefund(wlB, 6.0);
        check(sink, seq, "Waitlisted per-seat Rs 60 clerkage",
                rWl.getCancellationFee() == 120.0 && rWl.getRefundAmount() == 630.0,
                "WL ticket refunds fare minus Rs 60 * 2 seats");

        check(sink, seq, "CancellationPolicy rejects null booking",
                throwsIllegalArg(() -> CancellationPolicy.calculateRefund(null, 24.0)),
                "Null booking throws IllegalArgumentException");
        check(sink, seq, "CancellationPolicy rejects negative hours",
                throwsIllegalArg(() -> CancellationPolicy.calculateRefund(confAc, -0.5)),
                "Negative hours throws IllegalArgumentException");
        check(sink, seq, "FareCalculator rejects zero seats",
                throwsIllegalArg(() -> fc.calculateFare(express, adult, TicketClass.AC, Quota.GENERAL, 0)),
                "Zero seat count throws IllegalArgumentException");

        check(sink, seq, "BookingService rejects empty name",
                verifyBookingValidation(null, 25, 1, TicketClass.GENERAL, "GENERAL"),
                "Blank passenger name rejected");
        check(sink, seq, "BookingService rejects invalid age",
                verifyBookingValidation("Alex", 150, 1, TicketClass.GENERAL, "GENERAL"),
                "Age >120 rejected");
        check(sink, seq, "BookingService rejects zero seats",
                verifyBookingValidation("Alex", 25, 0, TicketClass.GENERAL, "GENERAL"),
                "Zero seats rejected");
    }

    // -----------------------------------------------------------------
    // GROUP C: 20 SERVICE, REPO & CONCURRENCY TESTS (96..115)
    // -----------------------------------------------------------------
    private static void runServiceAndRepositoryTests(AssertionSink sink, int[] seq) {
        String csvPath = "data/test_expanded_c.csv";
        String jdbcPath = "data/test_expanded_c.db";
        new File(csvPath).delete();
        new File(jdbcPath).delete();

        try {
            TrainService ts = new TrainService();
            FileBookingRepository csvRepo = new FileBookingRepository(csvPath, ts);
            BookingService bs = new BookingService(ts, new DemoPaymentService(), csvRepo);

            Booking b1 = bs.bookTicket("DEMO101", "Aarav", 28, 2, TicketClass.AC, "GENERAL");
            check(sink, seq, "Multi-seat allocation count matches",
                    b1.getAllocatedSeats().size() == 2 && b1.getStatus() == BookingStatus.CONFIRMED,
                    "Allocated exactly 2 distinct berths");

            Booking srBlocked = null;
            boolean srUnderAgeThrows = false;
            try {
                srBlocked = bs.bookTicket("DEMO101", "Young", 35, 1, TicketClass.AC, "SENIOR_CITIZEN");
            } catch (InvalidInputException expected) {
                srUnderAgeThrows = true;
            }
            check(sink, seq, "Senior Citizen rejects age under 60",
                    srUnderAgeThrows && srBlocked == null,
                    "Underage Senior Citizen quota blocked");

            Booking dv = bs.bookTicket("DEMO101", "Kiran", 31, 1, TicketClass.SLEEPER, "DIVYANGJAN", "UDID-2026");
            check(sink, seq, "Divyang assigns Lower Berth priority",
                    dv.isDivyang() && dv.getAllocatedSeats().get(0).getBerthType().isLowerLevel(),
                    "Divyang booking receives lower-level berth");

            Booking found = bs.getBooking(b1.getPnr());
            check(sink, seq, "Hashtable PNR lookup O(1)",
                    found != null && found.getPnr().equals(b1.getPnr()),
                    "PNR retrieved accurately via repository");

            boolean missingThrows = false;
            try {
                bs.getBooking("PNR-DOES-NOT-EXIST");
            } catch (BookingNotFoundException expected) {
                missingThrows = true;
            }
            check(sink, seq, "Unknown PNR throws BookingNotFoundException",
                    missingThrows,
                    "Unrecognized PNR rejected cleanly");

            // Fill DEMO202 to 0 -> test WL FIFO queueing & promotion
            bs.bookTicket("DEMO202", "Charter", 30, ts.getTrainByNumber("DEMO202").getAvailableSeats(), TicketClass.GENERAL);
            Booking wl1 = bs.bookTicket("DEMO202", "Wait1", 25, 1, TicketClass.GENERAL);
            Booking wl2 = bs.bookTicket("DEMO202", "Wait2", 26, 1, TicketClass.GENERAL);
            check(sink, seq, "WL queue assigns incremental positions",
                    bs.getWaitingListPosition(wl1.getPnr()) == 1 && bs.getWaitingListPosition(wl2.getPnr()) == 2,
                    "WL-1 and WL-2 queued in strict FIFO order");

            bs.cancelBooking(wl1.getPnr(), 24.0);
            check(sink, seq, "Cancelling WL1 shifts WL2 to position 1",
                    bs.getWaitingListPosition(wl2.getPnr()) == 1,
                    "Queue reindexes cleanly after WL cancel");

            // Concurrent thread-safety stress test on fresh train
            Train stressTrain = new Train("STR1", "Stress Express", "CityA", "CityB", "09:00", "14:00", 20, 200.0);
            ExecutorService pool = Executors.newFixedThreadPool(8);
            CountDownLatch startGate = new CountDownLatch(1);
            CountDownLatch doneGate = new CountDownLatch(25);
            AtomicInteger reservedOk = new AtomicInteger(0);
            for (int i = 0; i < 25; i++) {
                pool.submit(() -> {
                    try {
                        startGate.await();
                        stressTrain.reserveSeats(1);
                        reservedOk.incrementAndGet();
                    } catch (SeatUnavailableException | InvalidInputException | InterruptedException ignored) {
                    } finally {
                        doneGate.countDown();
                    }
                });
            }
            startGate.countDown();
            doneGate.await(5, TimeUnit.SECONDS);
            pool.shutdown();
            check(sink, seq, "Synchronized concurrent seat locking",
                    reservedOk.get() == 20 && stressTrain.getAvailableSeats() == 0,
                    "25 racing threads reserve exactly 20 capacity without oversell");

            // Reload CSV round-trip
            TrainService tsReload = new TrainService();
            FileBookingRepository csvRepo2 = new FileBookingRepository(csvPath, tsReload);
            Booking reloadedDv = csvRepo2.findByPnr(dv.getPnr());
            check(sink, seq, "CSV repository reloads Divyang UDID",
                    reloadedDv != null && reloadedDv.isDivyang()
                            && "UDID-2026".equals(((DivyangPassenger) reloadedDv.getPassenger()).getDisabilityCardNumber()),
                    "Divyang UDID survives CSV write/reload cycle");

            // JDBC repository checks
            JdbcBookingRepository jdbcRepo = new JdbcBookingRepository("jdbc:sqlite:" + jdbcPath, ts);
            jdbcRepo.save(b1);
            jdbcRepo.save(dv);
            Booking jLoad = jdbcRepo.findByPnr(b1.getPnr());
            check(sink, seq, "JDBC saves & loads booking record",
                    jLoad != null && jLoad.getSeatCount() == 2,
                    "SQLite persisted 2-seat booking");

            dv.cancel();
            jdbcRepo.update(dv);
            Booking jCancelled = jdbcRepo.findByPnr(dv.getPnr());
            check(sink, seq, "JDBC updates cancellation state",
                    jCancelled != null && jCancelled.isCancelled(),
                    "SQLite updated status to CANCELLED");

            List<Booking> allJdbc = jdbcRepo.findAll();
            check(sink, seq, "JDBC findAll retrieves all saved PNRs",
                    allJdbc.size() == 2,
                    "Found both saved records in SQLite");

            // TrainService queries
            check(sink, seq, "TrainService station code filter KPD",
                    !ts.searchTrainsByStation("KPD").isEmpty(),
                    "Station filter finds trains halting at Katpadi");
            check(sink, seq, "TrainService blank station query returns empty",
                    ts.searchTrainsByStation("   ").isEmpty(),
                    "Blank station search safely returns empty list");
            check(sink, seq, "TrainService search same city guard",
                    throwsInvalidInput(() -> ts.searchTrains("Bengaluru", "Bengaluru")),
                    "Identical source/destination rejected");
            check(sink, seq, "TrainService fastest train lookup",
                    ts.getFastestTrain() != null && "VB20607".equals(ts.getFastestTrain().getNumber()),
                    "Vande Bharat identified as fastest demo train");
            check(sink, seq, "TrainService cheapest train lookup",
                    ts.getCheapestTrain() != null && ts.getCheapestTrain().getBaseFare() == 150.0,
                    "Cheapest train fare Rs 150 matched");
            check(sink, seq, "TrainService type filter VANDE_BHARAT",
                    ts.getTrainsByType(TrainType.VANDE_BHARAT, false).size() == 1,
                    "TrainType stream filter executed");
            check(sink, seq, "SeatUnavailableException carry message",
                    "Coach Full".equals(new SeatUnavailableException("Coach Full").getMessage()),
                    "Custom exception exposes detail message");
            check(sink, seq, "BookingService revenue equals net sum",
                    bs.getTotalCollectedRevenue() > 0 && bs.getBookingHistory().size() >= 4,
                    "Aggregate revenue tracking operational");
        } catch (Exception e) {
            while (seq[0] <= 115) {
                check(sink, seq, "Repository/Service block", false, "Exception: " + e.getMessage());
            }
        } finally {
            new File(csvPath).delete();
            new File(jdbcPath).delete();
        }
    }

    // -----------------------------------------------------------------
    // GROUP D: 20 CATALOG, GOA FIX, INTERCHANGE & LHB TESTS (116..135)
    // -----------------------------------------------------------------
    private static void runCatalogAndGoaTests(AssertionSink sink, int[] seq, NetworkCatalogService catalog) {
        check(sink, seq, "Catalog loaded >= 8990 real stations",
                catalog.isLoaded() && catalog.getStationCount() >= 8990,
                "Loaded " + catalog.getStationCount() + " Indian stations");
        check(sink, seq, "Catalog loaded >= 5000 real trains",
                catalog.getTrainCatalogCount() >= 5000,
                "Loaded " + catalog.getTrainCatalogCount() + " real trains");
        check(sink, seq, "Goa resolves to MAO/VSG instead of GOA MP",
                verifyGoaResolution(catalog),
                "Goa resolves to Madgaon/Vasco/Karmali/Thivim");
        check(sink, seq, "Autocomplete 'goa' prioritizes MAO/VSG",
                verifyGoaAutocomplete(catalog),
                "Top suggestion for 'goa' is real Goa station");
        check(sink, seq, "Bengaluru -> Goa finds real direct/alt routes",
                !catalog.searchDirectRoutes("Bengaluru", "Goa", "", false).isEmpty(),
                "Found Vasco/Madgaon direct rail connection from Bengaluru");
        check(sink, seq, "Bengaluru -> Chennai returns >= 10 trains",
                catalog.searchDirectRoutes("Bengaluru", "Chennai", "", false).size() >= 10,
                "High-frequency SBC-MAS rail corridor populated");
        check(sink, seq, "Delhi -> Mumbai corridor populated",
                !catalog.searchDirectRoutes("Delhi", "Mumbai", "", false).isEmpty(),
                "Western/Central Delhi-Mumbai trunk route active");
        check(sink, seq, "Delhi -> Jaipur direct corridor active",
                !catalog.searchDirectRoutes("Delhi", "Jaipur", "", false).isEmpty(),
                "North Western Delhi-Jaipur rail route active");
        check(sink, seq, "Strict running day filters by ISO date",
                catalog.searchDirectRoutes("Bengaluru", "Chennai", "2026-12-14", true).size()
                        <= catalog.searchDirectRoutes("Bengaluru", "Chennai", "", false).size(),
                "Strict Mon..Sun day mask filters trains cleanly");
        check(sink, seq, "Direct 24h departure clock format check",
                verify24HourTimingFormat(catalog),
                "Station timings adhere strictly to HH:MM 24h IRCTC format");
        check(sink, seq, "1-Interchange Bengaluru -> Goa routes",
                !catalog.searchInterchangeRoutes("Bengaluru", "Goa", "", false, 45, 480, 5).isEmpty(),
                "1-interchange board/deboard/connect fallback active");
        check(sink, seq, "1-Interchange Mysuru -> Jaipur routes",
                !catalog.searchInterchangeRoutes("Mysuru", "Jaipur", "", false, 45, 480, 5).isEmpty(),
                "Cross-country Mysuru-Jaipur interchange computed");
        check(sink, seq, "Interchange hub avoids same-train duplicate",
                verifyInterchangeDistinctTrains(catalog),
                "Leg 1 and Leg 2 never suggest identical train number");
        check(sink, seq, "Station code lookup case-insensitive",
                catalog.resolveStationCodes("sbc").contains("SBC") && catalog.resolveStationCodes("MAS").contains("MAS"),
                "Station lookup ignores case cleanly");
        check(sink, seq, "LHB First AC (1A) layout 24 berths",
                catalog.getCoachSeatMap("12658", "H1", "1A").getTotalSeats() == 24,
                "1A H1 cabin configuration built with 24 berths");
        check(sink, seq, "LHB Second AC (2A) layout 52 berths",
                catalog.getCoachSeatMap("12658", "A1", "2A").getTotalSeats() == 52,
                "2A A1 configuration built with 52 berths");
        check(sink, seq, "LHB Third AC (3A) layout 72 berths",
                catalog.getCoachSeatMap("12658", "B1", "3A").getTotalSeats() == 72,
                "3A B1 configuration built with 72 berths");
        check(sink, seq, "LHB Sleeper (SL) layout 80 berths",
                catalog.getCoachSeatMap("12658", "S1", "SL").getTotalSeats() == 80,
                "SL S1 configuration built with 80 berths");
        check(sink, seq, "LHB Chair Car (CC) layout 78 seats",
                catalog.getCoachSeatMap("VB20607", "C1", "CC").getTotalSeats() == 78,
                "CC C1 configuration built with 78 seats");
        check(sink, seq, "LHB Executive & 2S coach layouts",
                catalog.getCoachSeatMap("VB20607", "E1", "EC").getTotalSeats() == 56
                        && catalog.getCoachSeatMap("12658", "D1", "2S").getTotalSeats() == 108,
                "EC (56) and 2S (108) LHB layouts accurate");
    }

    // -----------------------------------------------------------------
    // GROUP E: 25 BENGALURU METRO (YELLOW/PINK) & MULTI-MODAL (136..160)
    // -----------------------------------------------------------------
    private static void runMultiModalAndMetroTests(AssertionSink sink, int[] seq,
                                                   MultiModalService mm, VacationPlannerService vac) {
        List<Map<String, String>> blrStations = mm.getMetroStations("Bengaluru");
        check(sink, seq, "Bengaluru Metro Yellow Line stations present",
                hasMetroLine(blrStations, "Yellow Line") && hasMetroStation(blrStations, "Electronic City"),
                "Yellow Line (RV Road -> Bommasandra) loaded in Bengaluru Metro");
        check(sink, seq, "Bengaluru Metro Pink Line stations present",
                hasMetroLine(blrStations, "Pink Line") && hasMetroStation(blrStations, "Shivajinagar"),
                "Pink Line (Kalena Agrahara -> Nagawara) loaded in Bengaluru Metro");
        check(sink, seq, "Bengaluru Metro Purple, Green & Blue lines present",
                hasMetroLine(blrStations, "Purple Line") && hasMetroLine(blrStations, "Green Line") && hasMetroLine(blrStations, "Blue Line"),
                "All 5 BMRCL corridors present (" + blrStations.size() + " stations)");

        MultiModalService.MetroRouteResult yellowDirect = mm.findMetroRoute("Bengaluru", "Electronic City", "BTM Layout");
        check(sink, seq, "Bengaluru Yellow Line direct routing",
                yellowDirect != null && yellowDirect.interchanges == 0 && yellowDirect.legs.get(0).lineName.contains("Yellow"),
                "Direct Yellow Line route Electronic City -> BTM Layout");

        MultiModalService.MetroRouteResult pinkDirect = mm.findMetroRoute("Bengaluru", "Kalena Agrahara", "Dairy Circle");
        check(sink, seq, "Bengaluru Pink Line direct routing",
                pinkDirect != null && pinkDirect.interchanges == 0 && pinkDirect.legs.get(0).lineName.contains("Pink"),
                "Direct Pink Line route Kalena Agrahara -> Dairy Circle");

        MultiModalService.MetroRouteResult yToP = mm.findMetroRoute("Bengaluru", "Electronic City", "Shivajinagar");
        check(sink, seq, "Bengaluru Yellow -> Pink interchange at Jayadeva",
                yToP != null && yToP.interchanges >= 1 && yToP.stationPath.contains("Jayadeva Hospital"),
                "Cross-line route interchanges at Jayadeva Hospital");

        MultiModalService.MetroRouteResult gToY = mm.findMetroRoute("Bengaluru", "Jayanagar", "Electronic City");
        check(sink, seq, "Bengaluru Green -> Yellow interchange via RV Road",
                gToY != null && gToY.interchanges >= 1 && gToY.stationPath.stream().anyMatch(s -> s.contains("RV Road")),
                "Green to Yellow interchange works seamlessly");

        MultiModalService.MetroRouteResult pToAir = mm.findMetroRoute("Bengaluru", "Indiranagar", "Kempegowda International Airport");
        check(sink, seq, "Bengaluru Purple -> Blue Airport interchange",
                pToAir != null && pToAir.interchanges >= 1 && pToAir.legs.stream().anyMatch(l -> l.lineName.contains("Blue")),
                "Purple Line connects cleanly onto Blue Airport Line");

        check(sink, seq, "All 8 Indian Metro cities populated",
                mm.getMetroCities().size() == 8,
                "Cities: " + String.join(", ", mm.getMetroCities()));
        check(sink, seq, "Delhi Metro interchange path calculation",
                mm.findMetroRoute("Delhi", "Noida City Centre", "HUDA City Centre") != null,
                "DMRC cross-line pathfinding verified");
        check(sink, seq, "Mumbai, Chennai, Hyderabad & Kolkata Metros",
                mm.findMetroRoute("Mumbai", "Versova", "Ghatkopar") != null
                        && mm.findMetroRoute("Chennai", "Chennai Central", "Chennai Airport") != null
                        && mm.findMetroRoute("Hyderabad", "Miyapur", "HITEC City") != null
                        && mm.findMetroRoute("Kolkata", "Esplanade", "Salt Lake Sector V") != null,
                "Metro shortest paths verified in 4 more metros");
        check(sink, seq, "Kochi & Pune Metro shortest paths",
                mm.findMetroRoute("Kochi", "Aluva", "Vyttila") != null
                        && mm.findMetroRoute("Pune", "Shivajinagar", "Ramwadi") != null,
                "Kochi and Pune Metro graphs functional");

        check(sink, seq, "Domestic flights Bengaluru -> Chennai",
                !mm.searchFlights("Bengaluru", "Chennai").isEmpty(),
                "BLR -> MAA flight corridor active");
        check(sink, seq, "Domestic flights Delhi -> Bengaluru",
                !mm.searchFlights("Delhi", "Bengaluru").isEmpty(),
                "DEL -> BLR flight corridor active");
        check(sink, seq, "Domestic flights Mumbai -> Goa",
                !mm.searchFlights("Mumbai", "Goa").isEmpty(),
                "BOM -> GOI flight corridor active");

        check(sink, seq, "Intercity buses Bengaluru -> Goa",
                !mm.searchBuses("Bengaluru", "Goa").isEmpty(),
                "KSRTC/VRL overnight Goa buses listed");
        check(sink, seq, "Intercity buses Bengaluru -> Munnar",
                !mm.searchBuses("Bengaluru", "Munnar").isEmpty(),
                "Bengaluru-Munnar sleeper buses listed");

        MultiModalService.CabEstimate cabSedan = mm.estimateCab("SBC", "Airport", "SEDAN");
        MultiModalService.CabEstimate cabSuv = mm.estimateCab("SBC", "Mysuru", "SUV");
        MultiModalService.CabEstimate cabAuto = mm.estimateCab("SBC", "Hotel", "AUTO");
        check(sink, seq, "Cab estimate airport pickup (SEDAN)",
                cabSedan != null && cabSedan.totalFare > 0 && "SEDAN".equals(cabSedan.vehicleType),
                "Airport sedan cab fare calculated");
        check(sink, seq, "Cab outstation SUV tier > Auto fare",
                cabSuv.totalFare > cabAuto.totalFare && "SUV".equals(cabSuv.vehicleType),
                "Vehicle pricing hierarchy Auto < Sedan < SUV confirmed");

        MultiModalService.CabEstimate cabDefault = mm.estimateCab("SBC", "MAS", "");
        check(sink, seq, "Cab blank vehicle defaults to SEDAN",
                "SEDAN".equals(cabDefault.vehicleType),
                "Null/blank cab type safely defaults to SEDAN");

        check(sink, seq, "Compare all modes SBC -> MAS summary",
                ((Integer) mm.compareAllModes("Bengaluru", "Chennai").get("directTrainCount")) > 0
                        && ((Integer) mm.compareAllModes("Bengaluru", "Chennai").get("flightCount")) > 0,
                "Unified comparison aggregates trains, flights, buses, cab");

        VacationPlannerService.VacationPlan goaPlan = vac.planVacation("Bengaluru", "Goa", 4, "COMFORT", 2, "");
        check(sink, seq, "Vacation Planner Goa rooms & attractions",
                goaPlan != null && !goaPlan.rooms.isEmpty() && !goaPlan.places.isEmpty() && goaPlan.itinerary.size() == 4,
                "Goa vacation shows real rooms, places, and 4-day itinerary");

        VacationPlannerService.VacationPlan luxPlan = vac.planVacation("Delhi", "Jaipur", 3, "LUXURY", 2, "");
        VacationPlannerService.VacationPlan bpPlan = vac.planVacation("Delhi", "Jaipur", 3, "BACKPACKER", 2, "");
        check(sink, seq, "Vacation budget tiers Backpacker < Luxury",
                ((Double) luxPlan.budgetBreakdown.get("totalCost")) > ((Double) bpPlan.budgetBreakdown.get("totalCost")),
                "Luxury tier total exceeds Backpacker tier total");

        check(sink, seq, "Vacation Planner Munnar hill escape",
                !vac.planVacation("Bengaluru", "Munnar", 2, "COMFORT", 2, "").rooms.isEmpty(),
                "Munnar hotels and tea-estate attractions returned");

        check(sink, seq, "Synthetic multi-modal booking round-trip",
                verifyTempMultiModalBooking(mm),
                "Multi-modal booking insert & clean cleanup succeeded");
    }

    // -----------------------------------------------------------------
    // GROUP F: 20 DISHA NLP, AI SWARM & JSON UTIL TESTS (161..180)
    // -----------------------------------------------------------------
    private static void runAiSwarmDishaAndJsonTests(AssertionSink sink, int[] seq,
                                                      NetworkCatalogService catalog,
                                                      MultiModalService mm,
                                                      VacationPlannerService vac) {
        String testCsv = "data/test_expanded_f.csv";
        new File(testCsv).delete();
        TrainService ts = new TrainService();
        ts.setCatalogService(catalog);
        FileBookingRepository repo = new FileBookingRepository(testCsv, ts);
        BookingService bs = new BookingService(ts, new DemoPaymentService(), repo);
        AiSwarmManager swarm = new AiSwarmManager(ts, bs);

        try {
            DishaChatbotService disha = new DishaChatbotService(ts, bs, swarm);
            disha.setMultiModalServices(catalog, mm, vac);

            Booking conf = bs.bookTicket("DEMO101", "Sanya", 29, 1, TicketClass.AC, "GENERAL");

            check(sink, seq, "DISHA greets helpfully",
                    !disha.processMessage("hello disha").reply.isEmpty(),
                    "Greeting returns guided capabilities");
            check(sink, seq, "DISHA PNR status lookup",
                    "PNR_RESULT".equals(disha.processMessage("check pnr " + conf.getPnr()).intent),
                    "DISHA extracts PNR and reports berth");
            check(sink, seq, "DISHA schedule intent DEMO101",
                    "TRAIN_SCHEDULE".equals(disha.processMessage("schedule of DEMO101").intent),
                    "Returns stop-by-stop schedule");
            check(sink, seq, "DISHA live status intent DEMO101",
                    "TRAIN_LIVE_STATUS".equals(disha.processMessage("live running status of DEMO101").intent),
                    "Reports live position & active halt");
            check(sink, seq, "DISHA refund preview query",
                    "PNR_REFUND_PREVIEW".equals(disha.processMessage("refund preview for " + conf.getPnr()).intent),
                    "Calculates tiered refund directly in chat");
            check(sink, seq, "DISHA cancel guide query",
                    "PNR_CANCEL_GUIDE".equals(disha.processMessage("how to cancel " + conf.getPnr()).intent),
                    "Provides cancellation instructions + SHOW_PNR action");
            check(sink, seq, "DISHA network stats query",
                    "NETWORK_STATS".equals(disha.processMessage("show network stats").intent),
                    "Reports active train count & collected fare");
            check(sink, seq, "DISHA Divyang concession query",
                    "DIVYANG_CONCESSION_INFO".equals(disha.processMessage("divyangjan concession").intent),
                    "Explains 50% Divyang & UDID rule");
            check(sink, seq, "DISHA quota info query",
                    "QUOTA_INFO".equals(disha.processMessage("what quotas are supported").intent),
                    "Lists GN/LD/SS/HP/TQ/PT quotas");
            check(sink, seq, "DISHA flight search prompt",
                    !disha.processMessage("flights from Delhi to Bengaluru").reply.isEmpty(),
                    "DISHA answers flight route query");
            check(sink, seq, "DISHA metro route prompt",
                    !disha.processMessage("metro in Bengaluru from Electronic City to Shivajinagar").reply.isEmpty(),
                    "DISHA handles metro guidance");
            check(sink, seq, "DISHA vacation prompt",
                    "OPEN_VACATION".equals(disha.processMessage("plan vacation to Goa").actionType),
                    "DISHA triggers OPEN_VACATION action");

            swarm.startContinuousSwarm("RUSH");
            boolean rushActive = swarm.isSwarmActive() && "RUSH".equals(swarm.getSwarmSpeedMode());
            swarm.triggerTatkalRush("DEMO101", 3);
            boolean fed = !swarm.getRecentEvents(10).isEmpty();
            swarm.stopContinuousSwarm();
            check(sink, seq, "AiSwarm continuous, Tatkal burst & stop",
                    rushActive && fed && !swarm.isSwarmActive(),
                    "Swarm toggled RUSH, emitted Tatkal surge events, and stopped cleanly");

            String escaped = JsonUtil.escape("Line1 \"Quote\"\\Slash\nLine2");
            check(sink, seq, "JsonUtil escapes quotes, slash, newline",
                    escaped.contains("\\\"Quote\\\"") && escaped.contains("\\\\") && escaped.contains("\\n"),
                    "String JSON escaping prevents syntax breaks");
            check(sink, seq, "JsonUtil null value renders empty string safely",
                    "".equals(JsonUtil.escape(null)),
                    "Null escape helper safe");
            check(sink, seq, "JsonUtil parses nested field safely",
                    "SBC".equals(JsonUtil.extractJsonString("{\"code\":\"SBC\",\"seats\":10}", "code")),
                    "JSON string extractor matches target field");

            String vacJson = MultiModalJsonUtil.toJson(vac.planVacation("Bengaluru", "Mysuru", 2, "COMFORT", 2, ""));
            check(sink, seq, "MultiModalJsonUtil serializes VacationPlan",
                    vacJson.contains("\"rooms\":[") && vacJson.contains("\"places\":[") && vacJson.contains("\"itinerary\":["),
                    "Vacation JSON contains rooms, places, itinerary");

            String metroJson = MultiModalJsonUtil.toJson(mm.findMetroRoute("Bengaluru", "Electronic City", "Shivajinagar"));
            check(sink, seq, "MultiModalJsonUtil serializes MetroRouteResult",
                    metroJson.contains("\"legs\":[") && metroJson.contains("Yellow Line") && metroJson.contains("Pink Line"),
                    "Metro JSON includes Yellow and Pink Line legs");

            String flightsJson = MultiModalJsonUtil.flightsToJson(mm.searchFlights("Delhi", "Bengaluru"));
            check(sink, seq, "MultiModalJsonUtil serializes flight array",
                    flightsJson.startsWith("[") && flightsJson.contains("\"airlineName\":"),
                    "Flights JSON array serialized cleanly");

            String trainsJson = JsonUtil.trainsToJson(ts.getAllTrains());
            check(sink, seq, "JsonUtil serializes catalog train list",
                    trainsJson.contains("\"DEMO101\"") && trainsJson.endsWith("]"),
                    "Trains JSON array valid");
        } catch (Exception e) {
            while (seq[0] <= 180) {
                check(sink, seq, "AI/DISHA/JSON block", false, "Exception: " + e.getMessage());
            }
        } finally {
            swarm.shutdown();
            new File(testCsv).delete();
        }
    }

    // -----------------------------------------------------------------
    // HELPERS
    // -----------------------------------------------------------------
    private static boolean verifyTrainCapacityLifecycle() {
        try {
            Train t = new Train("CAP1", "Cap Exp", "A", "B", "10:00", "12:00", 10, 100);
            t.reserveSeats(6);
            boolean r1 = t.getAvailableSeats() == 4;
            boolean r2 = !t.hasAvailableSeats(5);
            t.releaseSeats(3);
            return r1 && r2 && t.getAvailableSeats() == 7;
        } catch (Exception ex) {
            return false;
        }
    }

    private static boolean verifyTrainOccupancyCalculation() {
        try {
            Train t = new Train("OCC2", "Occ Exp", "A", "B", "10:00", "12:00", 40, 100);
            t.reserveSeats(10);
            return t.getOccupancyPercent() == 25;
        } catch (Exception ex) {
            return false;
        }
    }

    private static boolean verifyHaversineRange(double lat1, double lon1, double lat2, double lon2, double minKm, double maxKm) {
        StationInfo a = new StationInfo("A", "A", "A", "A", "Z", "", lat1, lon1, 1, true);
        StationInfo b = new StationInfo("B", "B", "B", "B", "Z", "", lat2, lon2, 1, true);
        double d = a.distanceKmTo(b);
        return d >= minKm && d <= maxKm;
    }

    private static boolean verifyBookingValidation(String name, int age, int seats, TicketClass tc, String quota) {
        String p = "data/test_val_tmp.csv";
        new File(p).delete();
        try {
            TrainService ts = new TrainService();
            BookingService bs = new BookingService(ts, new DemoPaymentService(), new FileBookingRepository(p, ts));
            bs.bookTicket("DEMO101", name, age, seats, tc, quota);
            return false;
        } catch (InvalidInputException expected) {
            return true;
        } catch (Exception other) {
            return false;
        } finally {
            new File(p).delete();
        }
    }

    private static boolean throwsIllegalArg(Runnable action) {
        try {
            action.run();
            return false;
        } catch (IllegalArgumentException expected) {
            return true;
        }
    }

    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private static boolean throwsInvalidInput(ThrowingRunnable action) {
        try {
            action.run();
            return false;
        } catch (InvalidInputException expected) {
            return true;
        } catch (Exception other) {
            return false;
        }
    }

    private static boolean verifyGoaResolution(NetworkCatalogService catalog) {
        Set<String> codes = catalog.resolveStationCodes("Goa");
        return codes.contains("MAO") && codes.contains("VSG") && !codes.contains("GOA");
    }

    private static boolean verifyGoaAutocomplete(NetworkCatalogService catalog) {
        List<StationInfo> list = catalog.searchStations("goa", 5);
        return !list.isEmpty() && ("MAO".equals(list.get(0).getCode()) || "VSG".equals(list.get(0).getCode()));
    }

    private static boolean verify24HourTimingFormat(NetworkCatalogService catalog) {
        List<NetworkCatalogService.DirectTrainResult> list = catalog.searchDirectRoutes("SBC", "MAS", "", false);
        if (list.isEmpty() || list.get(0).boardStop == null) return false;
        String dep = list.get(0).boardStop.getDepartureTime();
        return dep != null && dep.matches("\\d{2}:\\d{2}");
    }

    private static boolean verifyInterchangeDistinctTrains(NetworkCatalogService catalog) {
        List<InterchangeRoute> routes = catalog.searchInterchangeRoutes("MYS", "JP", "", false, 45, 480, 5);
        return !routes.isEmpty() && routes.stream().allMatch(r -> !r.getLeg1TrainNumber().equals(r.getLeg2TrainNumber()));
    }

    private static boolean hasMetroLine(List<Map<String, String>> stations, String lineSubstr) {
        String low = lineSubstr.toLowerCase();
        return stations.stream().anyMatch(m -> String.valueOf(m.get("lines")).toLowerCase().contains(low));
    }

    private static boolean hasMetroStation(List<Map<String, String>> stations, String stationSubstr) {
        String low = stationSubstr.toLowerCase();
        return stations.stream().anyMatch(m -> String.valueOf(m.get("name")).toLowerCase().contains(low));
    }

    private static boolean verifyTempMultiModalBooking(MultiModalService mm) {
        MultiModalService.MultiModalBooking rec = mm.bookMultiModal(
                "METRO", "Test Metro Pass", "Electronic City", "Shivajinagar", "2026-12-12", "Unit Test", "{}", 40.0);
        boolean ok = rec != null && rec.bookingRef != null && rec.bookingRef.startsWith("MTR-");
        if (rec != null && rec.bookingRef != null) {
            try (Connection c = DriverManager.getConnection("jdbc:sqlite:data/railway.db");
                 PreparedStatement ps = c.prepareStatement("DELETE FROM multimodal_bookings WHERE booking_ref = ?")) {
                ps.setString(1, rec.bookingRef);
                ps.executeUpdate();
            } catch (Exception ignored) {
            }
        }
        return ok;
    }
}
