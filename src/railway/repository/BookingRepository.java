package railway.repository;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import railway.model.Booking;
import railway.model.BookingStatus;
import railway.model.TicketClass;

/**
 * Interface contract for persisting and retrieving bookings.
 * Demonstrates abstraction in data access layer.
 */
public interface BookingRepository {
    /**
     * Persists a new booking record.
     */
    void save(Booking booking);

    /**
     * Finds a booking by PNR.
     *
     * @param pnr the PNR string
     * @return Booking if found, null otherwise
     */
    Booking findByPnr(String pnr);

    /**
     * Returns an unmodifiable list of all bookings in the repository.
     */
    List<Booking> findAll();

    /**
     * Updates an existing booking record (e.g. on cancellation).
     */
    void update(Booking booking);

    /**
     * Counts persisted bookings matching {@code status}, or all bookings when {@code status} is null.
     */
    default long countByStatus(BookingStatus status) {
        List<Booking> all = findAll();
        if (all == null) {
            return 0L;
        }
        if (status == null) {
            return all.size();
        }
        return all.stream().filter(b -> b != null && b.getStatus() == status).count();
    }

    /**
     * Returns true when a booking with the given PNR exists in the repository.
     */
    default boolean existsByPnr(String pnr) {
        if (pnr == null || pnr.trim().isEmpty()) {
            return false;
        }
        return findByPnr(pnr.trim()) != null;
    }

    /**
     * Returns bookings matching {@code status}, or all bookings when {@code status} is null.
     */
    default List<Booking> findByStatus(BookingStatus status) {
        List<Booking> all = findAll();
        if (all == null) {
            return Collections.emptyList();
        }
        if (status == null) {
            return all;
        }
        return all.stream()
                .filter(b -> b != null && b.getStatus() == status)
                .collect(Collectors.toList());
    }

    /**
     * Returns total gross revenue across all {@link BookingStatus#CONFIRMED} bookings rounded to 2 decimal places.
     */
    default double totalConfirmedRevenue() {
        List<Booking> all = findAll();
        if (all == null || all.isEmpty()) {
            return 0.0;
        }
        double sum = all.stream()
                .filter(b -> b != null && b.getStatus() == BookingStatus.CONFIRMED)
                .mapToDouble(Booking::getFare)
                .sum();
        return Math.round(sum * 100.0) / 100.0;
    }

    /**
     * Returns bookings associated with the given train number (case-insensitive).
     */
    default List<Booking> findByTrainNumber(String trainNumber) {
        if (trainNumber == null || trainNumber.trim().isEmpty()) {
            return Collections.emptyList();
        }
        String needle = trainNumber.trim();
        return findAll().stream()
                .filter(b -> b != null && b.getTrain() != null && needle.equalsIgnoreCase(b.getTrain().getNumber()))
                .collect(Collectors.toList());
    }

    /**
     * Returns up to {@code limit} most recent bookings in reverse insertion order.
     */
    default List<Booking> findRecent(int limit) {
        if (limit <= 0) {
            return Collections.emptyList();
        }
        List<Booking> all = findAll();
        if (all == null || all.isEmpty()) {
            return Collections.emptyList();
        }
        int start = Math.max(0, all.size() - limit);
        List<Booking> recent = new java.util.ArrayList<>(all.subList(start, all.size()));
        Collections.reverse(recent);
        return Collections.unmodifiableList(recent);
    }

    /**
     * Returns bookings matching both {@code trainNumber} and {@code status} (if non-null).
     */
    default List<Booking> findByTrainAndStatus(String trainNumber, BookingStatus status) {
        List<Booking> byTrain = findByTrainNumber(trainNumber);
        if (status == null) {
            return byTrain;
        }
        return byTrain.stream()
                .filter(b -> b.getStatus() == status)
                .collect(Collectors.toList());
    }

    /**
     * Counts persisted bookings matching the given quota name (case-insensitive).
     */
    default long countByQuota(String quota) {
        if (quota == null || quota.trim().isEmpty()) {
            return 0L;
        }
        String target = quota.trim();
        List<Booking> all = findAll();
        if (all == null) {
            return 0L;
        }
        return all.stream()
                .filter(b -> b != null && target.equalsIgnoreCase(b.getQuota()))
                .count();
    }

    /**
     * Counts persisted bookings associated with the given train number (case-insensitive).
     */
    default long countByTrainNumber(String trainNumber) {
        return findByTrainNumber(trainNumber).size();
    }

    /**
     * Returns all active (non-cancelled) bookings across the repository.
     */
    default List<Booking> findActiveBookings() {
        List<Booking> all = findAll();
        if (all == null || all.isEmpty()) {
            return Collections.emptyList();
        }
        return all.stream()
                .filter(b -> b != null && b.isActive())
                .collect(Collectors.toList());
    }

    /**
     * Returns cumulative refunds issued across all persisted bookings rounded to 2 decimal places.
     */
    default double totalRefundsIssued() {
        List<Booking> all = findAll();
        if (all == null || all.isEmpty()) {
            return 0.0;
        }
        double sum = all.stream()
                .filter(b -> b != null)
                .mapToDouble(Booking::getRefundAmount)
                .sum();
        return Math.round(sum * 100.0) / 100.0;
    }

    /**
     * Counts persisted bookings matching the specified {@link TicketClass}.
     */
    default long countByTicketClass(TicketClass ticketClass) {
        if (ticketClass == null) {
            return 0L;
        }
        List<Booking> all = findAll();
        if (all == null || all.isEmpty()) {
            return 0L;
        }
        return all.stream()
                .filter(b -> b != null && b.getTicketClass() == ticketClass)
                .count();
    }

    /**
     * Returns total net fare retained across all bookings (fares minus refunds) rounded to 2 decimal places.
     */
    default double totalNetRetainedRevenue() {
        List<Booking> all = findAll();
        if (all == null || all.isEmpty()) {
            return 0.0;
        }
        double net = all.stream()
                .filter(b -> b != null)
                .mapToDouble(Booking::getNetRetainedAmount)
                .sum();
        return Math.round(net * 100.0) / 100.0;
    }

    /**
     * Finds persisted bookings whose passenger name contains {@code nameQuery} (case-insensitive).
     */
    default List<Booking> findByPassengerName(String nameQuery) {
        if (nameQuery == null || nameQuery.trim().isEmpty()) {
            return Collections.emptyList();
        }
        String needle = nameQuery.trim().toLowerCase();
        List<Booking> all = findAll();
        if (all == null || all.isEmpty()) {
            return Collections.emptyList();
        }
        return all.stream()
                .filter(b -> b != null && b.getPassenger() != null
                        && b.getPassenger().getName().toLowerCase().contains(needle))
                .collect(Collectors.toList());
    }
}
