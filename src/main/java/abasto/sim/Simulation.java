package abasto.sim;

import abasto.model.Clinic;
import abasto.model.Lot;
import abasto.model.Medicine;
import abasto.plan.Redistributor;
import abasto.plan.Transfer;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Replays the same district, with the same patients, twice: once as it works
 * today and once with Abasto reviewing stock every week.
 */
public final class Simulation {

    public static final LocalDate START = LocalDate.of(2026, 1, 1);
    /** Days of history the forecaster needs before it is trusted. */
    static final int WARM_UP_DAYS = 28;

    /** Outcome of one run. */
    public record Result(int days, int stockoutDays, int lifeSavingStockoutDays, int patientsWithoutMedicine,
                         int unitsExpired, int unitsDispensed, int trips, double km) {
    }

    private Simulation() {
    }

    public static Result run(long seed, int days, boolean withAbasto) {
        return run(Scenario.generate(seed, START), seed, days, withAbasto);
    }

    public static Result run(Scenario s, long seed, int days, boolean withAbasto) {
        Random patients = new Random(seed * 31 + 7);
        Redistributor planner = new Redistributor(Redistributor.Settings.defaults());
        int stockoutDays = 0;
        int lifeSavingDays = 0;
        int unmet = 0;
        int expired = 0;
        int dispensed = 0;
        int transfers = 0;
        double km = 0;

        for (int t = 0; t < days; t++) {
            LocalDate day = START.plusDays(t);
            for (Clinic c : s.district.clinics()) {
                expired += c.discardExpired(day).values().stream().mapToInt(Integer::intValue).sum();
                if (s.district.isDeliveryDay(c, day)) {
                    s.delivery(c, day).forEach(c::receive);
                }
                for (Medicine m : s.district.medicines()) {
                    double rate = s.trueRate.get(c.id()).get(m.id());
                    if (rate <= 0) {
                        continue;
                    }
                    int demand = poisson(rate, patients);
                    int given = c.dispense(m.id(), demand, day);
                    c.recordDemand(m.id(), demand);
                    dispensed += given;
                    if (given < demand) {
                        unmet += demand - given;
                        stockoutDays++;
                        if (m.lifeSaving()) {
                            lifeSavingDays++;
                        }
                    }
                }
            }
            if (withAbasto && t >= WARM_UP_DAYS && t % 7 == 0) {
                List<Transfer> plan = planner.plan(s.district, day);
                Redistributor.apply(s.district, plan, day);
                // One motorbike or boat per clinic pair carries every medicine on that route.
                Map<String, Double> trips = new HashMap<>();
                for (Transfer tr : plan) {
                    trips.put(tr.fromClinic() + ">" + tr.toClinic(), tr.km());
                }
                transfers += trips.size();
                km += trips.values().stream().mapToDouble(Double::doubleValue).sum();
            }
        }
        return new Result(days, stockoutDays, lifeSavingDays, unmet, expired, dispensed, transfers, km);
    }

    /** Knuth's algorithm; fine for the small daily rates of a health post. */
    static int poisson(double lambda, Random rng) {
        double limit = Math.exp(-lambda);
        double p = 1;
        int k = 0;
        do {
            k++;
            p *= rng.nextDouble();
        } while (p > limit);
        return k - 1;
    }

    /** Units in date across the district (for sanity checks). */
    static int totalStock(Scenario s, LocalDate day) {
        int total = 0;
        for (Clinic c : s.district.clinics()) {
            for (Medicine m : s.district.medicines()) {
                total += c.lots(m.id(), day).stream().mapToInt(Lot::units).sum();
            }
        }
        return total;
    }
}
