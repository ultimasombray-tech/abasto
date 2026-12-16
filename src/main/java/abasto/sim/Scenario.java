package abasto.sim;

import abasto.model.Clinic;
import abasto.model.District;
import abasto.model.Lot;
import abasto.model.Medicine;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * A synthetic but realistic rural district (all clinic names are fictional).
 *
 * <p>It reproduces the failure seen in many public health systems: the central
 * store "pushes" a fixed monthly quota based on catchment population, not on
 * what each clinic really uses. Some clinics end up with boxes that expire on
 * the shelf while their neighbours run out.
 */
public final class Scenario {

    public static final List<Medicine> MEDICINES = List.of(
            new Medicine("OXY", "Oxytocin 10 IU (postpartum bleeding)", true, true),
            new Medicine("INS", "Human insulin 100 IU/ml", true, true),
            new Medicine("AMX", "Amoxicillin 250 mg dispersible (child pneumonia)", false, true),
            new Medicine("ORS", "Oral rehydration salts + zinc", false, true),
            new Medicine("ACT", "Artemether-lumefantrine (malaria)", false, true),
            new Medicine("MET", "Metformin 500 mg", false, false),
            new Medicine("SAL", "Salbutamol inhaler", false, false),
            new Medicine("PCM", "Paracetamol 500 mg", false, false));

    /** Average daily units for a clinic of size 1.0. */
    private static final Map<String, Double> BASE_RATE = Map.of(
            "OXY", 0.15, "INS", 0.5, "AMX", 2.5, "ORS", 2.0, "ACT", 0.4, "MET", 1.5, "SAL", 0.3, "PCM", 6.0);

    private static final String[] PLACES = {
            "Rio Arriba", "La Ensenada", "San Isidro", "Bocas del Cauce", "Puerto Nuevo", "El Guamo",
            "Tres Quebradas", "Santa Rita", "Playa Larga", "Alto Bonito", "La Victoria", "Pueblo Viejo"};

    public static final int CYCLE_DAYS = 30;

    public final District district;
    /** True average daily demand per clinic and medicine (unknown to the planner). */
    public final Map<String, Map<String, Double>> trueRate;
    /** Monthly quota the central store sends, regardless of use. */
    public final Map<String, Map<String, Integer>> quota;
    private final Random supplyRng;

    private Scenario(District district, Map<String, Map<String, Double>> trueRate,
                     Map<String, Map<String, Integer>> quota, Random supplyRng) {
        this.district = district;
        this.trueRate = trueRate;
        this.quota = quota;
        this.supplyRng = supplyRng;
    }

    public static Scenario generate(long seed, LocalDate start) {
        Random rng = new Random(seed);
        List<Clinic> clinics = new ArrayList<>();
        Map<String, Integer> offsets = new HashMap<>();
        Map<String, Map<String, Double>> rates = new HashMap<>();
        Map<String, Map<String, Integer>> quotas = new HashMap<>();
        double lat0 = 5.69;
        double lon0 = -76.65;
        for (int i = 0; i < PLACES.length; i++) {
            String id = "C%02d".formatted(i + 1);
            boolean fridge = i < 3 || rng.nextDouble() < 0.4;
            Clinic c = new Clinic(id, "Puesto de Salud " + PLACES[i],
                    lat0 + (rng.nextDouble() - 0.5) * 0.5, lon0 + (rng.nextDouble() - 0.5) * 0.5, fridge);
            clinics.add(c);
            offsets.put(id, rng.nextInt(CYCLE_DAYS));
            double size = 0.5 + 1.3 * rng.nextDouble();
            Map<String, Double> r = new HashMap<>();
            Map<String, Integer> q = new HashMap<>();
            for (Medicine m : MEDICINES) {
                double rate = m.coldChain() && !fridge ? 0 : BASE_RATE.get(m.id()) * size;
                // Push system: quota is the real need distorted by up to -45 % / +60 %.
                double distortion = 0.55 + 1.05 * rng.nextDouble();
                r.put(m.id(), rate);
                q.put(m.id(), (int) Math.round(CYCLE_DAYS * rate * distortion));
            }
            rates.put(id, r);
            quotas.put(id, q);
        }
        District d = new District(MEDICINES, clinics, offsets, CYCLE_DAYS, start);
        Scenario s = new Scenario(d, rates, quotas, new Random(seed * 7919 + 1));
        for (Clinic c : clinics) {
            for (Medicine m : MEDICINES) {
                int units = (int) Math.round(quotas.get(c.id()).get(m.id()) * (0.3 + 0.9 * rng.nextDouble()));
                c.receive(new Lot(m.id(), units, start.plusDays(20 + rng.nextInt(220))));
            }
        }
        return s;
    }

    /** The central store's delivery for one clinic: its fixed quota, some of it short-dated. */
    public List<Lot> delivery(Clinic c, LocalDate day) {
        List<Lot> lots = new ArrayList<>();
        for (Medicine m : MEDICINES) {
            int units = quota.get(c.id()).get(m.id());
            int shelf = m.coldChain() ? 45 + supplyRng.nextInt(120) : 60 + supplyRng.nextInt(300);
            lots.add(new Lot(m.id(), units, day.plusDays(shelf)));
        }
        return lots;
    }
}
