package railway.web.spring;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import railway.exception.RailwayException;
import railway.model.BerthType;
import railway.model.Booking;
import railway.model.CoachLayout;
import railway.model.Quota;
import railway.model.StationStop;
import railway.model.TicketClass;
import railway.model.Train;
import railway.model.TrainSchedule;
import railway.model.TrainType;
import railway.service.BookingService;
import railway.service.FareCalculatorService;
import railway.service.TrainService;
import railway.web.dto.ApiResponse;

/**
 * Spring Boot REST Controller for Train searches and seat availability.
 */
@RestController
@RequestMapping("/api/trains")
@CrossOrigin(origins = "*")
public class TrainApiController {

    private final TrainService trainService;
    private final BookingService bookingService;

    public TrainApiController(TrainService trainService, BookingService bookingService) {
        this.trainService = trainService;
        this.bookingService = bookingService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<Train>>> getAllTrains(
            @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "false") boolean availableOnly) {
        if (type != null && !type.trim().isEmpty() && !"ALL".equalsIgnoreCase(type.trim())) {
            TrainType trainType = TrainType.fromString(type);
            if (trainType != null) {
                List<Train> filtered = trainService.getTrainsByType(trainType, availableOnly);
                return ResponseEntity.ok(ApiResponse.ok(trainType.getDisplayName() + " trains", filtered));
            }
            return ResponseEntity.badRequest().body(ApiResponse.error("Invalid train type: " + type));
        }
        List<Train> trains = trainService.getTrainsByType(null, availableOnly);
        return ResponseEntity.ok(ApiResponse.ok("All demo trains", trains));
    }

    @GetMapping("/search")
    public ResponseEntity<ApiResponse<List<Train>>> searchTrains(
            @RequestParam String source,
            @RequestParam String destination) {
        try {
            List<Train> results = trainService.searchTrains(source, destination);
            return ResponseEntity.ok(ApiResponse.ok("Found " + results.size() + " train(s)", results));
        } catch (RailwayException ex) {
            return ResponseEntity.badRequest().body(ApiResponse.error(ex.getMessage()));
        }
    }

    @GetMapping("/{number}")
    public ResponseEntity<ApiResponse<Train>> getTrainByNumber(@PathVariable String number) {
        Train train = trainService.getTrainByNumber(number);
        if (train != null) {
            return ResponseEntity.ok(ApiResponse.ok("Train details", train));
        }
        return ResponseEntity.status(404).body(ApiResponse.error("Train not found: " + number));
    }

    @GetMapping("/{number}/schedule")
    public ResponseEntity<ApiResponse<TrainSchedule>> getTrainSchedule(@PathVariable String number) {
        TrainSchedule schedule = trainService.getTrainSchedule(number);
        if (schedule != null) {
            return ResponseEntity.ok(ApiResponse.ok("Schedule for " + number, schedule));
        }
        return ResponseEntity.status(404).body(ApiResponse.error("No schedule found for " + number));
    }

    @GetMapping("/station")
    public ResponseEntity<ApiResponse<List<Train>>> searchByStation(@RequestParam String q) {
        List<Train> matches = trainService.searchTrainsByStation(q);
        return ResponseEntity.ok(ApiResponse.ok("Found " + matches.size() + " train(s)", matches));
    }

    @GetMapping("/fare")
    public ResponseEntity<ApiResponse<FareCalculatorService.FareBreakdown>> estimateFare(
            @RequestParam String trainNumber,
            @RequestParam(defaultValue = "GENERAL") String ticketClass,
            @RequestParam(defaultValue = "GENERAL") String quota,
            @RequestParam(defaultValue = "30") int age,
            @RequestParam(defaultValue = "1") int seats,
            @RequestParam(required = false) String disabilityCard) {
        TicketClass tc = TicketClass.fromString(ticketClass);
        if (tc == null) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Invalid ticketClass: " + ticketClass));
        }
        try {
            FareCalculatorService.FareBreakdown breakdown = bookingService.estimateFare(
                    trainNumber, age, tc, Quota.fromString(quota), seats, disabilityCard);
            return ResponseEntity.ok(ApiResponse.ok("Fare estimate", breakdown));
        } catch (RailwayException ex) {
            return ResponseEntity.status(404).body(ApiResponse.error(ex.getMessage()));
        }
    }

    @GetMapping("/{number}/live")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getLiveStatus(
            @PathVariable String number,
            @RequestParam(defaultValue = "45") int progress) {
        TrainSchedule schedule = trainService.getTrainSchedule(number);
        if (schedule == null) {
            return ResponseEntity.status(404).body(ApiResponse.error("No schedule found for " + number));
        }
        int clamped = Math.max(0, Math.min(100, progress));
        StationStop currentStop = schedule.getStopAtProgress(clamped);
        StationStop nextStop = schedule.getNextStopAfter(clamped);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("trainNumber", schedule.getTrainNumber());
        payload.put("trainName", schedule.getTrainName());
        payload.put("totalDistanceKm", schedule.getTotalDistanceKm());
        payload.put("coveredDistanceKm", schedule.getDistanceCoveredAtProgress(clamped));
        payload.put("remainingDistanceKm", schedule.getRemainingDistanceKm(clamped));
        payload.put("stopCount", schedule.getStopCount());
        payload.put("totalHaltMinutes", schedule.getTotalHaltMinutes());
        payload.put("journeyDays", schedule.getJourneyDays());
        payload.put("status", schedule.getLiveRunningStatus(clamped));
        payload.put("progress", clamped);
        payload.put("currentStop", currentStop);
        payload.put("nextStop", nextStop);
        return ResponseEntity.ok(ApiResponse.ok("Live status", payload));
    }

    @GetMapping("/{number}/segment")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getScheduleSegment(
            @PathVariable String number,
            @RequestParam String from,
            @RequestParam String to) {
        TrainSchedule schedule = trainService.getTrainSchedule(number);
        if (schedule == null) {
            return ResponseEntity.status(404).body(ApiResponse.error("No schedule found for " + number));
        }
        int distanceKm = schedule.getDistanceBetween(from, to);
        List<StationStop> segmentStops = schedule.getStopsBetween(from, to);
        if (distanceKm < 0 || segmentStops.isEmpty()) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Invalid or reversed station segment: " + from + " -> " + to));
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("trainNumber", schedule.getTrainNumber());
        payload.put("from", segmentStops.get(0).getStationCode());
        payload.put("to", segmentStops.get(segmentStops.size() - 1).getStationCode());
        payload.put("distanceKm", distanceKm);
        payload.put("stopCount", segmentStops.size());
        payload.put("stops", segmentStops);
        return ResponseEntity.ok(ApiResponse.ok("Schedule segment", payload));
    }

    @GetMapping("/{number}/waiting-list")
    public ResponseEntity<ApiResponse<List<Booking>>> getWaitingList(@PathVariable String number) {
        return ResponseEntity.ok(ApiResponse.ok("Waiting list for " + number, bookingService.getWaitingList(number)));
    }

    @GetMapping("/{number}/fare-matrix")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getFareMatrix(
            @PathVariable String number,
            @RequestParam(defaultValue = "GENERAL") String quota,
            @RequestParam(defaultValue = "30") int age,
            @RequestParam(defaultValue = "1") int seats,
            @RequestParam(required = false) String disabilityCard) {
        if (age <= 0 || age > 120 || seats <= 0) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Age must be 1-120 and seats must be positive."));
        }
        Train train = trainService.getTrainByNumber(number);
        if (train == null) {
            return ResponseEntity.status(404).body(ApiResponse.error("Train not found: " + number));
        }
        try {
            Map<TicketClass, FareCalculatorService.FareBreakdown> matrix =
                    bookingService.estimateFareMatrix(number, age, Quota.fromString(quota), seats, disabilityCard);
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("trainNumber", train.getNumber());
            payload.put("trainName", train.getName());
            payload.put("matrix", matrix);
            return ResponseEntity.ok(ApiResponse.ok("Fare matrix", payload));
        } catch (RailwayException ex) {
            return ResponseEntity.badRequest().body(ApiResponse.error(ex.getMessage()));
        }
    }

    @GetMapping("/{number}/coach-preview")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getCoachPreview(
            @PathVariable String number,
            @RequestParam(required = false) String ticketClass,
            @RequestParam(required = false) String coachId) {
        Train train = trainService.getTrainByNumber(number);
        if (train == null) {
            return ResponseEntity.status(404).body(ApiResponse.error("Train not found: " + number));
        }
        TicketClass tc = train.getTrainType().isChairCarService() ? TicketClass.CHAIR_CAR : TicketClass.AC;
        if (ticketClass != null && !ticketClass.trim().isEmpty()) {
            TicketClass parsed = TicketClass.fromString(ticketClass);
            if (parsed == null) {
                return ResponseEntity.badRequest().body(ApiResponse.error("Invalid ticketClass: " + ticketClass));
            }
            tc = parsed;
        }
        CoachLayout layout = CoachLayout.buildForClass(coachId, tc, train.getOccupancyPercent() / 100.0);
        Map<String, Integer> availableByBerth = new LinkedHashMap<>();
        availableByBerth.put("LB", layout.getAvailableCountByBerthType(BerthType.LOWER));
        availableByBerth.put("MB", layout.getAvailableCountByBerthType(BerthType.MIDDLE));
        availableByBerth.put("UB", layout.getAvailableCountByBerthType(BerthType.UPPER));
        availableByBerth.put("SL", layout.getAvailableCountByBerthType(BerthType.SIDE_LOWER));
        availableByBerth.put("SU", layout.getAvailableCountByBerthType(BerthType.SIDE_UPPER));
        availableByBerth.put("WS", layout.getAvailableCountByBerthType(BerthType.WINDOW));
        availableByBerth.put("MS", layout.getAvailableCountByBerthType(BerthType.MIDDLE_SEAT));
        availableByBerth.put("AS", layout.getAvailableCountByBerthType(BerthType.AISLE));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("coachId", layout.getCoachId());
        payload.put("ticketClass", tc.name());
        payload.put("shortCode", tc.getShortCode());
        payload.put("displayName", tc.getDisplayName());
        payload.put("rakeType", layout.getRakeType());
        payload.put("totalSeats", layout.getTotalSeats());
        payload.put("availableSeats", layout.getAvailableSeats());
        payload.put("bookedSeats", layout.getBookedSeats());
        payload.put("occupancyPercent", layout.getOccupancyPercent());
        payload.put("full", layout.isFull());
        payload.put("layoutDescription", layout.getLayoutDescription());
        payload.put("availableByBerth", availableByBerth);
        return ResponseEntity.ok(ApiResponse.ok("Coach preview", payload));
    }
}
