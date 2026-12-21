package railway.web.util;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import railway.model.AllocatedSeat;
import railway.model.BerthType;
import railway.model.Booking;
import railway.model.BookingStatus;
import railway.model.CoachLayout;
import railway.model.DivyangPassenger;
import railway.model.Quota;
import railway.model.SeniorPassenger;
import railway.model.StationStop;
import railway.model.TicketClass;
import railway.model.Train;
import railway.model.TrainSchedule;
import railway.service.BookingService;
import railway.service.CancellationPolicy;
import railway.service.FareCalculatorService;
import railway.service.TrainService;

/**
 * Lightweight JSON serializer/deserializer with zero external dependencies.
 * Updated to support Waiting List ranks (CO-4 & Project Spec).
 */
public class JsonUtil {

    /**
     * Serializes a Train instance with type metadata and live occupancy percentage.
     */
    public static String toJson(Train t) {
        if (t == null) return "null";
        String typeName = t.getTrainType() != null ? t.getTrainType().name() : "MAIL_EXPRESS";
        String typeBadge = t.getTrainType() != null ? t.getTrainType().getBadge() : "🚆";
        String typeDisplay = t.getTrainType() != null ? t.getTrainType().getDisplayName() : "Mail / Express";

        return String.format(Locale.ROOT,
                "{\"number\":\"%s\",\"name\":\"%s\",\"source\":\"%s\",\"destination\":\"%s\"," +
                "\"departureTime\":\"%s\",\"arrivalTime\":\"%s\",\"totalSeats\":%d,\"availableSeats\":%d,\"occupancyPercent\":%d,\"baseFare\":%.2f," +
                "\"trainType\":\"%s\",\"trainTypeBadge\":\"%s\",\"trainTypeDisplay\":\"%s\"}",
                escape(t.getNumber()),
                escape(t.getName()),
                escape(t.getSource()),
                escape(t.getDestination()),
                escape(t.getDepartureTime()),
                escape(t.getArrivalTime()),
                t.getTotalSeats(),
                t.getAvailableSeats(),
                t.getOccupancyPercent(),
                t.getBaseFare(),
                escape(typeName),
                escape(typeBadge),
                escape(typeDisplay)
        );
    }

    /**
     * Serializes a list of trains into a JSON array, skipping null entries.
     */
    public static String trainsToJson(List<Train> trains) {
        if (trains == null || trains.isEmpty()) {
            return "[]";
        }
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        for (Train t : trains) {
            if (t == null) continue;
            if (!first) sb.append(",");
            sb.append(toJson(t));
            first = false;
        }
        sb.append("]");
        return sb.toString();
    }

    public static String toJson(StationStop stop) {
        if (stop == null) return "null";
        return String.format(Locale.ROOT,
                "{\"stopNumber\":%d,\"stationCode\":\"%s\",\"stationName\":\"%s\",\"arrivalTime\":\"%s\"," +
                "\"departureTime\":\"%s\",\"haltMinutes\":%d,\"distanceKm\":%d,\"dayNumber\":%d}",
                stop.getStopNumber(),
                escape(stop.getStationCode()),
                escape(stop.getStationName()),
                escape(stop.getArrivalTime()),
                escape(stop.getDepartureTime()),
                stop.getHaltMinutes(),
                stop.getDistanceKm(),
                stop.getDayNumber()
        );
    }

    /**
     * Serializes a list of station stops into a JSON array, skipping null entries.
     */
    public static String toStationStopsJson(List<StationStop> stops) {
        if (stops == null || stops.isEmpty()) {
            return "[]";
        }
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        for (StationStop stop : stops) {
            if (stop == null) continue;
            if (!first) sb.append(",");
            sb.append(toJson(stop));
            first = false;
        }
        sb.append("]");
        return sb.toString();
    }

    /**
     * Serializes a list of plain strings into a JSON array, escaping each element safely.
     */
    public static String stringsToJson(List<String> items) {
        if (items == null || items.isEmpty()) {
            return "[]";
        }
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        for (String item : items) {
            if (item == null) continue;
            if (!first) sb.append(",");
            sb.append("\"").append(escape(item)).append("\"");
            first = false;
        }
        sb.append("]");
        return sb.toString();
    }

    public static String toJson(TrainSchedule s) {
        if (s == null) return "null";
        return String.format(Locale.ROOT,
                "{\"trainNumber\":\"%s\",\"trainName\":\"%s\",\"totalDistanceKm\":%d,\"stopCount\":%d,\"totalHaltMinutes\":%d,\"journeyDays\":%d,\"stops\":%s}",
                escape(s.getTrainNumber()),
                escape(s.getTrainName()),
                s.getTotalDistanceKm(),
                s.getStopCount(),
                s.getTotalHaltMinutes(),
                s.getJourneyDays(),
                toStationStopsJson(s.getStops())
        );
    }

    /**
     * Serializes a valid station-to-station segment of a {@link TrainSchedule}, returning
     * {@code null} if the schedule is null or the {@code from -> to} segment is invalid or reversed.
     */
    public static String toScheduleSegmentJson(TrainSchedule s, String from, String to) {
        if (s == null) return null;
        int distanceKm = s.getDistanceBetween(from, to);
        List<StationStop> segmentStops = s.getStopsBetween(from, to);
        if (distanceKm < 0 || segmentStops.isEmpty()) {
            return null;
        }
        String fromCode = segmentStops.get(0).getStationCode();
        String toCode = segmentStops.get(segmentStops.size() - 1).getStationCode();
        return String.format(Locale.ROOT,
                "{\"trainNumber\":\"%s\",\"from\":\"%s\",\"to\":\"%s\",\"distanceKm\":%d,\"stopCount\":%d,\"stops\":%s}",
                escape(s.getTrainNumber()),
                escape(fromCode),
                escape(toCode),
                distanceKm,
                segmentStops.size(),
                toStationStopsJson(segmentStops)
        );
    }

    /**
     * Serializes a train's live running status including resolved {@code currentStop} and {@code nextStop}.
     */
    public static String toLiveStatusJson(TrainSchedule s, int progress) {
        if (s == null) return "null";
        int clamped = Math.max(0, Math.min(100, progress));
        StationStop currentStop = s.getStopAtProgress(clamped);
        StationStop nextStop = s.getNextStopAfter(clamped);
        int coveredKm = s.getDistanceCoveredAtProgress(clamped);
        int remainingKm = s.getRemainingDistanceKm(clamped);
        return String.format(Locale.ROOT,
                "{\"trainNumber\":\"%s\",\"trainName\":\"%s\",\"totalDistanceKm\":%d," +
                "\"coveredDistanceKm\":%d,\"remainingDistanceKm\":%d,\"stopCount\":%d," +
                "\"totalHaltMinutes\":%d,\"journeyDays\":%d," +
                "\"status\":\"%s\",\"progress\":%d,\"currentStop\":%s,\"nextStop\":%s}",
                escape(s.getTrainNumber()),
                escape(s.getTrainName()),
                s.getTotalDistanceKm(),
                coveredKm,
                remainingKm,
                s.getStopCount(),
                s.getTotalHaltMinutes(),
                s.getJourneyDays(),
                escape(s.getLiveRunningStatus(clamped)),
                clamped,
                toJson(currentStop),
                toJson(nextStop)
        );
    }

    public static String toJson(Booking b) {
        if (b == null) return "null";
        boolean isSenior = b.getPassenger() instanceof SeniorPassenger;
        boolean isDivyang = b.getPassenger() instanceof DivyangPassenger;
        String cardNo = isDivyang ? ((DivyangPassenger) b.getPassenger()).getDisabilityCardNumber() : "";
        String statusLabel = b.getStatusLabel();
        String seatsAllocated = b.getAllocatedSeatsSummary();
        String trainType = b.getTrain().getTrainType() != null ? b.getTrain().getTrainType().name() : "MAIL_EXPRESS";

        return String.format(Locale.ROOT,
                "{\"pnr\":\"%s\",\"status\":\"%s\",\"statusLabel\":\"%s\",\"isActive\":%b,\"waitingListNumber\":%d,\"quota\":\"%s\",\"isTatkal\":%b," +
                "\"fare\":%.2f,\"refundAmount\":%.2f,\"cancellationFee\":%.2f,\"allocatedSeats\":\"%s\",\"seatCount\":%d," +
                "\"ticketClass\":\"%s\",\"classDisplayName\":\"%s\",\"concessionSummary\":\"%s\",\"bookingTime\":\"%s\"," +
                "\"passenger\":{\"name\":\"%s\",\"age\":%d,\"category\":\"%s\",\"isSenior\":%b,\"isDivyang\":%b,\"disabilityCardNumber\":\"%s\"}," +
                "\"train\":{\"number\":\"%s\",\"name\":\"%s\",\"source\":\"%s\",\"destination\":\"%s\"," +
                "\"departureTime\":\"%s\",\"arrivalTime\":\"%s\",\"availableSeats\":%d,\"trainType\":\"%s\"}}",
                escape(b.getPnr()),
                escape(b.getStatus().name()),
                escape(statusLabel),
                b.isActive(),
                b.getWaitingListNumber(),
                escape(b.getQuota()),
                b.isTatkal(),
                b.getFare(),
                b.getRefundAmount(),
                b.getCancellationFee(),
                escape(seatsAllocated),
                b.getSeatCount(),
                escape(b.getTicketClass().name()),
                escape(b.getTicketClass().getDisplayName()),
                escape(b.getConcessionSummary()),
                escape(b.getFormattedBookingTime()),
                escape(b.getPassenger().getName()),
                b.getPassenger().getAge(),
                escape(b.getPassenger().getCategory()),
                isSenior,
                isDivyang,
                escape(cardNo),
                escape(b.getTrain().getNumber()),
                escape(b.getTrain().getName()),
                escape(b.getTrain().getSource()),
                escape(b.getTrain().getDestination()),
                escape(b.getTrain().getDepartureTime()),
                escape(b.getTrain().getArrivalTime()),
                b.getTrain().getAvailableSeats(),
                escape(trainType)
        );
    }

    /**
     * Serializes a list of bookings into a JSON array, skipping null entries.
     */
    public static String bookingsToJson(List<Booking> bookings) {
        if (bookings == null || bookings.isEmpty()) {
            return "[]";
        }
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        for (Booking b : bookings) {
            if (b == null) continue;
            if (!first) sb.append(",");
            sb.append(toJson(b));
            first = false;
        }
        sb.append("]");
        return sb.toString();
    }

    public static String toJson(FareCalculatorService.FareBreakdown fb) {
        if (fb == null) return "null";
        return String.format(Locale.ROOT,
                "{\"baseFare\":%.2f,\"classMultiplier\":%.2f,\"quotaSurcharge\":%.2f," +
                "\"concessionDiscount\":%.2f,\"cateringCharge\":%.2f,\"gstAmount\":%.2f,\"totalFare\":%.2f}",
                fb.getBaseFare(),
                fb.getClassMultiplier(),
                fb.getQuotaSurcharge(),
                fb.getConcessionDiscount(),
                fb.getCateringCharge(),
                fb.getGstAmount(),
                fb.getTotalFare()
        );
    }

    /**
     * Serializes an all-class fare matrix for a train into a structured JSON object.
     */
    public static String toFareMatrixJson(Train train, Map<TicketClass, FareCalculatorService.FareBreakdown> matrix) {
        if (train == null) return "null";
        StringBuilder classesJson = new StringBuilder("[");
        if (matrix != null && !matrix.isEmpty()) {
            boolean first = true;
            for (Map.Entry<TicketClass, FareCalculatorService.FareBreakdown> entry : matrix.entrySet()) {
                TicketClass tc = entry.getKey();
                FareCalculatorService.FareBreakdown fb = entry.getValue();
                if (tc == null || fb == null) continue;
                if (!first) classesJson.append(",");
                classesJson.append(String.format(Locale.ROOT,
                        "{\"ticketClass\":\"%s\",\"shortCode\":\"%s\",\"displayName\":\"%s\",\"acClass\":%b,\"breakdown\":%s}",
                        escape(tc.name()),
                        escape(tc.getShortCode()),
                        escape(tc.getDisplayName()),
                        tc.isAcClass(),
                        toJson(fb)));
                first = false;
            }
        }
        classesJson.append("]");
        return String.format(Locale.ROOT,
                "{\"trainNumber\":\"%s\",\"trainName\":\"%s\",\"classes\":%s}",
                escape(train.getNumber()),
                escape(train.getName()),
                classesJson.toString());
    }

    /**
     * Serializes a lightweight {@link CoachLayout} summary including berth-type availability counts.
     */
    public static String toCoachSummaryJson(CoachLayout layout) {
        if (layout == null) return "null";
        TicketClass tc = layout.getTicketClass();
        String berthJson = String.format(Locale.ROOT,
                "{\"LB\":%d,\"MB\":%d,\"UB\":%d,\"SL\":%d,\"SU\":%d,\"WS\":%d,\"MS\":%d,\"AS\":%d}",
                layout.getAvailableCountByBerthType(BerthType.LOWER),
                layout.getAvailableCountByBerthType(BerthType.MIDDLE),
                layout.getAvailableCountByBerthType(BerthType.UPPER),
                layout.getAvailableCountByBerthType(BerthType.SIDE_LOWER),
                layout.getAvailableCountByBerthType(BerthType.SIDE_UPPER),
                layout.getAvailableCountByBerthType(BerthType.WINDOW),
                layout.getAvailableCountByBerthType(BerthType.MIDDLE_SEAT),
                layout.getAvailableCountByBerthType(BerthType.AISLE));
        return String.format(Locale.ROOT,
                "{\"coachId\":\"%s\",\"ticketClass\":\"%s\",\"shortCode\":\"%s\",\"displayName\":\"%s\"," +
                "\"rakeType\":\"%s\",\"totalSeats\":%d,\"availableSeats\":%d,\"bookedSeats\":%d," +
                "\"occupancyPercent\":%d,\"full\":%b,\"layoutDescription\":\"%s\",\"availableByBerth\":%s}",
                escape(layout.getCoachId()),
                escape(tc.name()),
                escape(tc.getShortCode()),
                escape(tc.getDisplayName()),
                escape(layout.getRakeType()),
                layout.getTotalSeats(),
                layout.getAvailableSeats(),
                layout.getBookedSeats(),
                layout.getOccupancyPercent(),
                layout.isFull(),
                escape(layout.getLayoutDescription()),
                berthJson);
    }

    public static String toJson(CancellationPolicy.RefundResult rr) {
        if (rr == null) return "null";
        return String.format(Locale.ROOT,
                "{\"originalFare\":%.2f,\"cancellationFee\":%.2f,\"refundAmount\":%.2f,\"refundPercent\":%.2f,\"refundable\":%b,\"ruleApplied\":\"%s\"}",
                rr.getOriginalFare(),
                rr.getCancellationFee(),
                rr.getRefundAmount(),
                rr.getRefundPercentage(),
                rr.isRefundable(),
                escape(rr.getRuleApplied())
        );
    }

    /**
     * Serializes an {@link AllocatedSeat} into a structured JSON object.
     */
    public static String toJson(AllocatedSeat seat) {
        if (seat == null) return "null";
        BerthType bt = seat.getBerthType();
        return String.format(Locale.ROOT,
                "{\"coach\":\"%s\",\"seatNumber\":%d,\"berthCode\":\"%s\",\"berthName\":\"%s\",\"compact\":\"%s\",\"formatted\":\"%s\"}",
                escape(seat.getCoach()),
                seat.getSeatNumber(),
                escape(bt != null ? bt.getCode() : ""),
                escape(bt != null ? bt.getDisplayName() : ""),
                escape(seat.toCompactCode()),
                escape(seat.getFormatted())
        );
    }

    /**
     * Serializes a list of {@link AllocatedSeat} instances into a JSON array, skipping null entries.
     */
    public static String allocatedSeatsToJson(List<AllocatedSeat> seats) {
        if (seats == null || seats.isEmpty()) {
            return "[]";
        }
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        for (AllocatedSeat seat : seats) {
            if (seat == null) continue;
            if (!first) sb.append(",");
            sb.append(toJson(seat));
            first = false;
        }
        sb.append("]");
        return sb.toString();
    }

    /**
     * Serializes aggregate reservation and revenue telemetry for {@code /api/bookings/stats}.
     */
    public static String toBookingStatsJson(BookingService bookingService) {
        if (bookingService == null) return "null";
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
        String latestPnr = latest != null ? escape(latest.getPnr()) : "";
        double netRevenue = bookingService.getTotalCollectedRevenue();
        double totalRefunds = bookingService.getTotalRefundsIssued();
        return String.format(Locale.ROOT,
                "{\"total\":%d,\"confirmed\":%d,\"waitingList\":%d,\"cancelled\":%d,\"active\":%d,"
                + "\"tatkalCount\":%d,\"seniorCount\":%d,\"divyangCount\":%d,\"latestPnr\":\"%s\",\"netRevenue\":%.2f,\"totalRefunds\":%.2f}",
                total, confirmed, wl, cancelled, active,
                tatkalCount, seniorCount, divyangCount, latestPnr, netRevenue, totalRefunds);
    }

    /**
     * Serializes aggregate train network capacity and timetable metrics for {@link TrainService}.
     */
    public static String toTrainNetworkStatsJson(TrainService trainService) {
        if (trainService == null) return "null";
        return String.format(Locale.ROOT,
                "{\"trainCount\":%d,\"scheduleCount\":%d,\"totalCapacity\":%d,\"totalAvailable\":%d,\"totalBooked\":%d,"
                + "\"occupancyPercent\":%d,\"averageBaseFare\":%.2f,\"averageScheduleDistanceKm\":%.2f}",
                trainService.getTrainCount(),
                trainService.getScheduleCount(),
                trainService.getTotalSeatCapacityAcrossNetwork(),
                trainService.getTotalAvailableSeatsAcrossNetwork(),
                trainService.getTotalBookedSeatsAcrossNetwork(),
                trainService.getNetworkOccupancyPercent(),
                trainService.getAverageBaseFare(),
                trainService.getAverageScheduleDistanceKm());
    }

    /**
     * Serializes a compact single-object summary for a {@link Booking} (PNR, status, train, quota, fare).
     */
    public static String toBookingSummaryJson(Booking b) {
        if (b == null) return "null";
        return String.format(Locale.ROOT,
                "{\"pnr\":\"%s\",\"status\":\"%s\",\"statusLabel\":\"%s\",\"trainNumber\":\"%s\",\"quota\":\"%s\",\"seatCount\":%d,\"fare\":%.2f}",
                escape(b.getPnr()),
                escape(b.getStatus().name()),
                escape(b.getStatusLabel()),
                escape(b.getTrain().getNumber()),
                escape(b.getQuota()),
                b.getSeatCount(),
                b.getFare());
    }

    public static String toApiResponseJson(boolean success, String message, String dataJson) {
        return String.format("{\"success\":%b,\"message\":\"%s\",\"data\":%s}",
                success, escape(message), (dataJson != null ? dataJson : "null"));
    }

    public static String extractJsonString(String json, String key) {
        if (json == null || key == null) return null;
        String pattern = "\"" + java.util.regex.Pattern.quote(key) + "\"\\s*:\\s*\"([^\"]*)\"";
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(pattern).matcher(json);
        if (m.find()) {
            return m.group(1).trim();
        }
        return null;
    }

    /**
     * Extracts a 64-bit integer field from a flat or nested JSON payload, returning {@code defaultValue} if absent or invalid.
     */
    public static long extractJsonLong(String json, String key, long defaultValue) {
        if (json == null || key == null) return defaultValue;
        String pattern = "\"" + java.util.regex.Pattern.quote(key) + "\"\\s*:\\s*(-?[0-9]+)";
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(pattern).matcher(json);
        if (m.find()) {
            try {
                return Long.parseLong(m.group(1).trim());
            } catch (NumberFormatException ignored) {}
        }
        return defaultValue;
    }

    public static int extractJsonInt(String json, String key, int defaultValue) {
        if (json == null || key == null) return defaultValue;
        String pattern = "\"" + java.util.regex.Pattern.quote(key) + "\"\\s*:\\s*(-?[0-9]+)";
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(pattern).matcher(json);
        if (m.find()) {
            try {
                return Integer.parseInt(m.group(1).trim());
            } catch (NumberFormatException ignored) {}
        }
        return defaultValue;
    }

    public static double extractJsonDouble(String json, String key, double defaultValue) {
        if (json == null || key == null) return defaultValue;
        String pattern = "\"" + java.util.regex.Pattern.quote(key) + "\"\\s*:\\s*(-?[0-9]+(?:\\.[0-9]+)?)";
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(pattern).matcher(json);
        if (m.find()) {
            try {
                return Double.parseDouble(m.group(1).trim());
            } catch (NumberFormatException ignored) {}
        }
        return defaultValue;
    }

    public static boolean extractJsonBool(String json, String key, boolean defaultValue) {
        if (json == null || key == null) return defaultValue;
        String pattern = "\"" + java.util.regex.Pattern.quote(key) + "\"\\s*:\\s*(true|false)";
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(pattern).matcher(json);
        if (m.find()) {
            return Boolean.parseBoolean(m.group(1).trim());
        }
        return defaultValue;
    }

    public static String escape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }
}
