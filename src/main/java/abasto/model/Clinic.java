package abasto.model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * A rural health post: its stock (as expiry-dated lots) and the demand it has seen.
 * Stock is always dispensed First-Expiry-First-Out.
 */
public final class Clinic {

    private static final int HISTORY_DAYS = 90;

    private final String id;
    private final String name;
    private final double lat;
    private final double lon;
    private final boolean hasFridge;
    private final Map<String, List<Lot>> stock = new HashMap<>();
    private final Map<String, List<Integer>> demandHistory = new HashMap<>();

    public Clinic(String id, String name, double lat, double lon, boolean hasFridge) {
        this.id = id;
        this.name = name;
        this.lat = lat;
        this.lon = lon;
        this.hasFridge = hasFridge;
    }

    public String id() { return id; }
    public String name() { return name; }
    public double lat() { return lat; }
    public double lon() { return lon; }
    public boolean hasFridge() { return hasFridge; }

    public void receive(Lot lot) {
        if (lot.units() == 0) {
            return;
        }
        List<Lot> lots = stock.computeIfAbsent(lot.medicineId(), k -> new ArrayList<>());
        lots.add(lot);
        lots.sort(Comparator.comparing(Lot::expiry));
    }

    /** Units that are still in date on {@code day}. */
    public int available(String medicineId, LocalDate day) {
        return lots(medicineId).stream().filter(l -> l.usableOn(day)).mapToInt(Lot::units).sum();
    }

    /** Lots in date on {@code day}, earliest expiry first (read-only copy). */
    public List<Lot> lots(String medicineId, LocalDate day) {
        return lots(medicineId).stream().filter(l -> l.usableOn(day)).toList();
    }

    private List<Lot> lots(String medicineId) {
        return stock.getOrDefault(medicineId, List.of());
    }

    /** Gives out up to {@code wanted} units, oldest expiry first. Returns units actually given. */
    public int dispense(String medicineId, int wanted, LocalDate day) {
        return take(medicineId, wanted, day, LocalDate.MAX).stream().mapToInt(Lot::units).sum();
    }

    /**
     * Removes up to {@code wanted} in-date units whose expiry is not after {@code latestExpiry},
     * oldest expiry first, and returns them as lots (used for transfers).
     */
    public List<Lot> take(String medicineId, int wanted, LocalDate day, LocalDate latestExpiry) {
        List<Lot> taken = new ArrayList<>();
        List<Lot> lots = stock.get(medicineId);
        if (lots == null || wanted <= 0) {
            return taken;
        }
        int left = wanted;
        for (int i = 0; i < lots.size() && left > 0; i++) {
            Lot lot = lots.get(i);
            if (!lot.usableOn(day) || lot.expiry().isAfter(latestExpiry)) {
                continue;
            }
            int n = Math.min(left, lot.units());
            taken.add(lot.withUnits(n));
            lots.set(i, lot.withUnits(lot.units() - n));
            left -= n;
        }
        lots.removeIf(l -> l.units() == 0);
        return taken;
    }

    /** Throws away expired lots. Returns units wasted per medicine. */
    public Map<String, Integer> discardExpired(LocalDate day) {
        Map<String, Integer> wasted = new HashMap<>();
        for (var e : stock.entrySet()) {
            for (Iterator<Lot> it = e.getValue().iterator(); it.hasNext(); ) {
                Lot lot = it.next();
                if (!lot.usableOn(day)) {
                    wasted.merge(e.getKey(), lot.units(), Integer::sum);
                    it.remove();
                }
            }
        }
        return wasted;
    }

    /** Records how many units patients needed today (including what could not be given). */
    public void recordDemand(String medicineId, int units) {
        List<Integer> h = demandHistory.computeIfAbsent(medicineId, k -> new ArrayList<>());
        h.add(units);
        if (h.size() > HISTORY_DAYS) {
            h.removeFirst();
        }
    }

    public int[] demandHistory(String medicineId) {
        return demandHistory.getOrDefault(medicineId, List.of()).stream().mapToInt(Integer::intValue).toArray();
    }
}
