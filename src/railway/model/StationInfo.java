package railway.model;

/**
 * Metadata for an Indian Railways station or transport hub loaded from open-source DataMeet datasets.
 */
public class StationInfo {
    private final String code;
    private final String name;
    private final String city;
    private final String state;
    private final String zone;
    private final String address;
    private final double lat;
    private final double lng;
    private final int haltCount;
    private final boolean major;

    public StationInfo(String code, String name, String city, String state, String zone,
                       String address, double lat, double lng, int haltCount, boolean major) {
        this.code = code != null ? code.trim().toUpperCase() : "";
        this.name = name != null ? name.trim() : "";
        this.city = city != null ? city.trim() : "";
        this.state = state != null ? state.trim() : "";
        this.zone = zone != null ? zone.trim() : "";
        this.address = address != null ? address.trim() : "";
        this.lat = lat;
        this.lng = lng;
        this.haltCount = haltCount;
        this.major = major;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getCity() {
        return city;
    }

    public String getState() {
        return state;
    }

    public String getZone() {
        return zone;
    }

    public String getAddress() {
        return address;
    }

    public double getLat() {
        return lat;
    }

    public double getLng() {
        return lng;
    }

    public int getHaltCount() {
        return haltCount;
    }

    public boolean isMajor() {
        return major;
    }

    /**
     * Returns true if valid, finite, non-zero geographic coordinates are available for this station.
     */
    public boolean hasCoordinates() {
        return Double.isFinite(lat) && Double.isFinite(lng)
                && lat != 0.0 && lng != 0.0
                && Math.abs(lat) <= 90.0 && Math.abs(lng) <= 180.0;
    }

    /**
     * Returns true if this station belongs to the specified Indian Railways zone code (case-insensitive).
     */
    public boolean isSameZone(String zoneCode) {
        if (zoneCode == null || zoneCode.trim().isEmpty() || zone.isEmpty()) {
            return false;
        }
        return zone.equalsIgnoreCase(zoneCode.trim());
    }

    /**
     * Returns formatted latitude/longitude coordinates (e.g., {@code "12.9781°N, 77.5697°E"}), or {@code "N/A"}.
     */
    public String getFormattedCoordinates() {
        if (!hasCoordinates()) {
            return "N/A";
        }
        String latDir = lat >= 0 ? "N" : "S";
        String lngDir = lng >= 0 ? "E" : "W";
        return String.format(java.util.Locale.ROOT, "%.4f°%s, %.4f°%s",
                Math.abs(lat), latDir, Math.abs(lng), lngDir);
    }

    /**
     * Returns a formatted label combining station name and code (e.g., {@code "KSR Bengaluru (SBC)"}).
     */
    public String getDisplayLabel() {
        if (name.isEmpty()) {
            return code;
        }
        return code.isEmpty() ? name : (name + " (" + code + ")");
    }

    /**
     * Returns true if this station has a non-empty Indian Railways zone code (e.g., {@code "SWR"}, {@code "SR"}).
     */
    public boolean hasZone() {
        return !zone.isEmpty();
    }

    /**
     * Returns true if this station belongs to the given state (case-insensitive substring or exact match).
     */
    public boolean isInState(String stateQuery) {
        if (stateQuery == null || stateQuery.trim().isEmpty() || state.isEmpty()) {
            return false;
        }
        String needle = stateQuery.trim().toLowerCase();
        return state.toLowerCase().contains(needle);
    }

    /**
     * Returns a human-readable location summary combining label, city/state, and railway zone.
     */
    public String getFullLocationSummary() {
        StringBuilder sb = new StringBuilder(getDisplayLabel());
        if (!city.isEmpty() || !state.isEmpty()) {
            sb.append(" • ");
            if (!city.isEmpty() && !state.isEmpty()) {
                sb.append(city).append(", ").append(state);
            } else {
                sb.append(!city.isEmpty() ? city : state);
            }
        }
        if (hasZone()) {
            sb.append(" [").append(zone).append("]");
        }
        return sb.toString();
    }

    /**
     * Returns true if the given query matches the station code, name, or city (case-insensitive).
     */
    public boolean matchesQuery(String query) {
        if (query == null || query.trim().isEmpty()) {
            return false;
        }
        String needle = query.trim().toLowerCase();
        return code.toLowerCase().equals(needle)
                || name.toLowerCase().contains(needle)
                || city.toLowerCase().contains(needle);
    }

    /**
     * Computes great-circle Haversine distance in km to another station.
     */
    public double distanceKmTo(StationInfo other) {
        if (other == null || !this.hasCoordinates() || !other.hasCoordinates()) {
            return -1.0;
        }
        double r = 6371.0;
        double dLat = Math.toRadians(other.lat - this.lat);
        double dLng = Math.toRadians(other.lng - this.lng);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(this.lat)) * Math.cos(Math.toRadians(other.lat))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * r * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }

    /**
     * Returns true if this station is flagged as major or handles at least 15 daily train halts.
     */
    public boolean isMajorJunction() {
        return major || haltCount >= 15;
    }

    /**
     * Returns the city name when available, falling back to the station name.
     */
    public String getCityOrName() {
        return !city.isEmpty() ? city : name;
    }

    /**
     * Returns true if a non-empty street/locality address is recorded for this station.
     */
    public boolean hasAddress() {
        return !address.isEmpty();
    }

    /**
     * Returns true if {@code other} is within {@code maxKm} great-circle distance of this station.
     */
    public boolean isWithinRadiusKm(StationInfo other, double maxKm) {
        if (maxKm < 0.0) {
            return false;
        }
        double dist = distanceKmTo(other);
        return dist >= 0.0 && dist <= maxKm;
    }
}
