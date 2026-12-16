package abasto.plan;

import abasto.forecast.StockoutRisk;
import abasto.model.Clinic;
import abasto.model.District;
import abasto.model.Lot;
import abasto.model.Medicine;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Plans transfers between neighbouring clinics so that nobody runs out while
 * the clinic down the river has boxes it will never use.
 *
 * <p>Rules, all enforced:
 * <ol>
 *   <li>Life-saving medicines first, then the clinic with the highest risk.</li>
 *   <li>A donor never drops below the stock it needs at a stricter service level than the receiver's.</li>
 *   <li>Cold-chain medicines only go to clinics with a fridge.</li>
 *   <li>Lots move First-Expiry-First-Out, but never more units than the receiver can use before they expire,
 *       so short-dated boxes end up where they will actually be used instead of in the bin.</li>
 *   <li>Closest donor first, within a maximum distance.</li>
 * </ol>
 */
public final class Redistributor {

    /**
     * @param receiverZ    service level the receiver is topped up to (1.65 = 95 %)
     * @param donorZ       service level the donor keeps for itself (2.33 = 99 %)
     * @param minRiskToAct ignore risks below this
     * @param maxKm        longest trip worth making
     * @param minUnits     smallest transfer worth a trip
     */
    public record Settings(double receiverZ, double donorZ, double minRiskToAct, double maxKm, int minUnits) {
        public static Settings defaults() {
            return new Settings(1.65, 2.33, 0.25, 90, 3);
        }
    }

    private final Settings settings;

    public Redistributor(Settings settings) {
        this.settings = settings;
    }

    public Settings settings() {
        return settings;
    }

    public List<Assessment> assess(District d, LocalDate today) {
        List<Assessment> out = new ArrayList<>();
        for (Clinic c : d.clinics()) {
            for (Medicine m : d.medicines()) {
                Assessment a = Assessment.of(d, c, m, today, settings);
                if (a.canHold()) {
                    out.add(a);
                }
            }
        }
        return out;
    }

    public List<Transfer> plan(District d, LocalDate today) {
        List<Assessment> all = assess(d, today);
        List<Transfer> transfers = new ArrayList<>();
        for (Medicine m : d.medicines().stream().sorted(Comparator.comparing(Medicine::lifeSaving).reversed()).toList()) {
            List<Assessment> forMed = all.stream().filter(a -> a.medicine().equals(m)).toList();
            List<Assessment> receivers = forMed.stream()
                    .filter(a -> a.risk() >= settings.minRiskToAct() && a.shortage() > 0)
                    .sorted(Comparator.comparingDouble(Assessment::risk).reversed())
                    .toList();
            if (receivers.isEmpty()) {
                continue;
            }
            List<Donor> donors = forMed.stream().filter(a -> a.spare() > 0).map(a -> new Donor(a, today)).toList();
            for (Assessment r : receivers) {
                transfers.addAll(fill(r, donors, today));
            }
        }
        return transfers;
    }

    private List<Transfer> fill(Assessment r, List<Donor> donors, LocalDate today) {
        List<Transfer> out = new ArrayList<>();
        int need = r.shortage();
        int received = 0;
        List<Donor> nearby = donors.stream()
                .filter(dn -> dn.a.clinic() != r.clinic() && dn.spareLeft > 0)
                .filter(dn -> District.routeKm(dn.a.clinic(), r.clinic()) <= settings.maxKm())
                .sorted(Comparator.comparingDouble(dn -> District.routeKm(dn.a.clinic(), r.clinic())))
                .toList();
        for (Donor dn : nearby) {
            double km = District.routeKm(dn.a.clinic(), r.clinic());
            for (int i = 0; i < dn.lots.size() && need > 0 && dn.spareLeft > 0; i++) {
                Lot lot = dn.lots.get(i);
                int left = dn.lotLeft[i];
                if (left == 0) {
                    continue;
                }
                long shelfDays = ChronoUnit.DAYS.between(today, lot.expiry());
                int usable = (int) Math.floor(r.forecast().dailyMean() * shelfDays) - received;
                int give = Math.min(Math.min(need, dn.spareLeft), Math.min(left, usable));
                if (give < Math.min(settings.minUnits(), need)) {
                    continue;
                }
                dn.lotLeft[i] -= give;
                dn.spareLeft -= give;
                need -= give;
                received += give;
                double after = StockoutRisk.probability(r.forecast(), r.stock() + received, r.daysToDelivery());
                out.add(new Transfer(r.medicine().id(), dn.a.clinic().id(), r.clinic().id(), give, lot.expiry(),
                        Math.round(km * 10) / 10.0, r.risk(), after));
            }
            if (need == 0) {
                break;
            }
        }
        return out;
    }

    /** Executes transfers: stock leaves the donor (FEFO) and arrives at the receiver. */
    public static void apply(District d, List<Transfer> transfers, LocalDate today) {
        for (Transfer t : transfers) {
            Clinic from = find(d, t.fromClinic());
            Clinic to = find(d, t.toClinic());
            for (Lot lot : from.take(t.medicineId(), t.units(), today, t.expiry())) {
                to.receive(lot);
            }
        }
    }

    private static Clinic find(District d, String id) {
        return d.clinics().stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow();
    }

    /** A donor's spare stock, tracked while planning several transfers from it. */
    private static final class Donor {
        final Assessment a;
        final List<Lot> lots;
        final int[] lotLeft;
        int spareLeft;

        Donor(Assessment a, LocalDate today) {
            this.a = a;
            this.lots = a.clinic().lots(a.medicine().id(), today);
            this.lotLeft = lots.stream().mapToInt(Lot::units).toArray();
            this.spareLeft = a.spare();
        }
    }
}
