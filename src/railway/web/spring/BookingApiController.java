package railway.web.spring;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import railway.exception.BookingNotFoundException;
import railway.exception.RailwayException;
import railway.model.Booking;
import railway.model.BookingStatus;
import railway.model.Quota;
import railway.service.BookingService;
import railway.service.CancellationPolicy;
import railway.service.DemoPaymentService;
import railway.web.dto.ApiResponse;
import railway.web.dto.BookingRequest;

/**
 * Spring Boot REST Controller for reservations, PNR inquiries, and cancellations.
 */
@RestController
@RequestMapping("/api/bookings")
@CrossOrigin(origins = "*")
public class BookingApiController {

    private final BookingService bookingService;
    private final DemoPaymentService paymentService;

    public BookingApiController(BookingService bookingService, DemoPaymentService paymentService) {
        this.bookingService = bookingService;
        this.paymentService = paymentService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<Booking>> createBooking(@RequestBody(required = false) BookingRequest req) {
        if (req == null) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Booking request body is required."));
        }
        req.normalize();
        try {
            paymentService.setSimulateFailure(req.isSimulateFailure());
            Booking booking = bookingService.bookTicket(
                    req.getTrainNumber(),
                    req.getPassengerName(),
                    req.getPassengerAge(),
                    req.getSeatCount(),
                    req.getTicketClass(),
                    req.getEffectiveQuota(),
                    req.getDisabilityCard(),
                    req.getPreferredSeats()
            );
            return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Booking confirmed!", booking));
        } catch (RailwayException ex) {
            return ResponseEntity.badRequest().body(ApiResponse.error(ex.getMessage()));
        } finally {
            paymentService.setSimulateFailure(false);
        }
    }

    @GetMapping("/stats")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getBookingStats() {
        int confirmed = bookingService.getBookingCountByStatus(BookingStatus.CONFIRMED);
        int wl = bookingService.getBookingCountByStatus(BookingStatus.WAITING_LIST);
        int cancelled = bookingService.getBookingCountByStatus(BookingStatus.CANCELLED);
        int active = bookingService.getActiveBookingCount();
        int tatkalCount = bookingService.getBookingCountByQuota(Quota.TATKAL)
                + bookingService.getBookingCountByQuota(Quota.PREMIUM_TATKAL);
        int seniorCount = bookingService.getBookingCountByQuota(Quota.SENIOR_CITIZEN);
        int divyangCount = bookingService.getBookingCountByQuota(Quota.DIVYANGJAN);
        Booking latest = bookingService.getLatestBooking();

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("total", confirmed + wl + cancelled);
        stats.put("confirmed", confirmed);
        stats.put("waitingList", wl);
        stats.put("cancelled", cancelled);
        stats.put("active", active);
        stats.put("tatkalCount", tatkalCount);
        stats.put("seniorCount", seniorCount);
        stats.put("divyangCount", divyangCount);
        stats.put("latestPnr", latest != null ? latest.getPnr() : "");
        stats.put("netRevenue", bookingService.getTotalCollectedRevenue());
        stats.put("totalRefunds", bookingService.getTotalRefundsIssued());
        return ResponseEntity.ok(ApiResponse.ok("Booking stats", stats));
    }

    @GetMapping("/{pnr}")
    public ResponseEntity<ApiResponse<Booking>> getBookingByPnr(@PathVariable String pnr) {
        try {
            Booking booking = bookingService.getBooking(pnr);
            return ResponseEntity.ok(ApiResponse.ok("Booking located", booking));
        } catch (BookingNotFoundException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(ex.getMessage()));
        } catch (RailwayException ex) {
            return ResponseEntity.badRequest().body(ApiResponse.error(ex.getMessage()));
        }
    }

    @GetMapping("/{pnr}/refund-preview")
    public ResponseEntity<ApiResponse<CancellationPolicy.RefundResult>> previewRefund(
            @PathVariable String pnr,
            @RequestParam(defaultValue = "72.0") double hours) {
        try {
            CancellationPolicy.RefundResult refund = bookingService.previewRefund(pnr, hours);
            return ResponseEntity.ok(ApiResponse.ok("Refund preview", refund));
        } catch (BookingNotFoundException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(ex.getMessage()));
        } catch (RailwayException ex) {
            return ResponseEntity.badRequest().body(ApiResponse.error(ex.getMessage()));
        }
    }

    @PostMapping("/{pnr}/cancel")
    public ResponseEntity<ApiResponse<Booking>> cancelBooking(
            @PathVariable String pnr,
            @RequestParam(defaultValue = "72.0") double hours) {
        try {
            Booking cancelled = bookingService.cancelBooking(pnr, hours);
            return ResponseEntity.ok(ApiResponse.ok("Booking cancelled successfully", cancelled));
        } catch (BookingNotFoundException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(ex.getMessage()));
        } catch (RailwayException ex) {
            return ResponseEntity.badRequest().body(ApiResponse.error(ex.getMessage()));
        }
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<Booking>>> getAllBookings(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String trainNumber) {
        if (status != null && !status.trim().isEmpty() && !"ALL".equalsIgnoreCase(status.trim())) {
            BookingStatus filter = BookingStatus.fromString(status);
            if (filter == null) {
                return ResponseEntity.badRequest().body(ApiResponse.error("Invalid booking status: " + status));
            }
            return ResponseEntity.ok(ApiResponse.ok("Filtered bookings", bookingService.getBookingsByStatus(filter)));
        }
        if (trainNumber != null && !trainNumber.trim().isEmpty()) {
            return ResponseEntity.ok(ApiResponse.ok("Train bookings", bookingService.getBookingsByTrain(trainNumber)));
        }
        List<Booking> history = bookingService.getBookingHistory();
        return ResponseEntity.ok(ApiResponse.ok("All bookings", history));
    }
}
