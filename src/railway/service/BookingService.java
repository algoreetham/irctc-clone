package railway.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Stack;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import railway.exception.BookingNotFoundException;
import railway.exception.InvalidInputException;
import railway.exception.RailwayException;
import railway.exception.SeatUnavailableException;
import railway.model.AllocatedSeat;
import railway.model.BerthType;
import railway.model.Booking;
import railway.model.BookingStatus;
import railway.model.DivyangPassenger;
import railway.model.Passenger;
import railway.model.Quota;
import railway.model.SeniorPassenger;
import railway.model.Ticket;
import railway.model.TicketClass;
import railway.model.Train;
import railway.repository.BookingRepository;

/**
 * Service managing reservation lifecycle conforming to Alliance University Course Code E1CSA25306.
 * Implements:
 * - Waiting List (WL) Queue mechanism with max 100 waiting limit (Application Example 5)
 * - Stack for tracking recent actions/cancellations (CO-4, LUO-4a)
 * - Thread synchronization and interthread notification (CO-3, PrO-9)
 */
public class BookingService {
    public static final int MAX_WAITING_LIST_LIMIT = 100;
    private static final AtomicInteger PNR_COUNTER = new AtomicInteger(1000);

    private final TrainService trainService;
    private final PaymentService paymentService;
    private final BookingRepository bookingRepository;

    // Demonstrates FIFO Queue (CO-4 / Application Example 5: Waiting List)
    private final Map<String, Queue<Booking>> trainWaitingQueues = new HashMap<>();

    // Demonstrates Stack (CO-4, LUO-4a)
    private final Stack<Booking> recentActionsStack = new Stack<>();

    // Interthread lock for multithread synchronization (CO-3, PrO-9)
    private final Object allocationLock = new Object();

    public BookingService(TrainService trainService, PaymentService paymentService, BookingRepository bookingRepository) {
        this.trainService = trainService;
        this.paymentService = paymentService;
        this.bookingRepository = bookingRepository;
        syncWaitingListsFromRepository();
    }

    public Object getAllocationLock() {
        return allocationLock;
    }

    public TrainService getTrainService() {
        return trainService;
    }

    private String normalizeTrainNumber(String trainNumber) {
        return (trainNumber == null) ? "" : trainNumber.trim().toUpperCase();
    }

    private synchronized void syncWaitingListsFromRepository() {
        for (Booking b : bookingRepository.findAll()) {
            String pnr = b.getPnr();
            if (pnr != null && pnr.startsWith("PNR-")) {
                try {
                    int num = Integer.parseInt(pnr.substring(4).trim());
                    PNR_COUNTER.updateAndGet(cur -> Math.max(cur, num));
                } catch (NumberFormatException ignored) {
                }
            }
            if (b.isWaitingList() && b.getTrain() != null) {
                Queue<Booking> queue = trainWaitingQueues.computeIfAbsent(
                        normalizeTrainNumber(b.getTrain().getNumber()), k -> new LinkedList<>()
                );
                queue.add(b);
            }
        }
    }

    private synchronized String generatePnr() {
        return "PNR-" + PNR_COUNTER.incrementAndGet();
    }

    /**
     * Books a ticket following university specifications:
     * - Confirms reservation if seats available
     * - Places on FIFO Waiting List (WL-1, WL-2...) if seats full (up to 100 limit)
     * - Disallows booking if waiting list exceeds limit
     */
    public Booking bookTicket(String trainNumber, String passengerName, int passengerAge,
                              int seatCount, TicketClass ticketClass) throws RailwayException {
        return bookTicket(trainNumber, passengerName, passengerAge, seatCount, ticketClass, "GENERAL");
    }

    /**
     * Books a ticket with specific Quota (e.g. GENERAL, TATKAL).
     * Demonstrates Method Overloading (CO-2, PrO-4) and Tatkal Polymorphism.
     */
    public Booking bookTicket(String trainNumber, String passengerName, int passengerAge,
                              int seatCount, TicketClass ticketClass, String quota) throws RailwayException {
        return bookTicket(trainNumber, passengerName, passengerAge, seatCount, ticketClass, quota, null);
    }

    /**
     * Books a ticket with specific Quota and optional Divyangjan UDID card number.
     * Supports Divyangjan 50% statutory concession and lower-berth prioritization.
     */
    public Booking bookTicket(String trainNumber, String passengerName, int passengerAge,
                              int seatCount, TicketClass ticketClass, String quota,
                              String disabilityCardNumber) throws RailwayException {
        return bookTicket(trainNumber, passengerName, passengerAge, seatCount, ticketClass, quota, disabilityCardNumber, null);
    }

    /**
     * Books a ticket with specific Quota, optional UDID card, and optional preferred seat map selections
     * (e.g. "B1-3 (UB),B1-4 (LB)" chosen from the interactive seat picker).
     */
    public Booking bookTicket(String trainNumber, String passengerName, int passengerAge,
                              int seatCount, TicketClass ticketClass, String quota,
                              String disabilityCardNumber, String preferredSeatsCsv) throws RailwayException {
        if (trainNumber == null || trainNumber.trim().isEmpty()) {
            throw new InvalidInputException("Train number cannot be blank.");
        }
        if (seatCount <= 0) {
            throw new InvalidInputException("Requested seat count must be greater than zero.");
        }
        if (ticketClass == null) {
            throw new InvalidInputException("Please select a valid ticket class.");
        }

        String rawQuota = (quota != null && !quota.trim().isEmpty()) ? quota.trim().toUpperCase() : "GENERAL";
        if ("SR_CITIZEN".equals(rawQuota)) {
            rawQuota = "SENIOR_CITIZEN";
        }
        Quota parsedQuota = Quota.fromString(rawQuota);
        final String effectiveQuota = parsedQuota.name();
        boolean isTatkal = (parsedQuota == Quota.TATKAL || parsedQuota == Quota.PREMIUM_TATKAL);
        boolean hasDisabilityCard = disabilityCardNumber != null && !disabilityCardNumber.trim().isEmpty();
        if (parsedQuota == Quota.DIVYANGJAN && !hasDisabilityCard) {
            throw new InvalidInputException("Divyangjan quota requires a valid UDID / disability card number.");
        }
        if (parsedQuota == Quota.SENIOR_CITIZEN && passengerAge < SeniorPassenger.MIN_SENIOR_AGE) {
            throw new InvalidInputException("Senior Citizen quota requires passenger age 60 or above.");
        }

        Train train = trainService.getTrainByNumber(trainNumber);
        if (train == null) {
            throw new InvalidInputException("No train found with number: " + trainNumber);
        }

        String queueKey = normalizeTrainNumber(train.getNumber());

        // Check seat availability vs Waiting List eligibility
        boolean seatsAvailable;
        int wlNumber = 0;
        synchronized (train) {
            seatsAvailable = train.hasAvailableSeats(seatCount);
            if (!seatsAvailable) {
                Queue<Booking> queue = trainWaitingQueues.computeIfAbsent(queueKey, k -> new LinkedList<>());
                if (queue.size() >= MAX_WAITING_LIST_LIMIT) {
                    throw new SeatUnavailableException(String.format(
                            "Seats full and Waiting List capacity (%d) reached on train %s.",
                            MAX_WAITING_LIST_LIMIT, train.getNumber()));
                }
                wlNumber = queue.size() + 1;
            }
        }

        // Polymorphic passenger creation (CO-1 / CO-2)
        Passenger passenger;
        try {
            if (hasDisabilityCard) {
                passenger = new DivyangPassenger(passengerName, passengerAge, disabilityCardNumber);
            } else if (passengerAge >= SeniorPassenger.MIN_SENIOR_AGE) {
                passenger = new SeniorPassenger(passengerName, passengerAge);
            } else {
                passenger = new Passenger(passengerName, passengerAge);
            }
        } catch (IllegalArgumentException ex) {
            throw new InvalidInputException(ex.getMessage());
        }

        String pnr = generatePnr();

        // Polymorphic ticket creation (CO-1 / CO-2)
        Ticket ticket = Ticket.createTicket(pnr, passenger, train, seatCount, ticketClass, parsedQuota);

        double totalFare = ticket.calculateFare();

        // Payment Simulation via interface (CO-2, PrO-5)
        boolean paymentSuccess = paymentService.pay(totalFare);
        if (!paymentSuccess) {
            throw new RailwayException("Payment failed or was declined. Booking was NOT confirmed and seats were NOT reserved.");
        }

        Booking booking;
        if (seatsAvailable) {
            // Synchronized seat decrement
            train.reserveSeats(seatCount);
            booking = new Booking(pnr, passenger, train, seatCount, ticketClass, ticket, totalFare,
                    LocalDateTime.now(), BookingStatus.CONFIRMED, 0, effectiveQuota);
            booking.setAllocatedSeats(resolveOrAllocateSeats(train, passenger, ticketClass, seatCount, preferredSeatsCsv));
        } else {
            // Enqueue onto Waiting List Queue (CO-4, FIFO Queue)
            booking = new Booking(pnr, passenger, train, seatCount, ticketClass, ticket, totalFare,
                    LocalDateTime.now(), BookingStatus.WAITING_LIST, wlNumber, effectiveQuota);
            synchronized (allocationLock) {
                Queue<Booking> queue = trainWaitingQueues.computeIfAbsent(queueKey, k -> new LinkedList<>());
                queue.add(booking);
            }
        }

        // Push to Stack (CO-4, LUO-4a)
        recentActionsStack.push(booking);

        // Save to persistence
        bookingRepository.save(booking);
        return booking;
    }

    public Booking getBooking(String pnr) throws BookingNotFoundException, InvalidInputException {
        if (pnr == null || pnr.trim().isEmpty()) {
            throw new InvalidInputException("PNR cannot be blank.");
        }
        Booking booking = bookingRepository.findByPnr(pnr.trim());
        if (booking == null) {
            throw new BookingNotFoundException("No booking record found for PNR: " + pnr.trim().toUpperCase());
        }
        return booking;
    }

    /**
     * Cancels a confirmed booking, restores train seats, and automatically promotes
     * any waiting list passenger who can be accommodated.
     */
    public Booking cancelBooking(String pnr) throws RailwayException {
        return cancelBooking(pnr, 72.0); // Default to >48 hours
    }

    /**
     * Cancels a booking, calculates IRCTC tiered refund, restores seats,
     * and auto-promotes eligible waiting list tickets.
     */
    public Booking cancelBooking(String pnr, double hoursBeforeDeparture) throws RailwayException {
        if (Double.isNaN(hoursBeforeDeparture) || hoursBeforeDeparture < 0) {
            throw new InvalidInputException("Hours before departure cannot be negative.");
        }
        Booking booking = getBooking(pnr);

        if (booking.isCancelled()) {
            throw new InvalidInputException("Booking " + booking.getPnr() + " is already cancelled. Cannot cancel twice.");
        }

        boolean wasConfirmed = booking.isConfirmed();
        Train train = booking.getTrain();

        // Calculate and attach IRCTC refund
        CancellationPolicy.RefundResult refund = CancellationPolicy.calculateRefund(booking, hoursBeforeDeparture);
        booking.setRefund(refund.getRefundAmount(), refund.getCancellationFee());

        // Mark cancelled
        booking.cancel();
        recentActionsStack.push(booking);

        if (wasConfirmed) {
            // Release seats back to train
            train.releaseSeats(booking.getSeatCount());

            // Check Waiting List Queue for auto-promotion (CO-4, Queue FIFO processing)
            promoteEligibleWaitingListPassengers(train);
        } else {
            // Remove from waiting queue if it was in waiting list
            synchronized (allocationLock) {
                Queue<Booking> queue = trainWaitingQueues.get(normalizeTrainNumber(train.getNumber()));
                if (queue != null) {
                    queue.remove(booking);
                    // Re-index remaining waiting list ranks
                    int rank = 1;
                    for (Booking wb : queue) {
                        wb.setWaitingListNumber(rank++);
                        bookingRepository.update(wb);
                    }
                }
            }
        }

        bookingRepository.update(booking);

        // Interthread communication: notify worker threads of seat changes
        synchronized (allocationLock) {
            allocationLock.notifyAll();
        }

        return booking;
    }

    /**
     * Previews the IRCTC tiered refund and deduction fee for an active booking without cancelling it.
     */
    public CancellationPolicy.RefundResult previewRefund(String pnr, double hoursBeforeDeparture)
            throws BookingNotFoundException, InvalidInputException {
        if (Double.isNaN(hoursBeforeDeparture) || hoursBeforeDeparture < 0) {
            throw new InvalidInputException("Hours before departure cannot be negative.");
        }
        Booking booking = getBooking(pnr);
        if (booking.isCancelled()) {
            throw new InvalidInputException("Booking " + booking.getPnr() + " is already cancelled.");
        }
        return CancellationPolicy.calculateRefund(booking, hoursBeforeDeparture);
    }

    private void promoteEligibleWaitingListPassengers(Train train) {
        synchronized (allocationLock) {
            Queue<Booking> queue = trainWaitingQueues.get(normalizeTrainNumber(train.getNumber()));
            if (queue == null || queue.isEmpty()) {
                return;
            }

            Booking candidate = queue.peek();
            if (candidate != null && train.hasAvailableSeats(candidate.getSeatCount())) {
                try {
                    queue.poll(); // Dequeue from FIFO Waiting List
                    train.reserveSeats(candidate.getSeatCount());
                    candidate.promoteToConfirmed();
                    candidate.setAllocatedSeats(allocateSeats(train, candidate.getPassenger(), candidate.getTicketClass(), candidate.getSeatCount()));
                    bookingRepository.update(candidate);

                    // Re-index remaining waiting list
                    int rank = 1;
                    for (Booking wb : queue) {
                        wb.setWaitingListNumber(rank++);
                        bookingRepository.update(wb);
                    }

                    System.out.printf("[Auto-Promotion] Waiting List PNR %s (%s) has been PROMOTED to CONFIRMED!%n",
                            candidate.getPnr(), candidate.getPassenger().getName());

                } catch (Exception ex) {
                    System.err.println("[Promotion Warning] Unable to auto-promote: " + ex.getMessage());
                }
            }
        }
    }

    public synchronized Booking peekWaitingList(String trainNumber) {
        Queue<Booking> queue = trainWaitingQueues.get(normalizeTrainNumber(trainNumber));
        return (queue != null) ? queue.peek() : null;
    }

    public synchronized Booking pollWaitingList(String trainNumber) {
        Queue<Booking> queue = trainWaitingQueues.get(normalizeTrainNumber(trainNumber));
        return (queue != null) ? queue.poll() : null;
    }

    public synchronized List<Booking> getWaitingList(String trainNumber) {
        Queue<Booking> queue = trainWaitingQueues.get(normalizeTrainNumber(trainNumber));
        if (queue == null || queue.isEmpty()) {
            return Collections.emptyList();
        }
        return new ArrayList<>(queue);
    }

    /**
     * Returns the current 1-based waiting list position for a PNR, or 0 if not waitlisted.
     */
    public synchronized int getWaitingListPosition(String pnr) {
        if (pnr == null || pnr.trim().isEmpty()) {
            return 0;
        }
        String target = pnr.trim().toUpperCase();
        for (Queue<Booking> queue : trainWaitingQueues.values()) {
            int pos = 1;
            for (Booking wb : queue) {
                if (target.equals(wb.getPnr())) {
                    return pos;
                }
                pos++;
            }
        }
        return 0;
    }

    /**
     * Returns the total number of waitlisted bookings across all trains.
     */
    public synchronized int getTotalWaitingListCount() {
        int total = 0;
        for (Queue<Booking> queue : trainWaitingQueues.values()) {
            total += queue.size();
        }
        return total;
    }

    public Stack<Booking> getRecentActionsStack() {
        return recentActionsStack;
    }

    /**
     * Returns the number of recent booking/cancellation actions recorded on the audit stack.
     */
    public int getRecentActionCount() {
        return recentActionsStack.size();
    }

    /**
     * Returns the current waiting-list depth for the specified train number.
     */
    public synchronized int getWaitingListCountByTrain(String trainNumber) {
        return getWaitingList(trainNumber).size();
    }

    /**
     * Returns true when at least one booking is waiting in the FIFO queue for {@code trainNumber}.
     */
    public synchronized boolean hasActiveWaitingList(String trainNumber) {
        return getWaitingListCountByTrain(trainNumber) > 0;
    }

    /**
     * Returns the total number of seats across all {@link BookingStatus#CONFIRMED} bookings.
     */
    public int getTotalConfirmedSeatsBooked() {
        return bookingRepository.findAll().stream()
                .filter(b -> b.getStatus() == BookingStatus.CONFIRMED)
                .mapToInt(Booking::getSeatCount)
                .sum();
    }

    /**
     * Returns the average ticket fare across {@link BookingStatus#CONFIRMED} bookings, or {@code 0.0} if none exist.
     */
    public double getAverageConfirmedFare() {
        double avg = bookingRepository.findAll().stream()
                .filter(b -> b.getStatus() == BookingStatus.CONFIRMED)
                .mapToDouble(Booking::getFare)
                .average()
                .orElse(0.0);
        return Math.round(avg * 100.0) / 100.0;
    }

    public List<Booking> getBookingHistory() {
        return bookingRepository.findAll();
    }

    /**
     * Returns all bookings matching the specified lifecycle status.
     */
    public List<Booking> getBookingsByStatus(BookingStatus status) {
        if (status == null) {
            return getBookingHistory();
        }
        return bookingRepository.findAll().stream()
                .filter(b -> b.getStatus() == status)
                .collect(Collectors.toList());
    }

    /**
     * Returns all bookings associated with a specific train number (case-insensitive).
     */
    public List<Booking> getBookingsByTrain(String trainNumber) {
        String normalized = normalizeTrainNumber(trainNumber);
        if (normalized.isEmpty()) {
            return Collections.emptyList();
        }
        return bookingRepository.findAll().stream()
                .filter(b -> b.getTrain() != null && normalized.equals(normalizeTrainNumber(b.getTrain().getNumber())))
                .collect(Collectors.toList());
    }

    /**
     * Returns the count of bookings matching the given status (or total count if status is null).
     */
    public int getBookingCountByStatus(BookingStatus status) {
        if (status == null) {
            return bookingRepository.findAll().size();
        }
        return (int) bookingRepository.findAll().stream()
                .filter(b -> b.getStatus() == status)
                .count();
    }

    /**
     * Returns the count of active (non-cancelled) bookings across the system.
     */
    public int getActiveBookingCount() {
        return getBookingCountByStatus(BookingStatus.CONFIRMED)
                + getBookingCountByStatus(BookingStatus.WAITING_LIST);
    }

    /**
     * Returns the count of bookings reserved under the given {@link Quota}.
     */
    public int getBookingCountByQuota(Quota quota) {
        if (quota == null) {
            return 0;
        }
        return (int) bookingRepository.findAll().stream()
                .filter(b -> Quota.fromString(b.getQuota()) == quota)
                .count();
    }

    /**
     * Returns all bookings reserved under the given {@link Quota} (or full history if {@code quota} is null).
     */
    public List<Booking> getBookingsByQuota(Quota quota) {
        if (quota == null) {
            return getBookingHistory();
        }
        return bookingRepository.findAll().stream()
                .filter(b -> Quota.fromString(b.getQuota()) == quota)
                .collect(Collectors.toList());
    }

    /**
     * Returns all bookings reserved in the specified {@link TicketClass} (or full history if {@code ticketClass} is null).
     */
    public List<Booking> getBookingsByClass(TicketClass ticketClass) {
        if (ticketClass == null) {
            return getBookingHistory();
        }
        return bookingRepository.findAll().stream()
                .filter(b -> b.getTicketClass() == ticketClass)
                .collect(Collectors.toList());
    }

    /**
     * Returns the count of bookings reserved in the given {@link TicketClass}.
     */
    public int getBookingCountByClass(TicketClass ticketClass) {
        if (ticketClass == null) {
            return 0;
        }
        return (int) bookingRepository.findAll().stream()
                .filter(b -> b.getTicketClass() == ticketClass)
                .count();
    }

    /**
     * Returns the total number of persisted bookings across all statuses.
     */
    public int getTotalBookingCount() {
        return bookingRepository.findAll().size();
    }

    /**
     * Returns the percentage of all persisted bookings that are currently cancelled (0.0 to 100.0).
     */
    public double getCancellationRatePercent() {
        List<Booking> all = bookingRepository.findAll();
        if (all.isEmpty()) {
            return 0.0;
        }
        long cancelled = all.stream().filter(Booking::isCancelled).count();
        return Math.round((cancelled * 10000.0) / all.size()) / 100.0;
    }

    /**
     * Returns the most recently created booking in history, or {@code null} if none exist.
     */
    public Booking getLatestBooking() {
        List<Booking> all = bookingRepository.findAll();
        return all.isEmpty() ? null : all.get(all.size() - 1);
    }

    /**
     * Returns total net fare collected across all bookings (gross fares minus processed refunds).
     */
    public double getTotalCollectedRevenue() {
        double net = bookingRepository.findAll().stream()
                .mapToDouble(b -> Math.max(0.0, b.getFare() - b.getRefundAmount()))
                .sum();
        return Math.round(net * 100.0) / 100.0;
    }

    /**
     * Returns total net fare collected for a specific train number (gross fares minus refunds).
     */
    public double getRevenueByTrain(String trainNumber) {
        double net = getBookingsByTrain(trainNumber).stream()
                .mapToDouble(b -> Math.max(0.0, b.getFare() - b.getRefundAmount()))
                .sum();
        return Math.round(net * 100.0) / 100.0;
    }

    /**
     * Returns total refunds issued across all cancelled bookings rounded to 2 decimals.
     */
    public double getTotalRefundsIssued() {
        double total = bookingRepository.findAll().stream()
                .mapToDouble(Booking::getRefundAmount)
                .sum();
        return Math.round(total * 100.0) / 100.0;
    }

    /**
     * Searches booking history by PNR, passenger name, train number/name, or route.
     */
    public List<Booking> searchBookings(String query) {
        return bookingRepository.findAll().stream()
                .filter(b -> b.matchesSearchQuery(query))
                .collect(Collectors.toList());
    }

    /**
     * Estimates a transparent fare breakdown for a prospective reservation.
     */
    public FareCalculatorService.FareBreakdown estimateFare(String trainNumber, int passengerAge,
                                                             TicketClass ticketClass, Quota quota, int seatCount)
            throws InvalidInputException {
        return estimateFare(trainNumber, passengerAge, ticketClass, quota, seatCount, null);
    }

    /**
     * Estimates a transparent fare breakdown including optional Divyangjan UDID concession.
     */
    public FareCalculatorService.FareBreakdown estimateFare(String trainNumber, int passengerAge,
                                                             TicketClass ticketClass, Quota quota, int seatCount,
                                                             String disabilityCardNumber)
            throws InvalidInputException {
        if (trainNumber == null || trainNumber.trim().isEmpty()) {
            throw new InvalidInputException("Train number cannot be blank.");
        }
        if (ticketClass == null) {
            throw new InvalidInputException("Ticket class cannot be null.");
        }
        if (seatCount <= 0) {
            throw new InvalidInputException("Seat count must be positive.");
        }
        Train train = trainService.getTrainByNumber(trainNumber);
        if (train == null) {
            throw new InvalidInputException("No train found with number: " + trainNumber);
        }
        Passenger passenger = buildProspectivePassenger(passengerAge, disabilityCardNumber);
        return new FareCalculatorService().calculateFare(train, passenger, ticketClass, quota, seatCount);
    }

    /**
     * Computes fare breakdowns across all applicable travel classes for a prospective booking.
     */
    public Map<TicketClass, FareCalculatorService.FareBreakdown> estimateFareMatrix(
            String trainNumber, int passengerAge, Quota quota, int seatCount, String disabilityCardNumber)
            throws InvalidInputException {
        if (trainNumber == null || trainNumber.trim().isEmpty()) {
            throw new InvalidInputException("Train number cannot be blank.");
        }
        if (seatCount <= 0) {
            throw new InvalidInputException("Seat count must be positive.");
        }
        Train train = trainService.getTrainByNumber(trainNumber);
        if (train == null) {
            throw new InvalidInputException("No train found with number: " + trainNumber);
        }
        Passenger passenger = buildProspectivePassenger(passengerAge, disabilityCardNumber);
        return new LinkedHashMap<>(new FareCalculatorService().calculateClassMatrix(train, passenger, quota, seatCount));
    }

    private Passenger buildProspectivePassenger(int passengerAge, String disabilityCardNumber) {
        int safeAge = Math.max(1, Math.min(120, passengerAge));
        if (disabilityCardNumber != null && !disabilityCardNumber.trim().isEmpty()) {
            return new DivyangPassenger("Prospective Passenger", safeAge, disabilityCardNumber);
        }
        if (safeAge >= SeniorPassenger.MIN_SENIOR_AGE) {
            return new SeniorPassenger("Prospective Passenger", safeAge);
        }
        return new Passenger("Prospective Passenger", safeAge);
    }

    /**
     * Allocates specific coach, seat number, and berth type.
     * Prioritizes lower berths for Senior Citizens and Divyangjan passengers.
     */
    public List<AllocatedSeat> allocateSeats(Train train, Passenger passenger, TicketClass ticketClass, int seatCount) {
        List<AllocatedSeat> list = new ArrayList<>();
        String coachPrefix = ticketClass.getCoachPrefix();

        int coachNum = 1 + (Math.abs(train.getNumber().hashCode()) % 3);
        String coach = coachPrefix + coachNum;

        int startSeat = (train.getTotalSeats() - train.getAvailableSeats()) + 1;
        if (startSeat <= 0) startSeat = 1;

        boolean isSeniorOrDivyang = (passenger instanceof SeniorPassenger) ||
                                    (passenger instanceof DivyangPassenger) ||
                                    (passenger.getAge() >= SeniorPassenger.MIN_SENIOR_AGE);

        for (int i = 0; i < seatCount; i++) {
            int seatNum = ((startSeat + i - 1) % 72) + 1;
            BerthType berth;
            if (ticketClass.isChairCarClass()) {
                berth = (seatNum % 3 == 0) ? BerthType.WINDOW : BerthType.AISLE;
            } else if (isSeniorOrDivyang && i == 0) {
                // Senior Citizens and Divyangjan are prioritized for Lower Berths
                berth = BerthType.LOWER;
            } else {
                int mod = seatNum % 8;
                switch (mod) {
                    case 1: case 4: berth = BerthType.LOWER; break;
                    case 2: case 5: berth = BerthType.MIDDLE; break;
                    case 3: case 6: berth = BerthType.UPPER; break;
                    case 7: berth = BerthType.SIDE_LOWER; break;
                    case 0: default: berth = BerthType.SIDE_UPPER; break;
                }
            }
            list.add(new AllocatedSeat(coach, seatNum, berth));
        }
        return list;
    }

    /**
     * Resolves caller-picked movie-style seats (e.g. "B1-3 (UB), B1-4 (LB)") first using
     * {@link AllocatedSeat#parse(String)}, deduplicating repeated selections and falling back to
     * automatic berth allocation if empty or partial.
     */
    private List<AllocatedSeat> resolveOrAllocateSeats(Train train, Passenger passenger, TicketClass ticketClass,
                                                       int seatCount, String preferredSeatsCsv) {
        List<AllocatedSeat> chosen = new ArrayList<>();
        if (preferredSeatsCsv != null && !preferredSeatsCsv.trim().isEmpty()) {
            for (String rawToken : preferredSeatsCsv.split(",")) {
                if (chosen.size() >= seatCount) break;
                AllocatedSeat parsed = AllocatedSeat.parse(rawToken);
                if (parsed == null) continue;
                boolean duplicate = chosen.stream().anyMatch(existing ->
                        existing.getCoach().equals(parsed.getCoach())
                                && existing.getSeatNumber() == parsed.getSeatNumber());
                if (!duplicate) {
                    chosen.add(parsed);
                }
            }
        }
        if (chosen.size() < seatCount) {
            List<AllocatedSeat> auto = allocateSeats(train, passenger, ticketClass, seatCount - chosen.size());
            chosen.addAll(auto);
        }
        return chosen;
    }
}
