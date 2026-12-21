package railway.web.util;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import railway.model.CoachLayout;
import railway.model.InterchangeRoute;
import railway.model.StationInfo;
import railway.service.MultiModalService;
import railway.service.NetworkCatalogService;
import railway.service.VacationPlannerService;

/**
 * JSON serialization helpers for the 8,990+ station catalog, interchange routes,
 * Indian Railways coach seat maps, multi-modal transport (Flight/Bus/Metro/Cab), and Vacation Planner.
 */
public class MultiModalJsonUtil {

    /**
     * Serializes a single {@link StationInfo} metadata record into JSON.
     */
    public static String toJson(StationInfo s) {
        if (s == null) return "null";
        return String.format(Locale.ROOT,
                "{\"code\":\"%s\",\"name\":\"%s\",\"city\":\"%s\",\"state\":\"%s\",\"zone\":\"%s\"," +
                "\"lat\":%.5f,\"lng\":%.5f,\"haltCount\":%d,\"major\":%b}",
                JsonUtil.escape(s.getCode()), JsonUtil.escape(s.getName()), JsonUtil.escape(s.getCity()),
                JsonUtil.escape(s.getState()), JsonUtil.escape(s.getZone()),
                s.getLat(), s.getLng(), s.getHaltCount(), s.isMajor());
    }

    public static String stationsToJson(List<StationInfo> list) {
        if (list == null || list.isEmpty()) return "[]";
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        for (StationInfo s : list) {
            if (s == null) continue;
            if (!first) sb.append(",");
            first = false;
            sb.append(toJson(s));
        }
        return sb.append("]").toString();
    }

    public static String directTrainsToJson(List<NetworkCatalogService.DirectTrainResult> list) {
        if (list == null || list.isEmpty()) return "[]";
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < list.size(); i++) {
            NetworkCatalogService.DirectTrainResult r = list.get(i);
            if (i > 0) sb.append(",");
            int avail = r.train != null ? r.train.getAvailableSeats() : r.catalog.totalSeats;
            int total = r.train != null ? r.train.getTotalSeats() : r.catalog.totalSeats;
            int occ = r.train != null ? r.train.getOccupancyPercent() : 0;
            sb.append(String.format(Locale.ROOT,
                    "{\"number\":\"%s\",\"name\":\"%s\",\"trainType\":\"%s\",\"rawType\":\"%s\",\"zone\":\"%s\"," +
                    "\"sourceCode\":\"%s\",\"sourceName\":\"%s\",\"destCode\":\"%s\",\"destName\":\"%s\"," +
                    "\"departure24h\":\"%s\",\"arrival24h\":\"%s\",\"durationMinutes\":%d,\"distanceKm\":%d," +
                    "\"baseFare\":%.2f,\"availableSeats\":%d,\"totalSeats\":%d,\"occupancyPercent\":%d," +
                    "\"runningDays\":\"%s\",\"runningDaysLabel\":\"%s\",\"runsOnRequestedDate\":%b," +
                    "\"classesCsv\":\"%s\",\"coachComposition\":\"%s\"}",
                    JsonUtil.escape(r.catalog.number), JsonUtil.escape(r.catalog.name),
                    JsonUtil.escape(r.catalog.trainType.name()), JsonUtil.escape(r.catalog.rawType),
                    JsonUtil.escape(r.catalog.zone),
                    JsonUtil.escape(r.boardStop.getStationCode()), JsonUtil.escape(r.boardStop.getStationName()),
                    JsonUtil.escape(r.deboardStop.getStationCode()), JsonUtil.escape(r.deboardStop.getStationName()),
                    JsonUtil.escape(r.boardStop.getDepartureTime()), JsonUtil.escape(r.deboardStop.getArrivalTime()),
                    r.segmentDurationMinutes, r.segmentDistanceKm, r.segmentBaseFare,
                    avail, total, occ,
                    JsonUtil.escape(r.catalog.runningDays), JsonUtil.escape(r.catalog.runningDaysLabel),
                    r.runsOnRequestedDate, JsonUtil.escape(r.catalog.classesCsv),
                    JsonUtil.escape(r.catalog.coachComposition)));
        }
        return sb.append("]").toString();
    }

    public static String interchangeRoutesToJson(List<InterchangeRoute> list) {
        if (list == null || list.isEmpty()) return "[]";
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        for (InterchangeRoute r : list) {
            if (r == null) continue;
            if (!first) sb.append(",");
            first = false;
            sb.append(String.format(Locale.ROOT,
                    "{\"leg1TrainNumber\":\"%s\",\"leg1TrainName\":\"%s\",\"leg1TrainType\":\"%s\"," +
                    "\"boardCode\":\"%s\",\"boardName\":\"%s\",\"boardDep24h\":\"%s\"," +
                    "\"deboardCode\":\"%s\",\"deboardName\":\"%s\",\"deboardArr24h\":\"%s\"," +
                    "\"leg1DurationMinutes\":%d,\"leg1DistanceKm\":%d,\"leg1BaseFare\":%.2f,\"leg1AvailableSeats\":%d,\"leg1Classes\":\"%s\"," +
                    "\"layoverMinutes\":%d,\"formattedLayover\":\"%s\",\"sameCityTransfer\":%b,\"transferDistanceKm\":%.1f," +
                    "\"leg2TrainNumber\":\"%s\",\"leg2TrainName\":\"%s\",\"leg2TrainType\":\"%s\"," +
                    "\"reboardCode\":\"%s\",\"reboardName\":\"%s\",\"reboardDep24h\":\"%s\"," +
                    "\"arriveCode\":\"%s\",\"arriveName\":\"%s\",\"arriveArr24h\":\"%s\"," +
                    "\"leg2DurationMinutes\":%d,\"leg2DistanceKm\":%d,\"leg2BaseFare\":%.2f,\"leg2AvailableSeats\":%d,\"leg2Classes\":\"%s\"," +
                    "\"totalDurationMinutes\":%d,\"formattedTotalDuration\":\"%s\",\"totalDistanceKm\":%d,\"totalBaseFare\":%.2f," +
                    "\"minAvailableSeats\":%d,\"bookable\":%b}",
                    JsonUtil.escape(r.getLeg1TrainNumber()), JsonUtil.escape(r.getLeg1TrainName()), JsonUtil.escape(r.getLeg1TrainType()),
                    JsonUtil.escape(r.getBoardStationCode()), JsonUtil.escape(r.getBoardStationName()), JsonUtil.escape(r.getBoardDeparture24h()),
                    JsonUtil.escape(r.getDeboardStationCode()), JsonUtil.escape(r.getDeboardStationName()), JsonUtil.escape(r.getDeboardArrival24h()),
                    r.getLeg1DurationMinutes(), r.getLeg1DistanceKm(), r.getLeg1BaseFare(), r.getLeg1AvailableSeats(), JsonUtil.escape(r.getLeg1Classes()),
                    r.getLayoverMinutes(), JsonUtil.escape(r.getFormattedLayover()), r.isSameCityTransfer(), r.getTransferDistanceKm(),
                    JsonUtil.escape(r.getLeg2TrainNumber()), JsonUtil.escape(r.getLeg2TrainName()), JsonUtil.escape(r.getLeg2TrainType()),
                    JsonUtil.escape(r.getReboardStationCode()), JsonUtil.escape(r.getReboardStationName()), JsonUtil.escape(r.getReboardDeparture24h()),
                    JsonUtil.escape(r.getArriveStationCode()), JsonUtil.escape(r.getArriveStationName()), JsonUtil.escape(r.getArriveArrival24h()),
                    r.getLeg2DurationMinutes(), r.getLeg2DistanceKm(), r.getLeg2BaseFare(), r.getLeg2AvailableSeats(), JsonUtil.escape(r.getLeg2Classes()),
                    r.getTotalDurationMinutes(), JsonUtil.escape(r.getFormattedTotalDuration()), r.getTotalDistanceKm(), r.getTotalBaseFare(),
                    r.getMinAvailableSeats(), r.isBookable()));
        }
        return sb.append("]").toString();
    }

    public static String coachesToJson(List<Map<String, String>> coaches) {
        if (coaches == null || coaches.isEmpty()) return "[]";
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < coaches.size(); i++) {
            Map<String, String> m = coaches.get(i);
            if (i > 0) sb.append(",");
            sb.append(String.format("{\"coachId\":\"%s\",\"classCode\":\"%s\",\"className\":\"%s\"}",
                    JsonUtil.escape(m.get("coachId")),
                    JsonUtil.escape(m.get("classCode")),
                    JsonUtil.escape(m.get("className"))));
        }
        return sb.append("]").toString();
    }

    public static String toJson(CoachLayout layout) {
        if (layout == null) return "null";
        StringBuilder seatsSb = new StringBuilder("[");
        List<CoachLayout.CoachSeat> seats = layout.getSeats();
        for (int i = 0; i < seats.size(); i++) {
            CoachLayout.CoachSeat s = seats.get(i);
            if (i > 0) seatsSb.append(",");
            seatsSb.append(String.format(Locale.ROOT,
                    "{\"seatNumber\":%d,\"bayNumber\":%d,\"compartment\":\"%s\",\"berthCode\":\"%s\",\"berthName\":\"%s\",\"quota\":\"%s\",\"booked\":%b}",
                    s.getSeatNumber(), s.getBayNumber(), JsonUtil.escape(s.getCompartmentLabel()),
                    JsonUtil.escape(s.getBerthType().getCode()), JsonUtil.escape(s.getBerthType().getDisplayName()),
                    JsonUtil.escape(s.getQuotaCode()), s.isBooked()));
        }
        seatsSb.append("]");
        return String.format(Locale.ROOT,
                "{\"coachId\":\"%s\",\"classCode\":\"%s\",\"className\":\"%s\",\"rakeType\":\"%s\"," +
                "\"totalSeats\":%d,\"availableSeats\":%d,\"bookedSeats\":%d,\"occupancyPercent\":%d,\"layoutDescription\":\"%s\",\"seats\":%s}",
                JsonUtil.escape(layout.getCoachId()),
                JsonUtil.escape(layout.getTicketClass().getShortCode()),
                JsonUtil.escape(layout.getTicketClass().getDisplayName()),
                JsonUtil.escape(layout.getRakeType()),
                layout.getTotalSeats(), layout.getAvailableSeats(),
                layout.getBookedSeats(), layout.getOccupancyPercent(),
                JsonUtil.escape(layout.getLayoutDescription()), seatsSb);
    }

    public static String flightsToJson(List<MultiModalService.FlightOption> list) {
        if (list == null || list.isEmpty()) return "[]";
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        for (MultiModalService.FlightOption f : list) {
            if (f == null) continue;
            if (!first) sb.append(",");
            first = false;
            sb.append(String.format(Locale.ROOT,
                    "{\"flightCode\":\"%s\",\"airlineName\":\"%s\",\"sourceIata\":\"%s\",\"sourceCity\":\"%s\"," +
                    "\"destIata\":\"%s\",\"destCity\":\"%s\",\"departure24h\":\"%s\",\"arrival24h\":\"%s\"," +
                    "\"durationMinutes\":%d,\"formattedDuration\":\"%s\",\"economyFare\":%.2f,\"businessFare\":%.2f,\"stops\":%d,\"nonStop\":%b,\"viaIata\":\"%s\"}",
                    JsonUtil.escape(f.flightCode), JsonUtil.escape(f.airlineName),
                    JsonUtil.escape(f.sourceIata), JsonUtil.escape(f.sourceCity),
                    JsonUtil.escape(f.destIata), JsonUtil.escape(f.destCity),
                    JsonUtil.escape(f.departure24h), JsonUtil.escape(f.arrival24h),
                    f.durationMinutes, JsonUtil.escape(f.getFormattedDuration()),
                    f.economyFare, f.businessFare, f.stops, f.isNonStop(), JsonUtil.escape(f.viaIata)));
        }
        return sb.append("]").toString();
    }

    public static String busesToJson(List<MultiModalService.BusOption> list) {
        if (list == null || list.isEmpty()) return "[]";
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        for (MultiModalService.BusOption b : list) {
            if (b == null) continue;
            if (!first) sb.append(",");
            first = false;
            sb.append(String.format(Locale.ROOT,
                    "{\"busId\":\"%s\",\"operator\":\"%s\",\"busType\":\"%s\",\"sourceCity\":\"%s\",\"destCity\":\"%s\"," +
                    "\"departure24h\":\"%s\",\"arrival24h\":\"%s\",\"durationMinutes\":%d,\"formattedDuration\":\"%s\",\"distanceKm\":%d," +
                    "\"fare\":%.2f,\"availableSeats\":%d,\"available\":%b,\"amenities\":\"%s\",\"boardingPoints\":\"%s\",\"droppingPoints\":\"%s\"}",
                    JsonUtil.escape(b.busId), JsonUtil.escape(b.operator), JsonUtil.escape(b.busType),
                    JsonUtil.escape(b.sourceCity), JsonUtil.escape(b.destCity),
                    JsonUtil.escape(b.departure24h), JsonUtil.escape(b.arrival24h),
                    b.durationMinutes, JsonUtil.escape(b.getFormattedDuration()), b.distanceKm, b.fare, b.availableSeats, b.isAvailable(),
                    JsonUtil.escape(b.amenities), JsonUtil.escape(b.boardingPoints), JsonUtil.escape(b.droppingPoints)));
        }
        return sb.append("]").toString();
    }

    public static String toJson(MultiModalService.MetroRouteResult r) {
        if (r == null) return "null";
        StringBuilder pathSb = new StringBuilder("[");
        for (int i = 0; i < r.stationPath.size(); i++) {
            if (i > 0) pathSb.append(",");
            pathSb.append("\"").append(JsonUtil.escape(r.stationPath.get(i))).append("\"");
        }
        pathSb.append("]");

        StringBuilder legsSb = new StringBuilder("[");
        for (int i = 0; i < r.legs.size(); i++) {
            MultiModalService.MetroLeg l = r.legs.get(i);
            if (i > 0) legsSb.append(",");
            legsSb.append(String.format(Locale.ROOT,
                    "{\"lineName\":\"%s\",\"fromStation\":\"%s\",\"toStation\":\"%s\",\"stops\":%d,\"minutes\":%.1f,\"formattedDuration\":\"%s\"}",
                    JsonUtil.escape(l.lineName), JsonUtil.escape(l.fromStation), JsonUtil.escape(l.toStation),
                    l.stops, l.minutes, JsonUtil.escape(l.getFormattedDuration())));
        }
        legsSb.append("]");

        return String.format(Locale.ROOT,
                "{\"city\":\"%s\",\"fromStation\":\"%s\",\"toStation\":\"%s\",\"totalStations\":%d," +
                "\"interchanges\":%d,\"directLine\":%b,\"estimatedMinutes\":%d,\"formattedDuration\":\"%s\",\"distanceKm\":%.1f,\"fare\":%.2f,\"stationPath\":%s,\"legs\":%s}",
                JsonUtil.escape(r.city), JsonUtil.escape(r.fromStation), JsonUtil.escape(r.toStation),
                r.totalStations, r.interchanges, r.isDirectLine(), r.estimatedMinutes, JsonUtil.escape(r.getFormattedDuration()),
                r.distanceKm, r.fare, pathSb, legsSb);
    }

    public static String toJson(MultiModalService.CabEstimate c) {
        if (c == null) return "null";
        return String.format(Locale.ROOT,
                "{\"fromLabel\":\"%s\",\"toLabel\":\"%s\",\"vehicleType\":\"%s\",\"distanceKm\":%.1f," +
                "\"estimatedMinutes\":%d,\"formattedDuration\":\"%s\",\"baseFare\":%.2f,\"distanceCharge\":%.2f,\"effectiveRatePerKm\":%.2f,\"totalFare\":%.2f,\"pickupType\":\"%s\"}",
                JsonUtil.escape(c.fromLabel), JsonUtil.escape(c.toLabel), JsonUtil.escape(c.vehicleType),
                c.distanceKm, c.estimatedMinutes, JsonUtil.escape(c.getFormattedDuration()),
                c.baseFare, c.distanceCharge, c.getEffectiveRatePerKm(), c.totalFare, JsonUtil.escape(c.pickupType));
    }

    public static String toJson(MultiModalService.MultiModalBooking b) {
        if (b == null) return "null";
        return String.format(Locale.ROOT,
                "{\"bookingRef\":\"%s\",\"mode\":\"%s\",\"modeBadge\":\"%s\",\"title\":\"%s\",\"source\":\"%s\",\"destination\":\"%s\"," +
                "\"travelDate\":\"%s\",\"passengerName\":\"%s\",\"fare\":%.2f,\"status\":\"%s\",\"confirmed\":%b,\"createdAt\":\"%s\"}",
                JsonUtil.escape(b.bookingRef), JsonUtil.escape(b.mode), JsonUtil.escape(b.getModeBadge()), JsonUtil.escape(b.title),
                JsonUtil.escape(b.source), JsonUtil.escape(b.destination), JsonUtil.escape(b.travelDate),
                JsonUtil.escape(b.passengerName), b.fare, JsonUtil.escape(b.status), b.isConfirmed(), JsonUtil.escape(b.createdAt));
    }

    public static String multiModalBookingsToJson(List<MultiModalService.MultiModalBooking> list) {
        if (list == null || list.isEmpty()) return "[]";
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(toJson(list.get(i)));
        }
        return sb.append("]").toString();
    }

    public static String toJson(VacationPlannerService.VacationPlan p) {
        if (p == null) return "null";
        StringBuilder roomsSb = new StringBuilder("[");
        for (int i = 0; i < p.rooms.size(); i++) {
            VacationPlannerService.HotelOption h = p.rooms.get(i);
            if (i > 0) roomsSb.append(",");
            roomsSb.append(String.format(Locale.ROOT,
                    "{\"id\":%d,\"name\":\"%s\",\"city\":\"%s\",\"location\":\"%s\",\"landmark\":\"%s\"," +
                    "\"distanceKm\":%.1f,\"starRating\":%d,\"reviewRating\":%.1f,\"reviewCount\":%d," +
                    "\"roomType\":\"%s\",\"pricePerNight\":%.2f,\"tax\":%.2f,\"totalNightlyRate\":%.2f,\"amenities\":\"%s\",\"availableRooms\":%d,\"available\":%b}",
                    h.id, JsonUtil.escape(h.name), JsonUtil.escape(h.city), JsonUtil.escape(h.location),
                    JsonUtil.escape(h.landmark), h.distanceKm, h.starRating, h.reviewRating, h.reviewCount,
                    JsonUtil.escape(h.roomType), h.pricePerNight, h.tax, h.getTotalNightlyRate(), JsonUtil.escape(h.amenities),
                    h.availableRooms, h.hasAvailableRooms()));
        }
        roomsSb.append("]");

        StringBuilder placesSb = new StringBuilder("[");
        for (int i = 0; i < p.places.size(); i++) {
            VacationPlannerService.TouristPlace tp = p.places.get(i);
            if (i > 0) placesSb.append(",");
            placesSb.append(String.format(Locale.ROOT,
                    "{\"id\":%d,\"name\":\"%s\",\"city\":\"%s\",\"state\":\"%s\",\"category\":\"%s\"," +
                    "\"significance\":\"%s\",\"rating\":%.1f,\"reviewsLakhs\":%.2f,\"entryFeeInr\":%d,\"freeEntry\":%b,\"formattedEntryFee\":\"%s\"," +
                    "\"visitHours\":%.1f,\"weeklyOff\":\"%s\",\"bestTime\":\"%s\"}",
                    tp.id, JsonUtil.escape(tp.name), JsonUtil.escape(tp.city), JsonUtil.escape(tp.state),
                    JsonUtil.escape(tp.category), JsonUtil.escape(tp.significance), tp.rating, tp.reviewsLakhs,
                    tp.entryFeeInr, tp.isFreeEntry(), JsonUtil.escape(tp.getFormattedEntryFee()),
                    tp.visitHours, JsonUtil.escape(tp.weeklyOff), JsonUtil.escape(tp.bestTime)));
        }
        placesSb.append("]");

        StringBuilder itinSb = new StringBuilder("[");
        for (int i = 0; i < p.itinerary.size(); i++) {
            VacationPlannerService.ItineraryDay d = p.itinerary.get(i);
            if (i > 0) itinSb.append(",");
            StringBuilder slotsSb = new StringBuilder("[");
            for (int j = 0; j < d.slots.size(); j++) {
                Map<String, Object> s = d.slots.get(j);
                if (j > 0) slotsSb.append(",");
                slotsSb.append(String.format(Locale.ROOT,
                        "{\"time\":\"%s\",\"place\":\"%s\",\"category\":\"%s\",\"durationHrs\":%.1f,\"entryFeeInr\":%s,\"rating\":%s}",
                        JsonUtil.escape(String.valueOf(s.get("time"))),
                        JsonUtil.escape(String.valueOf(s.get("place"))),
                        JsonUtil.escape(String.valueOf(s.get("category"))),
                        ((Number) s.get("durationHrs")).doubleValue(),
                        String.valueOf(s.get("entryFeeInr")),
                        String.valueOf(s.get("rating"))));
            }
            slotsSb.append("]");
            itinSb.append(String.format("{\"day\":%d,\"title\":\"%s\",\"slots\":%s}",
                    d.day, JsonUtil.escape(d.title), slotsSb));
        }
        itinSb.append("]");

        StringBuilder foodSb = new StringBuilder("[");
        for (int i = 0; i < p.localFoodTips.size(); i++) {
            if (i > 0) foodSb.append(",");
            foodSb.append("\"").append(JsonUtil.escape(p.localFoodTips.get(i))).append("\"");
        }
        foodSb.append("]");

        String budgetJson = mapToSimpleJson(p.budgetBreakdown);
        String transJson = mapToSimpleJson(p.transportSummary);

        return String.format(Locale.ROOT,
                "{\"sourceCity\":\"%s\",\"destCity\":\"%s\",\"destState\":\"%s\",\"destLat\":%.5f,\"destLng\":%.5f," +
                "\"days\":%d,\"travelers\":%d,\"budgetTier\":\"%s\",\"travelDate\":\"%s\",\"arrivalSummary\":\"%s\"," +
                "\"rooms\":%s,\"places\":%s,\"itinerary\":%s,\"localFoodTips\":%s,\"budget\":%s,\"transport\":%s}",
                JsonUtil.escape(p.sourceCity), JsonUtil.escape(p.destCity), JsonUtil.escape(p.destState),
                p.destLat, p.destLng, p.days, p.travelers, JsonUtil.escape(p.budgetTier),
                JsonUtil.escape(p.travelDate), JsonUtil.escape(p.arrivalSummary),
                roomsSb, placesSb, itinSb, foodSb, budgetJson, transJson);
    }

    public static String mapToSimpleJson(Map<String, Object> map) {
        if (map == null || map.isEmpty()) return "{}";
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Object> e : map.entrySet()) {
            if (!first) sb.append(",");
            first = false;
            sb.append("\"").append(JsonUtil.escape(e.getKey())).append("\":");
            Object v = e.getValue();
            if (v == null) {
                sb.append("null");
            } else if (v instanceof Number || v instanceof Boolean) {
                sb.append(v);
            } else {
                sb.append("\"").append(JsonUtil.escape(String.valueOf(v))).append("\"");
            }
        }
        return sb.append("}").toString();
    }
}
