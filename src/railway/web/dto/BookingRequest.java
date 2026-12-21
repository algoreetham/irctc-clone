package railway.web.dto;

import railway.model.Quota;
import railway.model.SeniorPassenger;
import railway.model.TicketClass;

/**
 * Data Transfer Object for incoming ticket booking requests.
 */
public class BookingRequest {
    private String trainNumber;
    private String passengerName;
    private int passengerAge;
    private int seatCount;
    private TicketClass ticketClass;
    private String quota = "GENERAL";
    private String disabilityCard;
    private String preferredSeats;
    private boolean simulateFailure;

    public BookingRequest() {
    }

    public BookingRequest(String trainNumber, String passengerName, int passengerAge, int seatCount, TicketClass ticketClass) {
        this.trainNumber = trainNumber;
        this.passengerName = passengerName;
        this.passengerAge = passengerAge;
        this.seatCount = seatCount;
        this.ticketClass = ticketClass;
    }

    public String getTrainNumber() {
        return trainNumber;
    }

    public void setTrainNumber(String trainNumber) {
        this.trainNumber = trainNumber;
    }

    public String getPassengerName() {
        return passengerName;
    }

    public void setPassengerName(String passengerName) {
        this.passengerName = passengerName;
    }

    public int getPassengerAge() {
        return passengerAge;
    }

    public void setPassengerAge(int passengerAge) {
        this.passengerAge = passengerAge;
    }

    public int getSeatCount() {
        return seatCount;
    }

    public void setSeatCount(int seatCount) {
        this.seatCount = seatCount;
    }

    public TicketClass getTicketClass() {
        return ticketClass;
    }

    public void setTicketClass(TicketClass ticketClass) {
        this.ticketClass = ticketClass;
    }

    public String getQuota() {
        return quota;
    }

    public void setQuota(String quota) {
        this.quota = quota;
    }

    public String getDisabilityCard() {
        return disabilityCard;
    }

    public void setDisabilityCard(String disabilityCard) {
        this.disabilityCard = disabilityCard;
    }

    public String getPreferredSeats() {
        return preferredSeats;
    }

    public void setPreferredSeats(String preferredSeats) {
        this.preferredSeats = preferredSeats;
    }

    public boolean isSimulateFailure() {
        return simulateFailure;
    }

    public void setSimulateFailure(boolean simulateFailure) {
        this.simulateFailure = simulateFailure;
    }

    /**
     * Returns true if a non-blank UDID / disability card number was provided.
     */
    public boolean hasDisabilityCard() {
        return disabilityCard != null && !disabilityCard.trim().isEmpty();
    }

    /**
     * Returns true if caller-picked seat tokens were provided.
     */
    public boolean hasPreferredSeats() {
        return preferredSeats != null && !preferredSeats.trim().isEmpty();
    }

    /**
     * Returns the normalized uppercase quota string, defaulting to {@code "GENERAL"} if blank.
     */
    public String getEffectiveQuota() {
        return (quota != null && !quota.trim().isEmpty()) ? quota.trim().toUpperCase() : "GENERAL";
    }

    /**
     * Trims and normalizes string fields on this request in place.
     */
    public void normalize() {
        if (trainNumber != null) trainNumber = trainNumber.trim().toUpperCase();
        if (passengerName != null) passengerName = passengerName.trim();
        if (disabilityCard != null) disabilityCard = disabilityCard.trim();
        if (preferredSeats != null) preferredSeats = preferredSeats.trim();
        quota = getEffectiveQuota();
    }

    /**
     * Returns a concise single-line summary suitable for logging or confirmation previews.
     */
    public String getSummaryLabel() {
        String num = (trainNumber != null && !trainNumber.trim().isEmpty()) ? trainNumber.trim().toUpperCase() : "UNKNOWN";
        String cls = (ticketClass != null) ? ticketClass.getShortCode() : "GN";
        return num + " | " + cls + " | " + getEffectiveQuota() + " | " + seatCount + " seat(s)";
    }

    /**
     * Parses and returns the typed {@link Quota} corresponding to this request's quota field.
     */
    public Quota resolveQuota() {
        return Quota.fromString(quota);
    }

    /**
     * Returns true if this booking request targets a Tatkal or Premium Tatkal quota.
     */
    public boolean isTatkalQuota() {
        return resolveQuota().isTatkalFamily();
    }

    /**
     * Returns true when core mandatory fields (train number, passenger name, valid age 1-120, positive seats) are present.
     */
    public boolean isValidBasicRequest() {
        return trainNumber != null && !trainNumber.trim().isEmpty()
                && passengerName != null && !passengerName.trim().isEmpty()
                && passengerAge >= 1 && passengerAge <= 120
                && seatCount > 0;
    }

    /**
     * Returns true if the requested quota requires a Divyangjan UDID / disability card.
     */
    public boolean requiresDisabilityCard() {
        return resolveQuota() == Quota.DIVYANGJAN;
    }

    /**
     * Returns true if the requested passenger age qualifies for Senior Citizen status (60+).
     */
    public boolean isSeniorAge() {
        return passengerAge >= SeniorPassenger.MIN_SENIOR_AGE;
    }
}
