package abasto;

import abasto.forecast.DemandForecaster;
import abasto.forecast.StockoutRisk;
import abasto.model.Clinic;
import abasto.model.District;
import abasto.model.Lot;
import abasto.model.Medicine;
import abasto.plan.Redistributor;
import abasto.plan.Transfer;
import abasto.testing.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static abasto.testing.Assert.equal;
import static abasto.testing.Assert.isTrue;

class RedistributorTest {

    static final LocalDate DAY = LocalDate.of(2026, 3, 1);
    static final Medicine AMX = new Medicine("AMX", "Amoxicillin", false, true);
    static final Medicine INS = new Medicine("INS", "Insulin", true, true);
    final Redistributor planner = new Redistributor(Redistributor.Settings.defaults());

    /** Two clinics ~10 km apart, both delivered on day 0 of a 30-day cycle (so 30 days to go). */
    static District district(Clinic... clinics) {
        Map<String, Integer> offsets = new java.util.HashMap<>();
        for (Clinic c : clinics) {
            offsets.put(c.id(), 0);
        }
        return new District(List.of(AMX, INS), List.of(clinics), offsets, 30, DAY);
    }

    static Clinic clinic(String id, double lat, boolean fridge, String med, int perDay, int stock, int shelfDays) {
        Clinic c = new Clinic(id, id, lat, 0, fridge);
        for (int i = 0; i < 60; i++) {
            c.recordDemand(med, perDay);
        }
        c.receive(new Lot(med, stock, DAY.plusDays(shelfDays)));
        return c;
    }

    @Test
    void movesStockFromTheClinicWithSpareToTheOneRunningOut() {
        Clinic rich = clinic("RICH", 0.00, false, "AMX", 2, 400, 200);
        Clinic poor = clinic("POOR", 0.07, false, "AMX", 2, 5, 200);
        List<Transfer> plan = planner.plan(district(rich, poor), DAY);
        isTrue(!plan.isEmpty(), "expected a transfer");
        Transfer t = plan.get(0);
        equal("RICH", t.fromClinic());
        equal("POOR", t.toClinic());
        isTrue(t.riskBefore() > 0.99 && t.riskAfter() < 0.05, t.toString());
    }

    @Test
    void donorKeepsAStricterSafetyStockForItself() {
        Clinic rich = clinic("RICH", 0.00, false, "AMX", 2, 75, 200);
        Clinic poor = clinic("POOR", 0.07, false, "AMX", 2, 0, 200);
        District d = district(rich, poor);
        int given = planner.plan(d, DAY).stream().mapToInt(Transfer::units).sum();
        int keep = StockoutRisk.requiredStock(DemandForecaster.fit(rich.demandHistory("AMX")), 30, 2.33);
        isTrue(75 - given >= keep, "donor left with " + (75 - given) + ", needs " + keep);
    }

    @Test
    void coldChainMedicinesOnlyGoToClinicsWithAFridge() {
        Clinic rich = clinic("RICH", 0.00, true, "INS", 1, 300, 200);
        Clinic noFridge = clinic("WARM", 0.05, false, "INS", 1, 0, 200);
        Clinic fridge = clinic("COLD", 0.09, true, "INS", 1, 0, 200);
        List<Transfer> plan = planner.plan(district(rich, noFridge, fridge), DAY);
        isTrue(plan.stream().noneMatch(t -> t.toClinic().equals("WARM")), plan.toString());
        isTrue(plan.stream().anyMatch(t -> t.toClinic().equals("COLD")), plan.toString());
    }

    @Test
    void neverSendsMoreThanTheReceiverCanUseBeforeExpiry() {
        Clinic rich = clinic("RICH", 0.00, false, "AMX", 1, 500, 12); // lots expire in 12 days
        Clinic poor = clinic("POOR", 0.07, false, "AMX", 2, 0, 200);
        int sent = planner.plan(district(rich, poor), DAY).stream().mapToInt(Transfer::units).sum();
        isTrue(sent <= 2 * 12, "sent " + sent + " units that expire in 12 days to a clinic using 2/day");
    }

    @Test
    void ignoresClinicsTooFarAway() {
        Clinic rich = clinic("RICH", 0.0, false, "AMX", 2, 400, 200);
        Clinic remote = clinic("FAR", 1.5, false, "AMX", 2, 0, 200); // ~230 km by river
        equal(List.of(), planner.plan(district(rich, remote), DAY));
    }

    @Test
    void applyingAPlanMovesUnitsWithoutCreatingAny() {
        Clinic rich = clinic("RICH", 0.00, false, "AMX", 2, 400, 200);
        Clinic poor = clinic("POOR", 0.07, false, "AMX", 2, 5, 200);
        District d = district(rich, poor);
        int before = rich.available("AMX", DAY) + poor.available("AMX", DAY);
        List<Transfer> plan = planner.plan(d, DAY);
        Redistributor.apply(d, plan, DAY);
        int after = rich.available("AMX", DAY) + poor.available("AMX", DAY);
        equal(before, after);
        equal(5 + plan.stream().mapToInt(Transfer::units).sum(), poor.available("AMX", DAY));
    }
}
