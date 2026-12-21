package railway.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import railway.model.BerthType;
import railway.model.Booking;
import railway.model.BookingStatus;
import railway.model.CoachLayout;
import railway.model.DivyangPassenger;
import railway.model.InterchangeRoute;
import railway.model.Passenger;
import railway.model.Quota;
import railway.model.SeniorPassenger;
import railway.model.StationStop;
import railway.model.TatkalTicket;
import railway.model.TicketClass;
import railway.model.Train;
import railway.model.TrainSchedule;
import railway.model.TrainType;
import railway.model.VandeBharatTicket;
import railway.service.BookingService;
import railway.service.CancellationPolicy;
import railway.service.FareCalculatorService;
import railway.service.MultiModalService;
import railway.service.NetworkCatalogService;
import railway.service.TrainService;
import railway.service.VacationPlannerService;

/**
 * Local Natural Language Processing Chatbot Service for "Ask DISHA 2.0".
 * 100% self-contained local AI assistant (no external API keys or cloud dependencies).
 * Provides conversational assistance for train searches, seat availability, PNR inquiries,
 * concession rules, and AI Swarm / Tatkal simulation triggers.
 */
public class DishaChatbotService {
    private final TrainService trainService;
    private final BookingService bookingService;
    private final AiSwarmManager swarmManager;
    private NetworkCatalogService catalogService;
    private MultiModalService multiModalService;
    private VacationPlannerService vacationService;

    public DishaChatbotService(TrainService trainService, BookingService bookingService, AiSwarmManager swarmManager) {
        this.trainService = trainService;
        this.bookingService = bookingService;
        this.swarmManager = swarmManager;
    }

    public void setMultiModalServices(NetworkCatalogService catalogService,
                                      MultiModalService multiModalService,
                                      VacationPlannerService vacationService) {
        this.catalogService = catalogService;
        this.multiModalService = multiModalService;
        this.vacationService = vacationService;
    }

    public static class ChatResponse {
        public final String reply;
        public final String intent;
        public final String actionType;
        public final String actionPayload;
        public final List<String> suggestions;

        public ChatResponse(String reply, String intent, String actionType, String actionPayload, List<String> suggestions) {
            this.reply = reply;
            this.intent = intent;
            this.actionType = actionType;
            this.actionPayload = actionPayload;
            this.suggestions = suggestions;
        }

        public String toJson() {
            StringBuilder sb = new StringBuilder("{");
            sb.append("\"reply\":\"").append(escape(reply)).append("\",");
            sb.append("\"intent\":\"").append(escape(intent)).append("\",");
            sb.append("\"actionType\":\"").append(escape(actionType != null ? actionType : "")).append("\",");
            sb.append("\"actionPayload\":").append(actionPayload != null && !actionPayload.isEmpty() ? actionPayload : "null").append(",");
            sb.append("\"suggestions\":[");
            for (int i = 0; i < suggestions.size(); i++) {
                if (i > 0) sb.append(",");
                sb.append("\"").append(escape(suggestions.get(i))).append("\"");
            }
            sb.append("]}");
            return sb.toString();
        }

        private static String escape(String s) {
            if (s == null) return "";
            return s.replace("\\", "\\\\")
                    .replace("\"", "\\\"")
                    .replace("\n", "\\n")
                    .replace("\r", "");
        }
    }

    /**
     * Processes a user chat message and returns an intelligent response with interactive suggestions.
     */
    public ChatResponse processMessage(String rawMessage) {
        if (rawMessage == null || rawMessage.trim().isEmpty()) {
            return new ChatResponse(
                "Namaste! I am Ask DISHA 2.0, your Indian Railways virtual assistant. How may I assist your journey today?",
                "GREETING",
                null,
                null,
                Arrays.asList("Bengaluru to Chennai trains", "Check PNR Status", "Start Tatkal Rush", "Senior Citizen Discount")
            );
        }

        String msg = rawMessage.toLowerCase().trim();

        // 1. GREETINGS
        if (msg.matches("^(hi|hello|hey|namaste|greetings|good (morning|afternoon|evening)|disha).*")) {
            return new ChatResponse(
                "Namaste! 🙏 Welcome to IRCTC Next Generation e-Ticketing System. I am **Ask DISHA 2.0**, your AI assistant powered by local intelligent processing.\n\nYou can ask me to search trains, check real-time seat availability, inspect PNR status, or unleash the **AI Passenger Swarm** to test concurrent Tatkal rush!",
                "GREETING",
                null,
                null,
                Arrays.asList("Bengaluru to Chennai trains", "Check PNR Status", "Trigger Tatkal Rush on DEMO101", "Senior Citizen Concession")
            );
        }

        // 2A. LATEST BOOKING SHORTCUT
        if (msg.contains("latest booking") || msg.contains("last booking")
                || msg.contains("latest pnr") || msg.contains("recent pnr")) {
            Booking latest = bookingService.getLatestBooking();
            if (latest == null) {
                return new ChatResponse(
                    "📭 No reservations have been recorded yet. Search trains to book your first ticket!",
                    "LATEST_BOOKING_EMPTY",
                    null,
                    null,
                    Arrays.asList("Bengaluru to Chennai trains", "Show all trains", "Trigger Tatkal Rush on DEMO101")
                );
            }
            String reply = String.format(
                "🎫 **Latest Reservation: `%s`**\n\n" +
                "- **Passenger:** %s (Age: %d)\n" +
                "- **Train:** %s - %s (%s ➔ %s)\n" +
                "- **Status:** %s | **Quota:** %s | **Fare:** ₹%.2f\n" +
                "- **Allocated Seats:** %s",
                latest.getPnr(), latest.getPassenger().getName(), latest.getPassenger().getAge(),
                latest.getTrain().getNumber(), latest.getTrain().getName(),
                latest.getTrain().getSource(), latest.getTrain().getDestination(),
                latest.getStatusLabel(), latest.getQuota(), latest.getFare(),
                latest.getAllocatedSeatsSummary()
            );
            return new ChatResponse(reply, "LATEST_BOOKING", "SHOW_PNR",
                "{\"pnr\":\"" + latest.getPnr() + "\"}",
                Arrays.asList("Refund for " + latest.getPnr(), "How to cancel " + latest.getPnr(), "Show my bookings summary"));
        }

        // 2. PNR STATUS LOOKUP
        Pattern pnrPattern = Pattern.compile("(pnr[- ]?\\d{4,6})", Pattern.CASE_INSENSITIVE);
        Matcher pnrMatcher = pnrPattern.matcher(msg);
        if (pnrMatcher.find() || msg.contains("pnr") || msg.contains("booking status")) {
            if (pnrMatcher.find(0)) {
                String rawPnr = pnrMatcher.group(1).toUpperCase().replace(" ", "-");
                if (!rawPnr.startsWith("PNR-")) {
                    rawPnr = "PNR-" + rawPnr.replace("PNR", "").trim();
                }
                try {
                    Booking b = bookingService.getBooking(rawPnr);
                    if (msg.contains("refund") || msg.contains("cancellation fee") || msg.contains("cancel charge") || msg.contains("cancel")) {
                        if (b.isCancelled()) {
                            String cancelledReply = String.format(
                                "💸 **Recorded Refund for Cancelled PNR `%s`:**\n\n" +
                                "- **Original Fare:** ₹%.2f\n" +
                                "- **Cancellation Fee:** ₹%.2f\n" +
                                "- **Refund Credited:** ₹%.2f",
                                b.getPnr(), b.getFare(), b.getCancellationFee(), b.getRefundAmount()
                            );
                            return new ChatResponse(cancelledReply, "PNR_REFUND_PREVIEW", "SHOW_PNR",
                                "{\"pnr\":\"" + b.getPnr() + "\"}",
                                Arrays.asList("Check another PNR", "Search all trains", "Refund policy"));
                        }
                        CancellationPolicy.RefundResult r72 = CancellationPolicy.calculateRefund(b, 72.0);
                        if (msg.contains("cancel") && !msg.contains("refund") && !msg.contains("fee") && !msg.contains("charge")) {
                            String cancelGuide = String.format(
                                "🛑 **Cancellation Guidance for `%s`** (%s | ₹%.2f):\n\n" +
                                "- **Estimated >48h Refund:** **₹%.2f** (%.1f%% of fare, Fee: ₹%.2f)\n" +
                                "- **Rule:** %s\n\n" +
                                "I have opened `%s` in the **PNR Status & Cancel** tab so you can choose a cancellation window and confirm.",
                                b.getPnr(), b.getStatusLabel(), b.getFare(),
                                r72.getRefundAmount(), r72.getRefundPercentage(), r72.getCancellationFee(),
                                r72.getRuleApplied(), b.getPnr()
                            );
                            return new ChatResponse(cancelGuide, "PNR_CANCEL_GUIDE", "SHOW_PNR",
                                "{\"pnr\":\"" + b.getPnr() + "\"}",
                                Arrays.asList("Refund for " + b.getPnr(), "Status of " + b.getPnr(), "Refund policy"));
                        }
                        CancellationPolicy.RefundResult r24 = CancellationPolicy.calculateRefund(b, 24.0);
                        CancellationPolicy.RefundResult r8 = CancellationPolicy.calculateRefund(b, 8.0);
                        String refundReply = String.format(
                            "💸 **Estimated Refund Tiers for `%s`** (%s | ₹%.2f):\n\n" +
                            "- **> 48 hrs before departure:** Refund **₹%.2f** (Fee: ₹%.2f)\n" +
                            "- **12–48 hrs before departure:** Refund **₹%.2f** (Fee: ₹%.2f)\n" +
                            "- **4–12 hrs before departure:** Refund **₹%.2f** (Fee: ₹%.2f)\n" +
                            "- **< 4 hrs / Chart Prepared:** ₹0.00 (Non-refundable)",
                            b.getPnr(), b.getStatusLabel(), b.getFare(),
                            r72.getRefundAmount(), r72.getCancellationFee(),
                            r24.getRefundAmount(), r24.getCancellationFee(),
                            r8.getRefundAmount(), r8.getCancellationFee()
                        );
                        return new ChatResponse(refundReply, "PNR_REFUND_PREVIEW", "SHOW_PNR",
                            "{\"pnr\":\"" + b.getPnr() + "\"}",
                            Arrays.asList("Status of " + b.getPnr(), "Refund policy", "Waiting list auto-promotion"));
                    }
                    String statusText = b.isConfirmed() ? "✅ CONFIRMED" : (b.isWaitingList() ? "⏳ WAITING LIST (Rank: " + b.getStatusLabel() + ")" : "❌ CANCELLED");
                    String reply = String.format(
                        "### 🎫 PNR Inquiry Result: `%s`\n\n" +
                        "- **Passenger:** %s (Age: %d)\n" +
                        "- **Train:** %s - %s\n" +
                        "- **Route:** %s ➔ %s\n" +
                        "- **Class:** %s | **Quota:** %s | **Seats Booked:** %d\n" +
                        "- **Concession:** %s\n" +
                        "- **Berth / Coach:** %s\n" +
                        "- **Current Status:** %s\n" +
                        "- **Fare Paid:** ₹%.2f\n\n" +
                        "You can view or cancel this ticket using the Booking History tab.",
                        b.getPnr(), b.getPassenger().getName(), b.getPassenger().getAge(),
                        b.getTrain().getNumber(), b.getTrain().getName(),
                        b.getTrain().getSource(), b.getTrain().getDestination(),
                        b.getTicket().getTicketClass().name(), b.getQuota(), b.getSeatCount(),
                        b.getConcessionSummary(),
                        b.getAllocatedSeatsSummary(),
                        statusText, b.getFare()
                    );
                    return new ChatResponse(reply, "PNR_RESULT", "SHOW_PNR", "{\"pnr\":\"" + b.getPnr() + "\"}",
                        Arrays.asList("Check another PNR", "Book another train", "Start Tatkal Rush"));
                } catch (Exception e) {
                    return new ChatResponse(
                        "🔍 I checked the railway reservation records, but no booking was found for `" + rawPnr + "`. Please verify your 10-digit/alpha PNR number.",
                        "PNR_NOT_FOUND",
                        null,
                        null,
                        Arrays.asList("Search all trains", "Check latest booking", "Bengaluru to Mysuru trains")
                    );
                }
            } else {
                return new ChatResponse(
                    "To check your reservation status, please tell me your PNR number (e.g., `PNR-1001` or `Check status of PNR-1002`).",
                    "PNR_PROMPT",
                    null,
                    null,
                    Arrays.asList("Status of PNR-1001", "Status of PNR-1002", "View My Bookings")
                );
            }
        }

        // 3. TATKAL RULES / TIMING vs. AI SWARM STATUS vs. AI SWARM SIMULATION
        if (msg.contains("swarm status") || msg.contains("swarm stats") || msg.contains("ai status") || msg.contains("ai telemetry")) {
            String swarmReply = String.format(
                "🤖 **AI Passenger Swarm Telemetry:**\n\n" +
                "- **Engine State:** %s (Mode: `%s`)\n" +
                "- **Retained Events:** %d (%d Confirmed | %d Waitlisted | %d Cancelled | %d Failed)\n" +
                "- **Success Rate:** %.1f%% | **Tatkal Events:** %d",
                swarmManager.isSwarmActive() ? "🟢 ACTIVE" : "⏸️ STANDBY",
                swarmManager.getSwarmSpeedMode(),
                swarmManager.getTotalEventCount(),
                swarmManager.getConfirmedEventCount(),
                swarmManager.getWaitingListEventCount(),
                swarmManager.getCancelledEventCount(),
                swarmManager.getFailureEventCount(),
                swarmManager.getBookingAttemptSuccessRatePercent(),
                swarmManager.getTatkalEventCount()
            );
            return new ChatResponse(swarmReply, "AI_SWARM_STATUS", "SWITCH_TAB", "{\"tab\":\"ai-swarm-tab\"}",
                Arrays.asList("Trigger Tatkal Rush on DEMO101", "Show network stats", "Show available trains"));
        }

        boolean isTatkalInfoQuery = msg.contains("timing") || msg.contains("window")
                || msg.contains("when does tatkal") || msg.contains("what is tatkal")
                || msg.contains("tatkal rule") || msg.contains("tatkal charge")
                || msg.contains("tatkal surcharge") || msg.contains("tatkal fee")
                || msg.contains("how does tqwl");
        if (isTatkalInfoQuery) {
            String rulesReply = String.format(
                "⏰ **IRCTC Tatkal Booking Rules & Timings (`TatkalTicket`):**\n\n" +
                "- **AC Opening Window:** **10:00 AM IST** (1 day prior to journey date from origin).\n" +
                "- **Non-AC (`SL`/`2S`) Opening Window:** **11:00 AM IST**.\n" +
                "- **Per-Berth Surcharges:** `1A` ₹%.0f | `2A`/`EC` ₹%.0f | `3A` ₹%.0f | `3E` ₹%.0f | `CC` ₹%.0f | `SL` ₹%.0f | `2S` ₹%.0f.\n" +
                "- **Policy:** Maximum 4 passengers per Tatkal PNR, no concessions allowed, and confirmed Tatkal tickets are non-refundable.",
                TatkalTicket.TATKAL_1A_SURCHARGE, TatkalTicket.TATKAL_2A_SURCHARGE,
                TatkalTicket.TATKAL_AC_SURCHARGE, TatkalTicket.TATKAL_3E_SURCHARGE,
                TatkalTicket.TATKAL_CC_SURCHARGE, TatkalTicket.TATKAL_SL_SURCHARGE,
                TatkalTicket.TATKAL_GEN_SURCHARGE
            );
            return new ChatResponse(rulesReply, "TATKAL_RULES", null, null,
                Arrays.asList("Trigger Tatkal Rush on DEMO101", "What quotas are supported", "Refund policy"));
        }

        if (msg.contains("tatkal") || msg.contains("rush") || msg.contains("swarm") || msg.contains("bots") || msg.contains("simulate") || msg.contains("compete")) {
            // Find train number if specified
            String targetTrain = "DEMO101";
            for (Train t : trainService.getAllTrains()) {
                if (msg.contains(t.getNumber().toLowerCase())) {
                    targetTrain = t.getNumber();
                    break;
                }
            }

            int botCount = swarmManager.calculateTatkalBotCount(targetTrain);
            swarmManager.triggerTatkalRush(targetTrain, botCount);
            Train train = trainService.getTrainByNumber(targetTrain);
            String name = train != null ? train.getName() : "Express";

            String reply = String.format(
                "⚡ **10:00 AM IRCTC TATKAL RUSH SIMULATION TRIGGERED!**\n\n" +
                "I have dispatched **%d autonomous AI passengers** (proportional 50%% capacity, strictly >15 bots) hitting train **%s - %s** simultaneously on **TATKAL QUOTA**!\n\n" +
                "**Realistic Concurrency Highlights:**\n" +
                "- All %d bots are booking under official **TATKAL Quota** with authentic dynamic surcharges.\n" +
                "- Rapid berth decrement: available berths will drop instantly within 500ms.\n" +
                "- Excess passengers automatically queue into **Tatkal Waiting List (TQWL)**!\n\n" +
                "Watch the **Live AI Activity Feed** update in real-time!",
                botCount, targetTrain, name, botCount
            );

            return new ChatResponse(
                reply,
                "TATKAL_TRIGGERED",
                "REFRESH_FEED",
                "{\"trainNumber\":\"" + targetTrain + "\"}",
                Arrays.asList("Trigger another Tatkal rush on " + targetTrain, "Check " + targetTrain + " availability", "How does TQWL work?")
            );
        }

        // 3B. TRAIN SCHEDULE & LIVE RUNNING STATUS
        boolean wantsLive = msg.contains("live") || msg.contains("running") || msg.contains("where is") || msg.contains("track");
        boolean wantsSchedule = msg.contains("schedule") || msg.contains("stops") || msg.contains("timetable") || msg.contains("route map");
        if (wantsLive || wantsSchedule) {
            for (Train t : trainService.getAllTrains()) {
                if (msg.contains(t.getNumber().toLowerCase()) || msg.contains(t.getName().toLowerCase())) {
                    TrainSchedule schedule = trainService.getTrainSchedule(t.getNumber());
                    if (schedule != null) {
                        if (wantsLive && !wantsSchedule) {
                            String liveStatus = schedule.getLiveRunningStatus(45);
                            StationStop currentStop = schedule.getStopAtProgress(45);
                            String stopLine = currentStop != null ? currentStop.getFormattedLabel() : t.getSource();
                            String reply = String.format(
                                "📡 **Live Running Status: %s | %s**\n\n" +
                                "- **Status:** %s\n" +
                                "- **Active Halt:** %s\n" +
                                "- **Total Distance:** %d km across %d stops (%d intermediate halts)\n" +
                                "- **Origin ➔ Destination:** %s ➔ %s\n\n" +
                                "Open **Route & Live** on the train card to scrub simulated journey progress!",
                                t.getNumber(), t.getName(), liveStatus, stopLine,
                                schedule.getTotalDistanceKm(), schedule.getStopCount(), schedule.getIntermediateStopCount(),
                                t.getSource(), t.getDestination()
                            );
                            return new ChatResponse(reply, "TRAIN_LIVE_STATUS", "SHOW_SCHEDULE",
                                "{\"trainNumber\":\"" + t.getNumber() + "\"}",
                                Arrays.asList("Schedule of " + t.getNumber(), "Book on " + t.getNumber(), "Trigger Tatkal Rush on " + t.getNumber()));
                        } else {
                            StringBuilder sb = new StringBuilder();
                            sb.append(String.format("🗺️ **Timetable for %s | %s** (%d km)\n\n",
                                t.getNumber(), t.getName(), schedule.getTotalDistanceKm()));
                            for (StationStop stop : schedule.getStops()) {
                                sb.append(String.format("- **#%d [%s] %s** — Arr: `%s` | Dep: `%s` | %d km\n",
                                    stop.getStopNumber(), stop.getStationCode(), stop.getStationName(),
                                    stop.getArrivalTime(), stop.getDepartureTime(), stop.getDistanceKm()));
                            }
                            sb.append("\n📡 **Live:** ").append(schedule.getLiveRunningStatus(45));
                            return new ChatResponse(sb.toString(), "TRAIN_SCHEDULE", "SHOW_SCHEDULE",
                                "{\"trainNumber\":\"" + t.getNumber() + "\"}",
                                Arrays.asList("Live status of " + t.getNumber(), "Book on " + t.getNumber(), "Show all trains"));
                        }
                    }
                }
            }
        }

        // 3C-0. CLASS FARE MATRIX COMPARISON
        if (msg.contains("compare class") || msg.contains("compare fare")
                || msg.contains("fare matrix") || msg.contains("all classes on")) {
            Train targetTrain = findMentionedTrain(msg);
            if (targetTrain == null) {
                targetTrain = trainService.getTrainByNumber("DEMO101");
            }
            if (targetTrain != null) {
                FareCalculatorService calc = new FareCalculatorService();
                Map<TicketClass, FareCalculatorService.FareBreakdown> matrix =
                        calc.calculateClassMatrix(targetTrain, new Passenger("Guest", 30), Quota.GENERAL, 1);
                StringBuilder sb = new StringBuilder();
                sb.append(String.format("🧾 **All-Class Fare Matrix for %s | %s** (%s ➔ %s):\n\n",
                        targetTrain.getNumber(), targetTrain.getName(),
                        targetTrain.getSource(), targetTrain.getDestination()));
                for (Map.Entry<TicketClass, FareCalculatorService.FareBreakdown> entry : matrix.entrySet()) {
                    TicketClass tc = entry.getKey();
                    FareCalculatorService.FareBreakdown fb = entry.getValue();
                    sb.append(String.format("- **`%s` (%s):** **₹%.2f**%s\n",
                            tc.getShortCode(), tc.getDisplayName(), fb.getTotalFare(),
                            fb.hasCateringCharge() ? " *(incl. catering)*" : ""));
                }
                return new ChatResponse(sb.toString(), "FARE_MATRIX", "SELECT_TRAIN",
                        "{\"trainNumber\":\"" + targetTrain.getNumber() + "\"}",
                        Arrays.asList("Book on " + targetTrain.getNumber(), "Fare on " + targetTrain.getNumber(), "Schedule of " + targetTrain.getNumber()));
            }
        }

        // 3C. FARE BREAKDOWN QUERY
        if (msg.contains("fare") || msg.contains("price") || msg.contains("cost") || msg.contains("how much")) {
            Train targetTrain = findMentionedTrain(msg);
            if (targetTrain == null) {
                targetTrain = trainService.getTrainByNumber("DEMO101");
            }
            if (targetTrain != null) {
                FareCalculatorService calc = new FareCalculatorService();
                Passenger adult = new Passenger("Guest", 30);
                SeniorPassenger senior = new SeniorPassenger("Senior Guest", 65);
                DivyangPassenger divyang = new DivyangPassenger("Divyang Guest", 30, "UDID-DEMO");

                FareCalculatorService.FareBreakdown genBreak = calc.calculateFare(targetTrain, adult, TicketClass.GENERAL, Quota.GENERAL, 1);
                FareCalculatorService.FareBreakdown slBreak = calc.calculateFare(targetTrain, adult, TicketClass.SLEEPER, Quota.GENERAL, 1);
                FareCalculatorService.FareBreakdown acBreak = calc.calculateFare(targetTrain, adult, TicketClass.AC, Quota.GENERAL, 1);
                FareCalculatorService.FareBreakdown acSenior = calc.calculateFare(targetTrain, senior, TicketClass.AC, Quota.GENERAL, 1);
                FareCalculatorService.FareBreakdown acDivyang = calc.calculateFare(targetTrain, divyang, TicketClass.AC, Quota.DIVYANGJAN, 1);
                FareCalculatorService.FareBreakdown acTatkal = calc.calculateFare(targetTrain, adult, TicketClass.AC, Quota.TATKAL, 1);

                String cateringNote = targetTrain.getTrainType() == TrainType.VANDE_BHARAT
                        ? String.format("\n- **Vande Bharat Catering:** +₹%.0f per passenger included", VandeBharatTicket.getCateringCharges())
                        : "";

                String reply = String.format(
                    "💰 **Fare Breakdown for %s | %s** (%s ➔ %s)\n\n" +
                    "- **2S (General):** ₹%.2f\n" +
                    "- **SL (Sleeper):** ₹%.2f\n" +
                    "- **3A (AC incl. 5%% GST):** ₹%.2f\n" +
                    "- **3A Senior Citizen (40%% off + GST):** ₹%.2f\n" +
                    "- **3A Divyangjan (50%% off + GST):** ₹%.2f\n" +
                    "- **3A Tatkal (30%% surge + GST):** ₹%.2f%s",
                    targetTrain.getNumber(), targetTrain.getName(),
                    targetTrain.getSource(), targetTrain.getDestination(),
                    genBreak.getTotalFare(), slBreak.getTotalFare(), acBreak.getTotalFare(),
                    acSenior.getTotalFare(), acDivyang.getTotalFare(), acTatkal.getTotalFare(), cateringNote
                );

                return new ChatResponse(reply, "FARE_BREAKDOWN", "SELECT_TRAIN",
                    "{\"trainNumber\":\"" + targetTrain.getNumber() + "\"}",
                    Arrays.asList("Book on " + targetTrain.getNumber(), "Schedule of " + targetTrain.getNumber(), "Refund policy"));
            }
        }

        // 3C-2. SEGMENT DISTANCE CHECK (e.g. "distance between SBC and KPD on DEMO101")
        if (msg.contains("distance") || msg.contains("how far") || msg.contains("km between")) {
            Pattern distPattern = Pattern.compile("(?:between|from)\\s+([a-zA-Z]{2,20})\\s+(?:and|to)\\s+([a-zA-Z]{2,20})");
            Matcher dm = distPattern.matcher(msg);
            Train distTrain = findMentionedTrain(msg);
            if (distTrain == null) {
                distTrain = trainService.getTrainByNumber("DEMO101");
            }
            if (distTrain != null) {
                TrainSchedule sched = trainService.getTrainSchedule(distTrain.getNumber());
                if (sched != null && dm.find()) {
                    String fromQ = dm.group(1).trim();
                    String toQ = dm.group(2).trim();
                    int km = sched.getDistanceBetween(fromQ, toQ);
                    if (km >= 0) {
                        String reply = String.format(
                            "📏 **Segment Distance on %s | %s**\n\n" +
                            "- **Segment:** `%s` ➔ `%s`\n" +
                            "- **Distance:** **%d km** (Total route: %d km across %d stops)",
                            distTrain.getNumber(), distTrain.getName(),
                            fromQ.toUpperCase(), toQ.toUpperCase(), km,
                            sched.getTotalDistanceKm(), sched.getStopCount()
                        );
                        return new ChatResponse(reply, "ROUTE_DISTANCE", "SHOW_SCHEDULE",
                            "{\"trainNumber\":\"" + distTrain.getNumber() + "\"}",
                            Arrays.asList("Schedule of " + distTrain.getNumber(), "Fare on " + distTrain.getNumber(), "Show all trains"));
                    }
                }
            }
        }

        // 3C-3. JOURNEY DURATION & HALT SUMMARY QUERY
        if ((msg.contains("duration") || msg.contains("how long") || msg.contains("travel time"))
                && !msg.contains("metro") && !msg.contains("flight") && !msg.contains("bus") && !msg.contains("cab")) {
            Train durTrain = findMentionedTrain(msg);
            if (durTrain == null) {
                durTrain = msg.contains("vande")
                        ? trainService.getTrainByNumber("VB20607")
                        : trainService.getTrainByNumber("DEMO101");
            }
            if (durTrain != null) {
                TrainSchedule sched = trainService.getTrainSchedule(durTrain.getNumber());
                int distanceKm = (sched != null && sched.getTotalDistanceKm() > 0) ? sched.getTotalDistanceKm() : 360;
                int stops = sched != null ? sched.getStopCount() : 2;
                int halts = sched != null ? sched.getTotalHaltMinutes() : 0;
                int days = sched != null ? sched.getJourneyDays() : 1;
                String estDuration = durTrain.getTrainType().formatEstimatedDuration(distanceKm);
                String reply = String.format(
                    "⏱️ **Journey Duration & Halt Profile: %s | %s**\n\n" +
                    "- **Route:** %s (%s) ➔ %s (%s)\n" +
                    "- **Distance & Stops:** **%d km** across **%d stops** (%d min total halts, Day %d arrival)\n" +
                    "- **Service Category:** %s %s — Est. Run Time: **%s**",
                    durTrain.getNumber(), durTrain.getName(),
                    durTrain.getSource(), durTrain.getDepartureTime(),
                    durTrain.getDestination(), durTrain.getArrivalTime(),
                    distanceKm, stops, halts, days,
                    durTrain.getTrainType().getBadge(), durTrain.getTrainType().getDisplayName(), estDuration
                );
                return new ChatResponse(reply, "TRAIN_DURATION", "SHOW_SCHEDULE",
                        "{\"trainNumber\":\"" + durTrain.getNumber() + "\"}",
                        Arrays.asList("Schedule of " + durTrain.getNumber(), "Compare classes on " + durTrain.getNumber(), "Book on " + durTrain.getNumber()));
            }
        }

        // 3D-2. INTERMEDIATE CORRIDOR STOP SEARCH (e.g. "corridor between SBC and KPD")
        Pattern corridorPattern = Pattern.compile("(?:corridor|stopping between|trains between)\\s+(?:between\\s+)?([a-zA-Z0-9]{2,15})\\s+(?:and|to|->)\\s+([a-zA-Z0-9]{2,15})");
        Matcher cm = corridorPattern.matcher(msg);
        if (cm.find() && !msg.contains("distance")) {
            String fromStop = cm.group(1).trim();
            String toStop = cm.group(2).trim();
            List<Train> corridorTrains = trainService.searchTrainsStoppingBetween(fromStop, toStop);
            if (!corridorTrains.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                sb.append(String.format("🛤️ **Corridor Trains Stopping `%s` ➔ `%s` (%d found):**\n\n",
                        fromStop.toUpperCase(), toStop.toUpperCase(), corridorTrains.size()));
                for (Train t : corridorTrains) {
                    TrainSchedule sched = trainService.getTrainSchedule(t.getNumber());
                    int segKm = sched != null ? sched.getDistanceBetween(fromStop, toStop) : -1;
                    String distNote = segKm >= 0 ? segKm + " km" : "Scheduled";
                    sb.append(String.format("- **%s | %s** — %s | Seats: **%d** | Base: ₹%.2f\n",
                            t.getNumber(), t.getName(), distNote, t.getAvailableSeats(), t.getBaseFare()));
                }
                return new ChatResponse(sb.toString(), "CORRIDOR_SEARCH", "SHOW_SCHEDULE",
                    "{\"trainNumber\":\"" + corridorTrains.get(0).getNumber() + "\"}",
                    Arrays.asList("Schedule of " + corridorTrains.get(0).getNumber(), "Fare on " + corridorTrains.get(0).getNumber(), "Show all trains"));
            }
        }

        // 3D. INTERMEDIATE STATION STOP SEARCH
        boolean isStationMetaQuery = msg.contains("station info") || msg.contains("station details")
                || msg.contains("about station") || msg.contains("station code");
        String stationQuery = isStationMetaQuery ? null : extractStationQuery(msg);
        if (stationQuery != null) {
            List<Train> stationTrains = trainService.searchTrainsByStation(stationQuery);
            if (!stationTrains.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                sb.append(String.format("🚉 **Trains halting at `%s` (%d found):**\n\n",
                        stationQuery.toUpperCase(), stationTrains.size()));
                for (Train t : stationTrains) {
                    TrainSchedule sched = trainService.getTrainSchedule(t.getNumber());
                    StationStop stop = sched != null ? (sched.findStopByCode(stationQuery) != null ? sched.findStopByCode(stationQuery) : sched.findStopByName(stationQuery)) : null;
                    String timing = stop != null
                            ? String.format("Arr: `%s` / Dep: `%s` (%d km)", stop.getArrivalTime(), stop.getDepartureTime(), stop.getDistanceKm())
                            : String.format("%s ➔ %s", t.getSource(), t.getDestination());
                    sb.append(String.format("- **%s | %s** — %s | Seats: **%d**\n",
                            t.getNumber(), t.getName(), timing, t.getAvailableSeats()));
                }
                return new ChatResponse(sb.toString(), "STATION_STOP_SEARCH", "SHOW_SCHEDULE",
                    "{\"trainNumber\":\"" + stationTrains.get(0).getNumber() + "\"}",
                    Arrays.asList("Schedule of " + stationTrains.get(0).getNumber(), "Fare on " + stationTrains.get(0).getNumber(), "Show all trains"));
            }
        }

        // 3E. VACATION PLANNER & HOTEL/ATTRACTION QUERIES
        if (vacationService != null && (msg.contains("vacation") || msg.contains("holiday") || msg.contains("trip to")
                || msg.contains("rooms in") || msg.contains("hotels in") || msg.contains("places to visit") || msg.contains("places in"))) {
            Pattern tripPattern = Pattern.compile("(?:from)\\s+([a-zA-Z ]{2,25})\\s+(?:to)\\s+([a-zA-Z ]{2,25})");
            Matcher tm = tripPattern.matcher(msg);
            String src = "Bengaluru";
            String dst = "Mysuru";
            if (tm.find()) {
                src = tm.group(1).trim();
                dst = tm.group(2).trim().replaceAll("\\s+(for|in|under|on).*$", "");
            } else {
                Pattern inPattern = Pattern.compile("(?:in|to|visit)\\s+([a-zA-Z]{3,25})");
                Matcher im = inPattern.matcher(msg);
                if (im.find()) dst = im.group(1).trim();
            }
            VacationPlannerService.VacationPlan plan = vacationService.planVacation(src, dst, 3, "COMFORT", 2, "");
            StringBuilder sb = new StringBuilder();
            sb.append(String.format("🌴 **Vacation Plan: %s ➔ %s (%d Days, %d Travellers)**\n\n",
                    plan.sourceCity, plan.destCity, plan.days, plan.travelers));
            sb.append(String.format("- **Best Transit:** %s\n", plan.arrivalSummary));
            sb.append(String.format("- **Rooms Available (%d properties):** e.g., %s (₹%.0f/night)\n",
                    plan.rooms.size(),
                    plan.rooms.isEmpty() ? "Station Retiring Room" : plan.rooms.get(0).name,
                    plan.rooms.isEmpty() ? 1100.0 : plan.rooms.get(0).pricePerNight));
            sb.append(String.format("- **Top Places to See (%d attractions):** %s\n",
                    plan.places.size(),
                    plan.places.isEmpty() ? plan.destCity + " Heritage Walk" : plan.places.get(0).name));
            sb.append(String.format("- **Estimated Budget:** ₹%.0f total (₹%.0f/person)",
                    ((Number) plan.budgetBreakdown.get("totalCost")).doubleValue(),
                    ((Number) plan.budgetBreakdown.get("perPersonCost")).doubleValue()));
            String payload = String.format("{\"source\":\"%s\",\"destination\":\"%s\"}", plan.sourceCity, plan.destCity);
            return new ChatResponse(sb.toString(), "VACATION_PLAN", "OPEN_VACATION", payload,
                    Arrays.asList("Open Vacation Planner", "Flights to " + plan.destCity, "Buses to " + plan.destCity));
        }

        // 3F. METRO, FLIGHT, BUS & CAB QUERIES
        if (multiModalService != null && (msg.contains("metro") || msg.contains("flight") || msg.contains("bus") || msg.contains("cab"))) {
            if (msg.contains("metro")) {
                return new ChatResponse(
                        "🚇 **Indian Metro Network (8 Cities Live):**\n\n" +
                        "I support shortest-path routing with line-color interchanges & QR tickets for **Delhi (DMRC), Bengaluru (Namma Metro), Chennai, Hyderabad, Mumbai, Kolkata, Kochi, and Pune**.\n\n" +
                        "Switching you to the **🚇 Metro** portal!",
                        "OPEN_METRO", "SWITCH_TAB", "{\"tab\":\"metro-tab\"}",
                        Arrays.asList("Open Flights", "Open Buses", "Plan Vacation")
                );
            }
            if (msg.contains("flight")) {
                return new ChatResponse(
                        "✈️ **Domestic Flights (121 Indian Airports / 1,370+ Routes):**\n\n" +
                        "Search direct & 1-stop Economy/Business flights powered by OpenFlights & MakeMyTrip data.\n\nSwitching to **✈️ Flights**!",
                        "OPEN_FLIGHTS", "SWITCH_TAB", "{\"tab\":\"flights-tab\"}",
                        Arrays.asList("Open Buses", "Open Cabs", "Plan Vacation")
                );
            }
            if (msg.contains("bus")) {
                return new ChatResponse(
                        "🚌 **Intercity & Hill-Station Buses (KSRTC, MSRTC, HRTC, Volvo):**\n\n" +
                        "Pick your exact Lower/Upper sleeper berth or seater seat!\n\nSwitching to **🚌 Buses**!",
                        "OPEN_BUSES", "SWITCH_TAB", "{\"tab\":\"buses-tab\"}",
                        Arrays.asList("Open Flights", "Open Cabs", "Plan Vacation")
                );
            }
            return new ChatResponse(
                    "🚕 **Station, Airport & Outstation Cabs:**\n\n" +
                    "Compare transparent Auto, Mini, Sedan, SUV & EV fares between any of the 8,990 stations!\n\nSwitching to **🚕 Cabs**!",
                    "OPEN_CABS", "SWITCH_TAB", "{\"tab\":\"cabs-tab\"}",
                    Arrays.asList("Open Metro", "Open Flights", "Plan Vacation")
            );
        }

        // 4. ROUTE & TRAIN SEARCH (supports 8,990+ stations & interchange fallback when catalogService attached)
        if (catalogService != null && catalogService.isLoaded()) {
            Pattern fromTo = Pattern.compile("(?:from|between)\\s+([a-zA-Z0-9 ()]{2,30})\\s+(?:to|and|->)\\s+([a-zA-Z0-9 ()]{2,30})");
            Matcher ftm = fromTo.matcher(msg);
            if (ftm.find() && !msg.contains("distance")) {
                String qSrc = ftm.group(1).trim();
                String qDst = ftm.group(2).trim().replaceAll("\\s+(trains?|on|for).*$", "");
                List<NetworkCatalogService.DirectTrainResult> direct = catalogService.searchDirectRoutes(qSrc, qDst, "", false);
                if (!direct.isEmpty()) {
                    StringBuilder sb = new StringBuilder();
                    sb.append(String.format("🚆 **Found %d real train(s) from %s to %s:**\n\n", direct.size(), qSrc, qDst));
                    int lim = Math.min(5, direct.size());
                    for (int i = 0; i < lim; i++) {
                        NetworkCatalogService.DirectTrainResult d = direct.get(i);
                        sb.append(String.format("- **%s | %s** (%s)\n  %s `%s` ➔ %s `%s` | %d km | Base ₹%.0f\n",
                                d.catalog.number, d.catalog.name, d.catalog.runningDaysLabel,
                                d.boardStop.getStationCode(), d.boardStop.getDepartureTime(),
                                d.deboardStop.getStationCode(), d.deboardStop.getArrivalTime(),
                                d.segmentDistanceKm, d.segmentBaseFare));
                    }
                    String payload = String.format("{\"source\":\"%s\",\"destination\":\"%s\"}", qSrc, qDst);
                    return new ChatResponse(sb.toString(), "TRAIN_SEARCH", "APPLY_SEARCH", payload,
                            Arrays.asList("Plan vacation from " + qSrc + " to " + qDst, "Compare all modes", "Show all trains"));
                }
                List<InterchangeRoute> inter = catalogService.searchInterchangeRoutes(qSrc, qDst, "", false, 45, 480, 3);
                if (!inter.isEmpty()) {
                    InterchangeRoute ic = inter.get(0);
                    String reply = String.format(
                            "🔁 **No direct train found — Showing %d Alternate Connecting Route(s):**\n\n" +
                            "1. **Board** `%s %s` at **%s (%s)** at `%s`\n" +
                            "2. **Deboard** at **%s (%s)** at `%s` *(Layover: %s)*\n" +
                            "3. **Board** `%s %s` at **%s (%s)** at `%s` ➔ **Arrive %s (%s)** at `%s`\n\n" +
                            "Combined Base Fare: **₹%.0f** | Total Duration: **%s** | Distance: **%d km**",
                            inter.size(),
                            ic.getLeg1TrainNumber(), ic.getLeg1TrainName(), ic.getBoardStationName(), ic.getBoardStationCode(), ic.getBoardDeparture24h(),
                            ic.getDeboardStationName(), ic.getDeboardStationCode(), ic.getDeboardArrival24h(),
                            ic.getFormattedLayover(),
                            ic.getLeg2TrainNumber(), ic.getLeg2TrainName(), ic.getReboardStationName(), ic.getReboardStationCode(), ic.getReboardDeparture24h(),
                            ic.getArriveStationName(), ic.getArriveStationCode(), ic.getArriveArrival24h(),
                            ic.getTotalBaseFare(), ic.getFormattedTotalDuration(), ic.getTotalDistanceKm()
                    );
                    String payload = String.format("{\"source\":\"%s\",\"destination\":\"%s\"}", qSrc, qDst);
                    return new ChatResponse(reply, "INTERCHANGE_SEARCH", "APPLY_SEARCH", payload,
                            Arrays.asList("Plan vacation from " + qSrc + " to " + qDst, "Open Flights", "Open Buses"));
                }
            }
        }

        String detectedSource = null;
        String detectedDest = null;

        String[] cities = {"bengaluru", "bangalore", "chennai", "mysuru", "mysore", "hyderabad", "delhi", "mumbai"};
        for (String c : cities) {
            if (msg.contains("from " + c) || (msg.contains(c) && detectedSource == null && (msg.contains("to") || msg.contains("->")))) {
                if (detectedSource == null) detectedSource = normalizeCity(c);
            } else if (msg.contains("to " + c) || (detectedSource != null && msg.contains(c))) {
                if (detectedDest == null && !normalizeCity(c).equalsIgnoreCase(detectedSource)) {
                    detectedDest = normalizeCity(c);
                }
            }
        }

        // Direct common routes shortcut
        if (detectedSource == null && detectedDest == null) {
            if (msg.contains("chennai")) {
                detectedSource = "Bengaluru";
                detectedDest = "Chennai";
            } else if (msg.contains("mysuru") || msg.contains("mysore")) {
                detectedSource = "Bengaluru";
                detectedDest = "Mysuru";
            } else if (msg.contains("hyderabad")) {
                detectedSource = "Chennai";
                detectedDest = "Hyderabad";
            }
        }

        if (detectedSource != null && detectedDest != null) {
            try {
                List<Train> results = trainService.searchTrains(detectedSource, detectedDest);
                if (results.isEmpty()) {
                    return new ChatResponse(
                        String.format("I found no direct trains connecting **%s** to **%s** in our current schedule. Please try Bengaluru ➔ Chennai or Bengaluru ➔ Mysuru.", detectedSource, detectedDest),
                        "SEARCH_NO_RESULTS",
                        null,
                        null,
                        Arrays.asList("Bengaluru to Chennai trains", "Bengaluru to Mysuru trains", "Show all trains")
                    );
                }

                StringBuilder sb = new StringBuilder();
                sb.append(String.format("🚆 **Found %d train(s) from %s to %s:**\n\n", results.size(), detectedSource, detectedDest));
                for (Train t : results) {
                    sb.append(String.format("- **%s | %s**\n  Depart: `%s` ➔ Arrive: `%s`\n  Available Seats: **%d** | Base Fare: ₹%.2f\n\n",
                        t.getNumber(), t.getName(), t.getDepartureTime(), t.getArrivalTime(), t.getAvailableSeats(), t.getBaseFare()));
                }
                sb.append("Click below to auto-fill your booking search!");

                String payload = String.format("{\"source\":\"%s\",\"destination\":\"%s\"}", detectedSource, detectedDest);
                return new ChatResponse(sb.toString(), "TRAIN_SEARCH", "APPLY_SEARCH", payload,
                    Arrays.asList("Trigger Tatkal Rush on " + results.get(0).getNumber(), "Check waiting list for " + results.get(0).getNumber(), "Senior Citizen Discount"));
            } catch (Exception e) {
                // fall through
            }
        }

        // 4B. TRAIN-SPECIFIC OR NETWORK-WIDE WAITING LIST QUERY
        if (msg.contains("waiting list") || msg.contains("waitlist") || msg.matches(".*\\bwl\\b.*")) {
            Train wlTrain = findMentionedTrain(msg);
            if (wlTrain != null) {
                List<Booking> wlQueue = bookingService.getWaitingList(wlTrain.getNumber());
                StringBuilder sb = new StringBuilder();
                sb.append(String.format("⏳ **Waiting List Queue for %s | %s**\n\n", wlTrain.getNumber(), wlTrain.getName()));
                sb.append(String.format("- **Available Seats:** %d / %d\n", wlTrain.getAvailableSeats(), wlTrain.getTotalSeats()));
                sb.append(String.format("- **Waiting Queue Depth:** %d / %d\n\n", wlQueue.size(), BookingService.MAX_WAITING_LIST_LIMIT));
                if (wlQueue.isEmpty()) {
                    sb.append("No passengers are currently on the waiting list for this train.");
                } else {
                    int limit = Math.min(5, wlQueue.size());
                    for (int i = 0; i < limit; i++) {
                        Booking wb = wlQueue.get(i);
                        sb.append(String.format("- **%s** (`%s`) — %s (%d seats)\n",
                                wb.getStatusLabel(), wb.getPnr(), wb.getPassenger().getName(), wb.getSeatCount()));
                    }
                }
                return new ChatResponse(sb.toString(), "TRAIN_WAITING_LIST", "SELECT_TRAIN",
                        "{\"trainNumber\":\"" + wlTrain.getNumber() + "\"}",
                        Arrays.asList("Book on " + wlTrain.getNumber(), "Trigger Tatkal Rush on " + wlTrain.getNumber(), "Schedule of " + wlTrain.getNumber()));
            } else if (msg.contains("summary") || msg.contains("queue") || msg.contains("all") || msg.contains("depth")) {
                StringBuilder sb = new StringBuilder("⏳ **Network Waiting List Summary:**\n\n");
                int totalWl = 0;
                for (Train t : trainService.getAllTrains()) {
                    int depth = bookingService.getWaitingList(t.getNumber()).size();
                    totalWl += depth;
                    sb.append(String.format("- **%s (%s):** %d queued | %d/%d open seats\n",
                            t.getNumber(), t.getName(), depth, t.getAvailableSeats(), t.getTotalSeats()));
                }
                sb.append(String.format("\n**Total Waitlisted Reservations:** %d", totalWl));
                return new ChatResponse(sb.toString(), "WAITING_LIST_SUMMARY", "SWITCH_TAB", "{\"tab\":\"wl-tab\"}",
                        Arrays.asList("Trigger Tatkal Rush on DEMO101", "Show available trains", "Show network stats"));
            }
        }

        // 4C. TRAIN TYPE FILTER QUERY (e.g., "vande bharat trains", "shatabdi trains")
        if (msg.contains("train") && (msg.contains("vande") || msg.contains("shatabdi") || msg.contains("rajdhani") || msg.contains("mail"))) {
            TrainType filterType = TrainType.MAIL_EXPRESS;
            if (msg.contains("vande")) filterType = TrainType.VANDE_BHARAT;
            else if (msg.contains("shatabdi")) filterType = TrainType.SHATABDI;
            else if (msg.contains("rajdhani")) filterType = TrainType.RAJDHANI;

            List<Train> typedTrains = trainService.getTrainsByType(filterType);
            if (!typedTrains.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                sb.append(String.format("%s **%s Trains (%d found):**\n\n",
                        filterType.getBadge(), filterType.getDisplayName(), typedTrains.size()));
                for (Train t : typedTrains) {
                    sb.append(String.format("- **%s | %s**: %s ➔ %s | Seats: **%d** | Base: ₹%.2f\n",
                            t.getNumber(), t.getName(), t.getSource(), t.getDestination(),
                            t.getAvailableSeats(), t.getBaseFare()));
                }
                return new ChatResponse(sb.toString(), "TRAIN_TYPE_LIST", "SELECT_TRAIN",
                        "{\"trainNumber\":\"" + typedTrains.get(0).getNumber() + "\"}",
                        Arrays.asList("Schedule of " + typedTrains.get(0).getNumber(), "Fare on " + typedTrains.get(0).getNumber(), "Show all trains"));
            }
        }

        // 4D. INTERACTIVE LHB COACH LAYOUT & BERTH MAP QUERY
        if (msg.contains("coach layout") || msg.contains("seat map") || msg.contains("coach composition")) {
            TicketClass requestedClass = extractMentionedTicketClass(msg);
            Train coachTrain = findMentionedTrain(msg);
            if (requestedClass != null || coachTrain != null) {
                TicketClass effectiveClass = requestedClass != null
                        ? requestedClass
                        : (coachTrain.getTrainType().isChairCarService() ? TicketClass.CHAIR_CAR : TicketClass.AC);
                double occ = coachTrain != null ? coachTrain.getOccupancyPercent() / 100.0 : 0.0;
                CoachLayout layout = CoachLayout.buildForClass(null, effectiveClass, occ);
                String berthSummary = effectiveClass.isChairCarClass()
                        ? String.format("Window (`WS`): **%d** | Aisle (`AS`): **%d**",
                                layout.getAvailableCountByBerthType(BerthType.WINDOW),
                                layout.getAvailableCountByBerthType(BerthType.AISLE))
                        : String.format("Lower (`LB`): **%d** | Side Lower (`SL`): **%d** | Upper (`UB`): **%d**",
                                layout.getAvailableCountByBerthType(BerthType.LOWER),
                                layout.getAvailableCountByBerthType(BerthType.SIDE_LOWER),
                                layout.getAvailableCountByBerthType(BerthType.UPPER));
                String trainNote = coachTrain != null
                        ? String.format(" on **%s | %s** (%d%% occupied)",
                                coachTrain.getNumber(), coachTrain.getName(), coachTrain.getOccupancyPercent())
                        : "";
                String reply = String.format(
                        "🚃 **LHB Coach Layout: `%s` (%s)**%s\n\n" +
                        "- **Rake Spec:** %s\n" +
                        "- **Configuration:** %s\n" +
                        "- **Open Seats / Berths:** **%d / %d** (%d%% coach occupancy)\n" +
                        "- **Available Breakdown:** %s",
                        layout.getCoachId(), effectiveClass.getDisplayName(), trainNote,
                        layout.getRakeType(), layout.getLayoutDescription(),
                        layout.getAvailableSeats(), layout.getTotalSeats(), layout.getOccupancyPercent(),
                        berthSummary
                );
                String actionType = coachTrain != null ? "SELECT_TRAIN" : null;
                String payload = coachTrain != null ? ("{\"trainNumber\":\"" + coachTrain.getNumber() + "\"}") : null;
                return new ChatResponse(reply, "COACH_LAYOUT_DETAILS", actionType, payload,
                        Arrays.asList("Compare classes on " + (coachTrain != null ? coachTrain.getNumber() : "DEMO101"),
                                "Explain berth layout codes", "What quotas are supported"));
            }
        }

        // 4E. STATION METADATA & HALTS LOOKUP (e.g. "station info SBC", "about station KPD")
        Pattern stationInfoPattern = Pattern.compile("(?:station info|station details|about station|station code)\\s+(?:for\\s+|of\\s+)?([a-zA-Z0-9]{2,15})");
        Matcher sim = stationInfoPattern.matcher(msg);
        if (sim.find()) {
            String code = sim.group(1).trim().toUpperCase();
            railway.model.StationInfo info = (catalogService != null && catalogService.isLoaded())
                    ? catalogService.getStationByCode(code)
                    : null;
            List<Train> halting = trainService.searchTrainsByStation(code);
            if (info != null || !halting.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                if (info != null) {
                    sb.append(String.format("🚉 **Station Directory: %s**\n\n", info.getFullLocationSummary()));
                    sb.append(String.format("- **Coordinates:** %s | **Major Junction:** %s\n",
                            info.getFormattedCoordinates(), info.isMajorJunction() ? "Yes" : "No"));
                    sb.append(String.format("- **Catalog Daily Halts:** %d\n", info.getHaltCount()));
                } else {
                    sb.append(String.format("🚉 **Station Halts for `%s`:**\n\n", code));
                }
                if (!halting.isEmpty()) {
                    sb.append(String.format("- **Active Scheduled Services (%d):** ", halting.size()));
                    for (int i = 0; i < halting.size(); i++) {
                        if (i > 0) sb.append(", ");
                        sb.append("**").append(halting.get(i).getNumber()).append("**");
                    }
                }
                String actionType = !halting.isEmpty() ? "SHOW_SCHEDULE" : null;
                String payload = !halting.isEmpty() ? ("{\"trainNumber\":\"" + halting.get(0).getNumber() + "\"}") : null;
                return new ChatResponse(sb.toString(), "STATION_INFO", actionType, payload,
                        Arrays.asList("Show available trains", "Show all trains", "What can you do"));
            }
        }

        // 5. SEAT AVAILABILITY CHECK
        Train mentioned = findMentionedTrain(msg);
        if (mentioned != null) {
            List<Booking> wl = bookingService.getWaitingList(mentioned.getNumber());
            String availText = mentioned.getAvailableSeats() > 0
                ? "🟢 **AVAILABLE - " + String.format("%04d", mentioned.getAvailableSeats()) + " Seats**"
                : "🔴 **SEATS FULL** (Waiting List Queue: " + wl.size() + " passengers)";

            String reply = String.format(
                "📊 **Live Status for %s | %s**\n\n" +
                "- **Route:** %s to %s\n" +
                "- **Departure:** %s | **Arrival:** %s\n" +
                "- **Current Status:** %s\n" +
                "- **Base Fare:** ₹%.2f\n" +
                "- **Waiting List Depth:** %d / 100 max\n\n" +
                "Would you like to book a seat or simulate concurrent demand?",
                mentioned.getNumber(), mentioned.getName(), mentioned.getSource(), mentioned.getDestination(),
                mentioned.getDepartureTime(), mentioned.getArrivalTime(), availText, mentioned.getBaseFare(), wl.size()
            );

            return new ChatResponse(reply, "TRAIN_STATUS", "SELECT_TRAIN", "{\"trainNumber\":\"" + mentioned.getNumber() + "\"}",
                Arrays.asList("Book on " + mentioned.getNumber(), "⚡ Tatkal Rush on " + mentioned.getNumber(), "Fare on " + mentioned.getNumber()));
        }

        // 5B. VANDE BHARAT & DYNAMIC PRICING INFO
        if (msg.contains("vande bharat") || msg.contains("dynamic pricing") || msg.contains("catering")) {
            return new ChatResponse(
                String.format(
                    "🚄 **Vande Bharat Express (`VandeBharatTicket`) Highlights:**\n\n" +
                    "- **Dynamic Surge Pricing:** Standard fare below 50%% occupancy, **+15%%** above 50%% occupancy, and **+25%%** above 80%% occupancy.\n" +
                    "- **Onboard Catering:** Includes **₹%.0f** complimentary breakfast/tea per passenger.\n" +
                    "- **Service:** `VB20607` (Bengaluru ➔ Chennai) and `20607` (Bengaluru ➔ Mysuru).",
                    VandeBharatTicket.getCateringCharges()
                ),
                "VANDE_BHARAT_INFO",
                null,
                null,
                Arrays.asList("Schedule of VB20607", "Fare on VB20607", "Live status of VB20607")
            );
        }

        // 6. SENIOR CITIZEN, DIVYANGJAN & CONCESSIONS
        if (msg.contains("divyang") || msg.contains("udid") || msg.contains("disability") || msg.contains("handicapped")) {
            return new ChatResponse(
                "♿ **Divyangjan Concession Rules (`DivyangPassenger`):**\n\n" +
                "1. **Eligibility:** Travelers holding a valid **UDID / Disability Certificate**.\n" +
                "2. **Discount Rate:** **50% statutory concession** on base fare (except Tatkal quota).\n" +
                "3. **Berth Priority:** Automatic Lower Berth (`LB`) preference during seat allocation.",
                "DIVYANG_CONCESSION_INFO",
                null,
                null,
                Arrays.asList("Senior Citizen Concession", "Bengaluru to Chennai trains", "Refund policy")
            );
        }

        if (msg.contains("senior") || msg.contains("discount") || msg.contains("concession")
                || Pattern.compile("\\bage\\b").matcher(msg).find() || msg.contains("elderly")) {
            return new ChatResponse(
                "👵 **Senior Citizen Concession Rules (Alliance University CDAP - CO-2):**\n\n" +
                "1. **Eligibility:** Passengers aged **60 years and above** automatically qualify for Senior Citizen concession.\n" +
                "2. **Discount Rate:** **40% concession** is deducted from the base fare across all ticket classes (General, Sleeper, and AC).\n" +
                "3. **Implementation:** Powered by Object-Oriented Polymorphism via Java inheritance (`SeniorPassenger extends Passenger`).\n" +
                "4. Simply enter your age as 60 or above during booking to see the discount applied automatically!",
                "CONCESSION_INFO",
                null,
                null,
                Arrays.asList("Divyangjan concession", "Bengaluru to Chennai trains", "Check PNR Status")
            );
        }

        // 6B. REFUND & CANCELLATION POLICY (exclude network telemetry queries like "refunds issued")
        if (!msg.contains("refunds issued")
                && (msg.contains("refund") || msg.contains("cancellation fee") || msg.contains("cancel rule") || msg.contains("clerkage"))) {
            return new ChatResponse(
                String.format(
                    "💸 **IRCTC Tiered Cancellation & Refund Policy (`CancellationPolicy`):**\n\n" +
                    "- **> 48 hrs before departure:** Flat fee per berth (AC/EC: ₹240, CC: ₹180, SL: ₹120, 2S: ₹60).\n" +
                    "- **48 hrs – 12 hrs:** **25%%** deduction (subject to class flat minimum).\n" +
                    "- **12 hrs – 4 hrs:** **50%%** deduction (subject to class flat minimum).\n" +
                    "- **< 4 hrs / Chart Prepared:** **0%% refund**.\n" +
                    "- **Waiting List (WL):** Flat **₹%.0f** clerkage per berth.\n" +
                    "- **Confirmed Tatkal:** Non-refundable (**0%% refund**).",
                    CancellationPolicy.CLERKAGE_CHARGE_WL
                ),
                "REFUND_POLICY",
                null,
                null,
                Arrays.asList("Check PNR Status", "Waiting list auto-promotion", "Schedule of DEMO101")
            );
        }

        // 6C. RESERVATION QUOTAS & BERTH LAYOUT INFO
        if (msg.contains("quota") || msg.contains("ladies") || msg.contains("premium tatkal")) {
            StringBuilder qb = new StringBuilder("🏷️ **Indian Railways Reservation Quotas (`Quota`):**\n\n");
            for (Quota q : Quota.values()) {
                String rule = q.getSurgeFactor() > 0
                        ? String.format("+%.0f%% dynamic surge, no concessions", q.getSurgeFactor() * 100)
                        : (q == Quota.DIVYANGJAN ? "50% concession + Lower Berth priority"
                        : (q == Quota.SENIOR_CITIZEN ? "40% concession (Age 60+) + Lower Berth priority" : "Standard fare & concessions"));
                qb.append(String.format("- **%s (`%s`)** — %s\n", q.getDisplayName(), q.getCode(), rule));
            }
            return new ChatResponse(qb.toString(), "QUOTA_INFO", null, null,
                Arrays.asList("Divyangjan concession", "Senior Citizen Concession", "Bengaluru to Chennai trains"));
        }

        if (msg.contains("berth") || msg.contains("coach layout") || msg.contains("window seat")) {
            return new ChatResponse(
                "💺 **Coach & Berth Allocation Codes (`BerthType`):**\n\n" +
                "- **`LB` (Lower Berth)** & **`SL` (Side Lower)** — Prioritized automatically for Senior Citizens (60+) & Divyangjan passengers.\n" +
                "- **`MB` (Middle Berth)** & **`UB` (Upper Berth)** & **`SU` (Side Upper)** — Standard Sleeper (`S`) and 3A (`B`) tiers.\n" +
                "- **`WS` (Window Seat)** & **`AS` (Aisle Seat)** — Allocated on Shatabdi & Vande Bharat Chair Cars (`CC` / `EC`).\n\n" +
                "Click **💺 3D Coach View** on any train card to inspect live compartment occupancy!",
                "BERTH_LAYOUT_INFO",
                null,
                null,
                Arrays.asList("Coach layout for 3A", "Coach layout for 1A", "Divyangjan concession")
            );
        }

        // 6D. TRAVEL CLASS GUIDE (1A, 2A, 3A, 3E, SL, CC, EC, 2S)
        if (msg.contains("travel class") || msg.contains("ticket class") || msg.contains("coach class")
                || msg.contains("ac class") || msg.contains("3e") || msg.contains("2a") || msg.contains("1a")
                || msg.contains("chair car")) {
            StringBuilder cb = new StringBuilder("🚃 **Indian Railways Travel Classes (`TicketClass`):**\n\n");
            for (TicketClass tc : TicketClass.values()) {
                cb.append(String.format("- **`%s` — %s**: **%.1fx** base fare%s\n",
                        tc.getShortCode(), tc.getDisplayName(), tc.getFareMultiplier(),
                        tc.isAcClass() ? " (+5% AC GST)" : " (No GST)"));
            }
            return new ChatResponse(cb.toString(), "TICKET_CLASS_INFO", null, null,
                Arrays.asList("Fare on DEMO101", "Explain berth layout codes", "What quotas are supported"));
        }

        // 6E. INTERCHANGE / CONNECTING ROUTES HELP
        if (msg.contains("interchange") || msg.contains("connecting train") || msg.contains("alternate route")) {
            return new ChatResponse(
                "🔁 **1-Interchange Connecting Rail Routing:**\n\n" +
                "- When no direct train connects two stations across our **8,990+ station** network, the engine automatically searches 2-leg connecting journeys.\n" +
                "- **Layover Window:** Matches feasible transfers between **45 min and 8 hrs**, including nearby same-city station hubs.\n" +
                "- Try asking: *\"Trains from Mysuru to Jaipur\"* to see live connecting routes!",
                "INTERCHANGE_INFO",
                null,
                null,
                Arrays.asList("Trains from Mysuru to Jaipur", "Bengaluru to Chennai trains", "Open Flights")
            );
        }

        // 6F. LUGGAGE ALLOWANCE & BOARDING ID PROOF GUIDELINES
        if (msg.contains("luggage") || msg.contains("baggage") || msg.contains("id proof")
                || msg.contains("aadhaar") || msg.contains("passport") || msg.contains("documents")) {
            return new ChatResponse(
                "🧳 **Indian Railways Boarding ID & Luggage Guidelines:**\n\n" +
                "- **Accepted Original IDs:** Aadhaar / mAadhaar, DigiLocker, Passport, Driving Licence, Voter ID, or PAN Card.\n" +
                "- **Free Luggage Allowance:** `1A` **70 kg** | `2A` **50 kg** | `3A`/`3E`/`CC`/`SL` **40 kg** | `2S` **35 kg**.\n" +
                "- **Concession Proofs:** Senior Citizens (60+) carry age proof; Divyangjan passengers carry their valid **UDID / Disability Certificate**.",
                "TRAVEL_GUIDELINES",
                null,
                null,
                Arrays.asList("Divyangjan concession", "Senior Citizen Concession", "Tatkal timing and rules")
            );
        }

        // 7. WAITING LIST & AUTO-PROMOTION EXPLANATION
        if (msg.contains("waiting list") || msg.contains("wl") || msg.contains("rac") || msg.contains("promotion") || msg.contains("cancellation")) {
            return new ChatResponse(
                "📋 **Waiting List & Auto-Promotion Engine (CO-4 & PrO-8/9):**\n\n" +
                "- When all train seats are reserved, new bookings are assigned FIFO Waiting List positions (`WL-1`, `WL-2`, etc.) up to a capacity of **100**.\n" +
                "- **Automatic Promotion:** When any confirmed passenger cancels their booking, our background daemon (`WaitingListWorker`) uses `wait()` and `notifyAll()` synchronization locks to instantly promote the highest-priority waiting passenger to **CONFIRMED**!\n" +
                "- Try cancelling any confirmed ticket in the Booking History tab to witness auto-promotion live!",
                "WL_INFO",
                null,
                null,
                Arrays.asList("Trigger Tatkal Rush on DEMO101", "View Booking History", "Senior Citizen Concession")
            );
        }

        // 7B. FASTEST / CHEAPEST TRAIN RECOMMENDATION
        if (msg.contains("cheapest") || msg.contains("lowest fare") || msg.contains("budget train")
                || msg.contains("fastest") || msg.contains("speediest")) {
            boolean wantsFastest = msg.contains("fastest") || msg.contains("speediest");
            Train best = wantsFastest ? trainService.getFastestTrain() : trainService.getCheapestTrain();
            if (best != null) {
                String label = wantsFastest ? "Fastest Service" : "Most Affordable Service";
                String reply = String.format(
                    "🏆 **%s Recommendation: %s | %s**\n\n" +
                    "- **Route:** %s ➔ %s (%s – %s)\n" +
                    "- **Category:** %s %s (Speed Factor: %.2fx)\n" +
                    "- **Base Fare:** ₹%.2f | **Available Seats:** %d / %d",
                    label, best.getNumber(), best.getName(),
                    best.getSource(), best.getDestination(), best.getDepartureTime(), best.getArrivalTime(),
                    best.getTrainType().getBadge(), best.getTrainType().getDisplayName(),
                    best.getTrainType().getSpeedFactor(), best.getBaseFare(),
                    best.getAvailableSeats(), best.getTotalSeats()
                );
                return new ChatResponse(reply, "TRAIN_RECOMMENDATION", "SELECT_TRAIN",
                    "{\"trainNumber\":\"" + best.getNumber() + "\"}",
                    Arrays.asList("Fare on " + best.getNumber(), "Schedule of " + best.getNumber(), "Show all trains"));
            }
        }

        // 7C. BOOKING SUMMARY / RECENT RESERVATIONS
        if (msg.contains("my bookings") || msg.contains("booking summary") || msg.contains("recent bookings") || msg.contains("all bookings")) {
            List<Booking> history = bookingService.getBookingHistory();
            int confirmedCount = bookingService.getBookingCountByStatus(BookingStatus.CONFIRMED);
            int wlCount = bookingService.getBookingCountByStatus(BookingStatus.WAITING_LIST);
            int cancelledCount = bookingService.getBookingCountByStatus(BookingStatus.CANCELLED);

            StringBuilder sb = new StringBuilder();
            sb.append(String.format("📜 **Reservation Summary (%d total):**\n\n", history.size()));
            sb.append(String.format("- ✅ **Confirmed:** %d | ⏳ **Waitlisted:** %d | ❌ **Cancelled:** %d\n\n",
                    confirmedCount, wlCount, cancelledCount));
            if (history.isEmpty()) {
                sb.append("No bookings recorded yet. Search trains to create your first reservation!");
            } else {
                int start = Math.max(0, history.size() - 3);
                for (int i = history.size() - 1; i >= start; i--) {
                    Booking b = history.get(i);
                    sb.append(String.format("- `%s` — **%s** (%s) | %s | ₹%.2f\n",
                            b.getPnr(), b.getTrain().getNumber(), b.getStatusLabel(),
                            b.getPassenger().getName(), b.getFare()));
                }
            }
            return new ChatResponse(sb.toString(), "BOOKING_SUMMARY", null, null,
                Arrays.asList("Check PNR Status", "Show all trains", "Refund policy"));
        }

        // 7D. NETWORK & SYSTEM STATS
        if (msg.contains("network stats") || msg.contains("system stats") || msg.contains("total seats")
                || msg.contains("dashboard stats") || msg.contains("revenue") || msg.contains("refunds issued")) {
            int trainCount = trainService.getTrainCount();
            int totalCapacity = trainService.getTotalSeatCapacityAcrossNetwork();
            int totalAvail = trainService.getTotalAvailableSeatsAcrossNetwork();
            int occupancyPct = trainService.getNetworkOccupancyPercent();
            int confirmed = bookingService.getBookingCountByStatus(BookingStatus.CONFIRMED);
            int waitlisted = bookingService.getBookingCountByStatus(BookingStatus.WAITING_LIST);
            int cancelled = bookingService.getBookingCountByStatus(BookingStatus.CANCELLED);
            double netRevenue = bookingService.getTotalCollectedRevenue();
            double totalRefunds = bookingService.getTotalRefundsIssued();

            String reply = String.format(
                "📈 **Indian Railways Network Telemetry:**\n\n" +
                "- **Active Trains:** %d services\n" +
                "- **Available Berths Across Network:** %d / %d seats (%d%% occupied)\n" +
                "- **Bookings:** %d Confirmed | %d Waitlisted | %d Cancelled\n" +
                "- **Net Collected Fare:** ₹%.2f | **Refunds Issued:** ₹%.2f",
                trainCount, totalAvail, totalCapacity, occupancyPct, confirmed, waitlisted, cancelled, netRevenue, totalRefunds
            );
            return new ChatResponse(reply, "NETWORK_STATS", null, null,
                Arrays.asList("Show available trains", "Show my bookings summary", "Fastest train"));
        }

        // 7E. AVAILABLE TRAINS WITH OPEN SEATS
        if (msg.contains("available trains") || msg.contains("trains with seats")
                || msg.contains("open seats") || msg.contains("trains with availability")) {
            List<Train> available = trainService.getTrainsWithAvailableSeats();
            if (available.isEmpty()) {
                return new ChatResponse(
                    "🔴 All trains are currently waitlisted (`0` confirmed seats left). You can still queue a ticket on FIFO Waiting List or check PNR cancellations!",
                    "AVAILABLE_TRAINS_EMPTY",
                    null,
                    null,
                    Arrays.asList("Show network stats", "Show all trains", "Waiting list auto-promotion")
                );
            }
            StringBuilder sb = new StringBuilder();
            sb.append(String.format("🟢 **Trains with Confirmed Seats Available (%d service%s):**\n\n",
                    available.size(), available.size() == 1 ? "" : "s"));
            for (Train t : available) {
                sb.append(String.format("- **%s | %s** (%s ➔ %s) — **%s seats** (%s) @ ₹%.2f\n",
                        t.getNumber(), t.getName(), t.getSource(), t.getDestination(),
                        t.getSeatRatioLabel(), t.getAvailabilityStatusLabel(), t.getBaseFare()));
            }
            Train first = available.get(0);
            return new ChatResponse(sb.toString(), "AVAILABLE_TRAINS", "SELECT_TRAIN",
                    "{\"trainNumber\":\"" + first.getNumber() + "\"}",
                    Arrays.asList("Book on " + first.getNumber(), "Fare on " + first.getNumber(), "Show network stats"));
        }

        // 7F. FULL / WAITLISTED TRAINS
        if (msg.contains("full trains") || msg.contains("sold out") || msg.contains("waitlisted trains") || msg.contains("no seats left")) {
            List<Train> full = trainService.getFullTrains();
            if (full.isEmpty()) {
                return new ChatResponse(
                    "🟢 **Good news!** No trains are currently sold out — all services still have confirmed seats available.",
                    "FULL_TRAINS_NONE",
                    null,
                    null,
                    Arrays.asList("Show available trains", "Show network stats", "Trigger Tatkal Rush on DEMO101")
                );
            }
            StringBuilder sb = new StringBuilder();
            sb.append(String.format("🔴 **Sold-Out / Waitlisted Trains (%d service%s):**\n\n",
                    full.size(), full.size() == 1 ? "" : "s"));
            for (Train t : full) {
                int wlDepth = bookingService.getWaitingListCountByTrain(t.getNumber());
                sb.append(String.format("- **%s | %s** (%s ➔ %s) — **FULL** (`WL Depth: %d`)\n",
                        t.getNumber(), t.getName(), t.getSource(), t.getDestination(), wlDepth));
            }
            return new ChatResponse(sb.toString(), "FULL_TRAINS_STATUS", null, null,
                    Arrays.asList("Waiting list summary", "Show available trains", "Waiting list auto-promotion"));
        }

        // 7G. SUPERFAST & PREMIUM SERVICES
        if (msg.contains("superfast trains") || msg.contains("premium trains") || msg.contains("high speed trains")) {
            List<Train> superfast = new ArrayList<>();
            for (Train t : trainService.getAllTrains()) {
                if (t.isSuperfastService()) {
                    superfast.add(t);
                }
            }
            if (superfast.isEmpty()) {
                return new ChatResponse(
                    "No high-speed Vande Bharat, Shatabdi, or Rajdhani services are currently loaded in the active grid.",
                    "SUPERFAST_TRAINS_EMPTY",
                    null,
                    null,
                    Arrays.asList("Show all trains", "Show available trains")
                );
            }
            StringBuilder sb = new StringBuilder();
            sb.append(String.format("⚡ **Premium High-Speed Rail Services (%d):**\n\n", superfast.size()));
            for (Train t : superfast) {
                sb.append(String.format("- **%s | %s** (%s) — %s ➔ %s | **%s seats** @ ₹%.2f\n",
                        t.getNumber(), t.getName(), t.getTrainType().getDisplayName(),
                        t.getSource(), t.getDestination(), t.getSeatRatioLabel(), t.getBaseFare()));
            }
            Train firstSf = superfast.get(0);
            return new ChatResponse(sb.toString(), "SUPERFAST_TRAINS", "SELECT_TRAIN",
                    "{\"trainNumber\":\"" + firstSf.getNumber() + "\"}",
                    Arrays.asList("Schedule of " + firstSf.getNumber(), "Compare classes on " + firstSf.getNumber(), "Show available trains"));
        }

        // 7H. LOW AVAILABILITY / FILLING FAST TRAINS
        if (msg.contains("limited seats") || msg.contains("low availability")
                || msg.contains("filling fast") || msg.contains("almost full")) {
            List<Train> low = trainService.getLowAvailabilityTrains();
            if (low.isEmpty()) {
                return new ChatResponse(
                    "🟢 **Plenty of Availability:** No trains are currently below 20% remaining seats.",
                    "LOW_AVAILABILITY_NONE",
                    null,
                    null,
                    Arrays.asList("Show available trains", "Show network stats", "Trigger Tatkal Rush on DEMO101")
                );
            }
            StringBuilder sb = new StringBuilder();
            sb.append(String.format("🟠 **Trains Filling Fast (<=20%% Seats Left — %d service%s):**\n\n",
                    low.size(), low.size() == 1 ? "" : "s"));
            for (Train t : low) {
                sb.append(String.format("- **%s | %s** (%s ➔ %s) — **%s seats** (%d%% occupied)\n",
                        t.getNumber(), t.getName(), t.getSource(), t.getDestination(),
                        t.getSeatRatioLabel(), t.getOccupancyPercent()));
            }
            Train firstLow = low.get(0);
            return new ChatResponse(sb.toString(), "LOW_AVAILABILITY_TRAINS", "SELECT_TRAIN",
                    "{\"trainNumber\":\"" + firstLow.getNumber() + "\"}",
                    Arrays.asList("Book on " + firstLow.getNumber(), "Schedule of " + firstLow.getNumber(), "Show full trains"));
        }

        // 8. LIST ALL TRAINS
        if (msg.contains("all trains") || msg.contains("list trains") || msg.contains("show trains") || msg.contains("schedule")) {
            List<Train> trains = trainService.getAllTrains();
            StringBuilder sb = new StringBuilder("🚆 **Indian Railways Grid Schedule:**\n\n");
            for (Train t : trains) {
                sb.append(String.format("- **%s | %s**: %s ➔ %s (%s to %s) | **%d seats** @ ₹%.2f\n",
                    t.getNumber(), t.getName(), t.getSource(), t.getDestination(),
                    t.getDepartureTime(), t.getArrivalTime(), t.getAvailableSeats(), t.getBaseFare()));
            }
            return new ChatResponse(sb.toString(), "ALL_TRAINS", null, null,
                Arrays.asList("Bengaluru to Chennai trains", "⚡ Tatkal Rush on DEMO101", "Senior Citizen Discount"));
        }

        // 9. CAPABILITIES / HELP GUIDE
        if (msg.contains("help") || msg.contains("what can you do") || msg.contains("commands")
                || msg.equals("menu") || msg.contains("features")) {
            return new ChatResponse(
                "🧭 **Ask DISHA 2.0 Command & Capabilities Guide:**\n\n" +
                "- **Train & Corridor Search:** *\"Bengaluru to Chennai trains\"*, *\"Corridor between SBC and KPD\"*, *\"Show available trains\"*\n" +
                "- **Live Running & Schedules:** *\"Schedule of DEMO101\"*, *\"Live status of VB20607\"*, *\"How long does VB20607 take\"*\n" +
                "- **Fares, Quotas & Coaches:** *\"Compare classes on DEMO101\"*, *\"Coach layout for 3A\"*, *\"Divyangjan concession\"*\n" +
                "- **PNR & Telemetry:** *\"Latest booking\"*, *\"Refund for PNR-1001\"*, *\"Network stats\"*, *\"Trigger Tatkal Rush on DEMO101\"*",
                "DISHA_HELP",
                null,
                null,
                Arrays.asList("Show available trains", "Compare classes on DEMO101", "Show network stats", "Latest booking")
            );
        }

        // DEFAULT FALLBACK
        return new ChatResponse(
            "I'm here to help with your train journey! You can search for trains (e.g. *\"Trains from Bengaluru to Chennai\"*), check seat availability (e.g. *\"Availability on DEMO101\"*), look up a PNR (e.g. *\"PNR-1001\"*), or test our concurrent AI Swarm with *\"Start Tatkal Rush\"*.",
            "UNKNOWN",
            null,
            null,
            Arrays.asList("Bengaluru to Chennai trains", "Check PNR-1001", "Start Tatkal Rush", "Senior Citizen Discount")
        );
    }

    private Train findMentionedTrain(String msg) {
        for (Train t : trainService.getAllTrains()) {
            if (msg.contains(t.getNumber().toLowerCase()) || msg.contains(t.getName().toLowerCase())) {
                return t;
            }
        }
        return null;
    }

    private TicketClass extractMentionedTicketClass(String msg) {
        for (TicketClass tc : TicketClass.values()) {
            if (msg.matches(".*\\b" + tc.getShortCode().toLowerCase() + "\\b.*")) {
                return tc;
            }
        }
        if (msg.contains("first ac")) return TicketClass.FIRST_AC;
        if (msg.contains("second ac")) return TicketClass.SECOND_AC;
        if (msg.contains("third economy")) return TicketClass.THIRD_ECONOMY;
        if (msg.contains("executive chair")) return TicketClass.EXECUTIVE_CHAIR_CAR;
        if (msg.contains("chair car")) return TicketClass.CHAIR_CAR;
        if (msg.contains("sleeper")) return TicketClass.SLEEPER;
        return null;
    }

    private String extractStationQuery(String msg) {
        Pattern p = Pattern.compile("(?:stopping at|stops at|halts? at|via)\\s+([a-zA-Z0-9 ]{2,25})");
        Matcher m = p.matcher(msg);
        if (m.find()) {
            return m.group(1).trim();
        }
        Pattern codePattern = Pattern.compile("\\b(kpd|bwt|ajj|mya|nlr|bza|kjm|kgi|katpadi|bangarapet|arakkonam|mandya|nellore|vijayawada|warangal|krishnarajapuram|kengeri)\\b");
        Matcher cm = codePattern.matcher(msg);
        if (cm.find()) {
            return cm.group(1).trim();
        }
        return null;
    }

    private String normalizeCity(String c) {
        if (c.equals("bangalore") || c.equals("bengaluru")) return "Bengaluru";
        if (c.equals("mysore") || c.equals("mysuru")) return "Mysuru";
        if (c.equals("chennai")) return "Chennai";
        if (c.equals("hyderabad")) return "Hyderabad";
        if (c.equals("delhi")) return "New Delhi";
        if (c.equals("mumbai")) return "Mumbai";
        return c.substring(0, 1).toUpperCase() + c.substring(1);
    }
}
