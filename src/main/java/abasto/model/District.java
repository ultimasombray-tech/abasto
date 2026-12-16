package abasto.model;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The clinics of one health district, the medicines they handle and the
 * central store's delivery calendar (one truck or boat per clinic every cycle).
 */
public final class District {

    private static final double EARTH_KM = 6371.0;
    /** Rivers and dirt roads: real travel distance is well above the straight line. */
    private static final double ROUTE_FACTOR = 1.4;

    private final List<Medicine> medicines;
    private final List<Clinic> clinics;
    private final Map<String, Medicine> medicineById;
    private final Map<String, Integer> deliveryOffset;
    private final int cycleDays;
    private final LocalDate start;

    public District(List<Medicine> medicines, List<Clinic> clinics, Map<String, Integer> deliveryOffset,
                    int cycleDays, LocalDate start) {
        this.medicines = List.copyOf(medicines);
        this.clinics = List.copyOf(clinics);
        this.medicineById = medicines.stream().collect(Collectors.toMap(Medicine::id, Function.identity()));
        this.deliveryOffset = Map.copyOf(deliveryOffset);
        this.cycleDays = cycleDays;
        this.start = start;
    }

    public List<Medicine> medicines() { return medicines; }
    public List<Clinic> clinics() { return clinics; }
    public Medicine medicine(String id) { return medicineById.get(id); }
    public LocalDate start() { return start; }

    private int phase(Clinic c, LocalDate day) {
        int d = (int) ChronoUnit.DAYS.between(start, day);
        return Math.floorMod(d - deliveryOffset.getOrDefault(c.id(), 0), cycleDays);
    }

    public boolean isDeliveryDay(Clinic c, LocalDate day) {
        return phase(c, day) == 0;
    }

    /** Days the clinic must last on its current stock (1..cycleDays). */
    public int daysToNextDelivery(Clinic c, LocalDate day) {
        return cycleDays - phase(c, day);
    }

    public static double routeKm(Clinic a, Clinic b) {
        double dLat = Math.toRadians(b.lat() - a.lat());
        double dLon = Math.toRadians(b.lon() - a.lon());
        double h = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(a.lat())) * Math.cos(Math.toRadians(b.lat())) * Math.pow(Math.sin(dLon / 2), 2);
        return 2 * EARTH_KM * Math.asin(Math.sqrt(h)) * ROUTE_FACTOR;
    }
}
