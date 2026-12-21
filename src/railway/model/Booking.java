package railway.model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import railway.exception.InvalidInputException;

/**
 * Represents a reservation record.
 * Demonstrates composition (has-a Passenger, has-a Train, has-a Ticket).
 * Supports Confirmed, Waiting List, and Cancelled statuses as required by
 * Alliance University Course Code E1CSA25306.
 */
public class Booking {
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("dd-MMM-yyyy HH:mm:ss");

    private final String pnr;
    private final Passenger passenger;
    private final Train train;
    private final int seatCount;
    private final TicketClass ticketClass;
    private final Ticket ticket;
    private final double fare;
    private final LocalDateTime bookingTime;
    private BookingStatus status;
    private int waitingListNumber; // 0 if confirmed, > 0 if on waiting list (e.g. WL-1 or TQWL-1)
    private final String quota; // "GENERAL" or "TATKAL"
    private List<AllocatedSeat> allocatedSeats = new ArrayList<>();
    private double refundAmount = 0.0;
    private double cancellationFee = 0.0;

    public Booking(String pnr, Passenger passenger, Train train, int seatCount,
                   TicketClass ticketClass, Ticket ticket, double fare, LocalDateTime bookingTime,
                   BookingStatus status) {
        this(pnr, passenger, train, seatCount, ticketClass, ticket, fare, bookingTime, status, 0, "GENERAL");
    }

    public Booking(String pnr, Passenger passenger, Train train, int seatCount,
                   TicketClass ticketClass, Ticket ticket, double fare, LocalDateTime bookingTime,
                   BookingStatus status, int waitingListNumber) {
        this(pnr, passenger, train, seatCount, ticketClass, ticket, fare, bookingTime, status, waitingListNumber, "GENERAL");
    }

    public Booking(String pnr, Passenger passenger, Train train, int seatCount,
                   TicketClass ticketClass, Ticket ticket, double fare, LocalDateTime bookingTime,
                   BookingStatus status, int waitingListNumber, String quota) {
        if (pnr == null || pnr.trim().isEmpty()) {
            throw new IllegalArgumentException("PNR cannot be empty.");
        }
        if (passenger == null) {
            throw new IllegalArgumentException("Passenger cannot be null.");
        }
        if (train == null) {
            throw new IllegalArgumentException("Train cannot be null.");
        }
        if (seatCount <= 0) {
            throw new IllegalArgumentException("Seat count must be positive.");
        }
        if (ticketClass == null) {
            throw new IllegalArgumentException("Ticket class cannot be null.");
        }
        if (ticket == null) {
            throw new IllegalArgumentException("Ticket cannot be null.");
        }
        if (fare <= 0) {
            throw new IllegalArgumentException("Fare must be positive.");
        }

        this.pnr = pnr.trim().toUpperCase();
        this.passenger = passenger;
        this.train = train;
        this.seatCount = seatCount;
        this.ticketClass = ticketClass;
        this.ticket = ticket;
        this.fare = fare;
        this.bookingTime = (bookingTime != null) ? bookingTime : LocalDateTime.now();
        this.status = (status != null) ? status : BookingStatus.CONFIRMED;
        this.waitingListNumber = waitingListNumber;
        this.quota = (quota != null && !quota.trim().isEmpty()) ? quota.trim().toUpperCase() : "GENERAL";
    }

    public String getQuota() {
        return quota;
    }

    public boolean isTatkal() {
        return "TATKAL".equalsIgnoreCase(quota) || "PREMIUM_TATKAL".equalsIgnoreCase(quota);
    }

    public String getStatusLabel() {
        if (status == BookingStatus.CANCELLED) {
            return BookingStatus.CANCELLED.name();
        }
        if (status == BookingStatus.WAITING_LIST) {
            return isTatkal() ? ("TQWL-" + waitingListNumber) : ("WL-" + waitingListNumber);
        }
        if ("PREMIUM_TATKAL".equalsIgnoreCase(quota)) {
            return "PREMIUM TATKAL " + status.name();
        }
        return isTatkal() ? "TATKAL CONFIRMED" : status.name();
    }

    public String getPnr() {
        return pnr;
    }

    public Passenger getPassenger() {
        return passenger;
    }

    public Train getTrain() {
        return train;
    }

    public int getSeatCount() {
        return seatCount;
    }

    public TicketClass getTicketClass() {
        return ticketClass;
    }

    public Ticket getTicket() {
        return ticket;
    }

    public double getFare() {
        return fare;
    }

    public LocalDateTime getBookingTime() {
        return bookingTime;
    }

    public String getFormattedBookingTime() {
        return bookingTime.format(FORMATTER);
    }

    public synchronized BookingStatus getStatus() {
        return status;
    }

    public synchronized int getWaitingListNumber() {
        return waitingListNumber;
    }

    public synchronized void setWaitingListNumber(int waitingListNumber) {
        this.waitingListNumber = waitingListNumber;
    }

    public synchronized boolean isConfirmed() {
        return status == BookingStatus.CONFIRMED;
    }

    public synchronized boolean isWaitingList() {
        return status == BookingStatus.WAITING_LIST;
    }

    public synchronized boolean isCancelled() {
        return status == BookingStatus.CANCELLED;
    }

    /**
     * Returns true if this reservation is still active (CONFIRMED or WAITING_LIST).
     */
    public synchronized boolean isActive() {
        return status != BookingStatus.CANCELLED;
    }

    /**
     * Returns true when this booking is in the waiting list queue with a valid positive WL rank.
     */
    public synchronized boolean isEligibleForAutoPromotion() {
        return status == BookingStatus.WAITING_LIST && waitingListNumber > 0;
    }

    /**
     * Returns a compact origin-to-destination route string (e.g., {@code "Bengaluru -> Chennai"}).
     */
    public String getRouteSummary() {
        return train.getSource() + " -> " + train.getDestination();
    }

    /**
     * Returns true if the passenger is a Divyangjan concession holder.
     */
    public boolean isDivyang() {
        return passenger instanceof DivyangPassenger;
    }

    /**
     * Returns true if the passenger is a Senior Citizen concession holder.
     */
    public boolean isSenior() {
        return passenger instanceof SeniorPassenger;
    }

    /**
     * Returns true if the booking qualifies for lower-berth priority (Senior Citizen or Divyangjan under non-Tatkal quotas).
     */
    public boolean isPriorityBerthEligible() {
        return !isTatkal() && (isDivyang() || isSenior());
    }

    /**
     * Returns true if this booking was explicitly placed under a priority concession quota
     * ({@code SENIOR_CITIZEN} or {@code DIVYANGJAN}).
     */
    public boolean hasPriorityQuota() {
        return "SENIOR_CITIZEN".equalsIgnoreCase(quota) || "DIVYANGJAN".equalsIgnoreCase(quota);
    }

    /**
     * Extracts the numeric sequence suffix from this booking's PNR (e.g., {@code "PNR-1001"} -> {@code 1001}),
     * or returns {@code -1} if no trailing numeric segment exists.
     */
    public int getPnrNumericId() {
        int dash = pnr.lastIndexOf('-');
        String tail = (dash >= 0 && dash + 1 < pnr.length()) ? pnr.substring(dash + 1) : pnr;
        try {
            return Integer.parseInt(tail);
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    /**
     * Returns true if more than one seat/berth was reserved in this booking.
     */
    public boolean isMultiSeat() {
        return seatCount > 1;
    }

    /**
     * Returns a compact comma-separated list of allocated coach-seat codes (e.g., {@code "B1-3, B1-4"}),
     * or the current status label when waitlisted or unallocated.
     */
    public synchronized String getCompactSeatCodes() {
        if (isWaitingList()) {
            return getStatusLabel();
        }
        if (allocatedSeats == null || allocatedSeats.isEmpty()) {
            return isConfirmed() ? "CONFIRMED" : "CANCELLED";
        }
        return allocatedSeats.stream().map(AllocatedSeat::toCompactCode).collect(Collectors.joining(", "));
    }

    /**
     * Returns the number of individual seat/berth allocations currently attached to this booking.
     */
    public synchronized int getAllocatedSeatCount() {
        return allocatedSeats != null ? allocatedSeats.size() : 0;
    }

    /**
     * Returns a formatted passenger summary label (e.g., {@code "Ramesh (65 yrs, Senior Citizen)"}).
     */
    public String getPassengerDisplayLabel() {
        return passenger.getName() + " (" + passenger.getAge() + " yrs, " + passenger.getCategory() + ")";
    }

    /**
     * Returns an unmodifiable list of distinct coach codes across all allocated seats in insertion order.
     */
    public synchronized List<String> getAllocatedCoachCodes() {
        if (allocatedSeats == null || allocatedSeats.isEmpty()) {
            return Collections.emptyList();
        }
        return allocatedSeats.stream()
                .map(AllocatedSeat::getCoach)
                .distinct()
                .collect(Collectors.collectingAndThen(Collectors.toList(), Collections::unmodifiableList));
    }

    /**
     * Returns true when seats have been allocated and all assigned berths reside in the same coach.
     */
    public synchronized boolean hasSingleCoachAllocation() {
        return getAllocatedCoachCodes().size() == 1;
    }

    /**
     * Returns true if any allocated seat on this booking belongs to {@code coachCode} (case-insensitive).
     */
    public synchronized boolean hasAllocatedCoach(String coachCode) {
        if (coachCode == null || coachCode.trim().isEmpty() || allocatedSeats == null) {
            return false;
        }
        String target = coachCode.trim();
        return allocatedSeats.stream().anyMatch(s -> s.matchesCoach(target));
    }

    /**
     * Returns the rounded per-seat fare paid for this booking.
     */
    public double getEffectiveSeatFare() {
        return Math.round((fare / seatCount) * 100.0) / 100.0;
    }

    /**
     * Returns a human-readable summary of the concession or quota rule applied.
     */
    public String getConcessionSummary() {
        if (isTatkal()) {
            return "Tatkal Quota (No Concession)";
        }
        if (isDivyang()) {
            return "50% Divyangjan (" + ((DivyangPassenger) passenger).getDisabilityCardNumber() + ")";
        }
        if (isSenior()) {
            return "40% Senior Citizen";
        }
        return "Standard Fare";
    }

    /**
     * Promotes a waiting list ticket to Confirmed status upon seat availability.
     */
    public synchronized void promoteToConfirmed() {
        this.status = BookingStatus.CONFIRMED;
        this.waitingListNumber = 0;
    }

    /**
     * Marks the booking as cancelled.
     * Prevents duplicate cancellation.
     */
    public synchronized void cancel() throws InvalidInputException {
        if (this.status == BookingStatus.CANCELLED) {
            throw new InvalidInputException("Booking is already cancelled. Cannot cancel twice.");
        }
        this.status = BookingStatus.CANCELLED;
        this.waitingListNumber = 0;
    }

    public synchronized List<AllocatedSeat> getAllocatedSeats() {
        return Collections.unmodifiableList(allocatedSeats);
    }

    public synchronized void setAllocatedSeats(List<AllocatedSeat> seats) {
        if (seats != null) {
            this.allocatedSeats = new ArrayList<>(seats);
        }
    }

    /**
     * Returns true if at least one seat/berth has been assigned to this booking.
     */
    public synchronized boolean hasAllocatedSeats() {
        return allocatedSeats != null && !allocatedSeats.isEmpty();
    }

    /**
     * Returns a formatted summary of allocated berths or current waiting/cancelled state.
     */
    public synchronized String getAllocatedSeatsSummary() {
        if (isWaitingList()) {
            return getStatusLabel();
        }
        if (allocatedSeats == null || allocatedSeats.isEmpty()) {
            return isConfirmed() ? "Confirmed (Chart Not Prepared)" : "Cancelled";
        }
        return allocatedSeats.stream().map(AllocatedSeat::getFormatted).collect(Collectors.joining(", "));
    }

    public synchronized double getRefundAmount() {
        return refundAmount;
    }

    public synchronized double getCancellationFee() {
        return cancellationFee;
    }

    /**
     * Records non-negative refund and cancellation deduction amounts for a cancelled booking.
     */
    public synchronized void setRefund(double refundAmount, double cancellationFee) {
        if (refundAmount < 0 || cancellationFee < 0) {
            throw new IllegalArgumentException("Refund amount and cancellation fee cannot be negative.");
        }
        this.refundAmount = Math.round(refundAmount * 100.0) / 100.0;
        this.cancellationFee = Math.round(cancellationFee * 100.0) / 100.0;
    }

    /**
     * Returns true if a refund or cancellation fee has been recorded for this booking.
     */
    public synchronized boolean hasRefundRecorded() {
        return refundAmount > 0.0 || cancellationFee > 0.0;
    }

    /**
     * Returns the net fare retained by the railway after subtracting any refunded amount.
     */
    public synchronized double getNetRetainedAmount() {
        return Math.max(0.0, Math.round((fare - refundAmount) * 100.0) / 100.0);
    }

    /**
     * Returns the formatted waiting list rank ({@code WL-n} or {@code TQWL-n}), or empty string if not waitlisted.
     */
    public synchronized String getWaitingListRankLabel() {
        if (status != BookingStatus.WAITING_LIST || waitingListNumber <= 0) {
            return "";
        }
        return isTatkal() ? ("TQWL-" + waitingListNumber) : ("WL-" + waitingListNumber);
    }

    /**
     * Returns true if PNR, passenger name, train number/name, or route matches the search query (case-insensitive).
     */
    public boolean matchesSearchQuery(String query) {
        if (query == null || query.trim().isEmpty()) {
            return true;
        }
        String q = query.trim().toLowerCase();
        return pnr.toLowerCase().contains(q)
                || passenger.getName().toLowerCase().contains(q)
                || train.getNumber().toLowerCase().contains(q)
                || train.getName().toLowerCase().contains(q)
                || train.getSource().toLowerCase().contains(q)
                || train.getDestination().toLowerCase().contains(q);
    }

    public void displayDetails() {
        System.out.println("==================================================");
        System.out.println("             DEMO TICKET CONFIRMATION             ");
        System.out.println("          (Educational Simulation Only)           ");
        System.out.println("==================================================");
        System.out.printf(" PNR Number       : %s%n", pnr);
        System.out.printf(" Quota            : %s%n", quota);
        System.out.printf(" Status           : %s%n", getStatusLabel());
        System.out.printf(" Booking Time     : %s%n", getFormattedBookingTime());
        System.out.println("--------------------------------------------------");
        System.out.printf(" Train            : %s (%s)%n", train.getName(), train.getNumber());
        System.out.printf(" Route            : %s -> %s%n", train.getSource(), train.getDestination());
        System.out.printf(" Departure/Arrival: %s -> %s%n", train.getDepartureTime(), train.getArrivalTime());
        System.out.printf(" Travel Class     : %s%n", ticketClass.getDisplayName());
        System.out.printf(" Seats Booked     : %d seat(s)%n", seatCount);
        System.out.println("--------------------------------------------------");
        System.out.printf(" Passenger Name   : %s%n", passenger.getName());
        System.out.printf(" Passenger Age    : %d years (%s)%n", passenger.getAge(), passenger.getCategory());
        System.out.printf(" Total Fare Paid  : ₹%.2f (Demo simulated)%n", fare);
        System.out.println("==================================================");
    }

    @Override
    public String toString() {
        return String.format("[%s | %s] PNR: %s | %s (%s) | %s -> %s | %d seat(s) | Class: %s | ₹%.2f | %s",
                quota, getStatusLabel(), pnr, passenger.getName(), passenger.getCategory(),
                train.getSource(), train.getDestination(), seatCount, ticketClass, fare, getFormattedBookingTime());
    }
}
