package abasto.plan;

import abasto.forecast.DemandForecaster;
import abasto.forecast.Forecast;
import abasto.forecast.StockoutRisk;
import abasto.model.Clinic;
import abasto.model.District;
import abasto.model.Medicine;

import java.time.LocalDate;

/**
 * Where one clinic stands on one medicine today.
 *
 * @param risk     probability of running out before the next delivery arrives
 * @param shortage units missing to bring that risk down to the target (0 if fine)
 * @param spare    units it can give away and still be very safe itself
 */
public record Assessment(Clinic clinic, Medicine medicine, int stock, int daysToDelivery, Forecast forecast,
                         double risk, int shortage, int spare) {

    public static Assessment of(District d, Clinic c, Medicine m, LocalDate today, Redistributor.Settings s) {
        int stock = c.available(m.id(), today);
        int days = d.daysToNextDelivery(c, today);
        Forecast f = DemandForecaster.fit(c.demandHistory(m.id()));
        double risk = StockoutRisk.probability(f, stock, days);
        int target = StockoutRisk.requiredStock(f, days, s.receiverZ());
        int keep = StockoutRisk.requiredStock(f, days, s.donorZ());
        return new Assessment(c, m, stock, days, f, risk, Math.max(0, target - stock), Math.max(0, stock - keep));
    }

    /** Clinics without a fridge cannot hold cold-chain medicines at all. */
    public boolean canHold() {
        return !medicine.coldChain() || clinic.hasFridge();
    }
}
