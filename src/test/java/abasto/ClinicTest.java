package abasto;

import abasto.model.Clinic;
import abasto.model.Lot;
import abasto.testing.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static abasto.testing.Assert.equal;

class ClinicTest {

    static final LocalDate DAY = LocalDate.of(2026, 3, 1);

    @Test
    void dispensesTheEarliestExpiryFirst() {
        Clinic c = new Clinic("C1", "Test", 0, 0, false);
        c.receive(new Lot("AMX", 10, DAY.plusDays(90)));
        c.receive(new Lot("AMX", 10, DAY.plusDays(10)));
        equal(4, c.dispense("AMX", 4, DAY));
        List<Lot> left = c.lots("AMX", DAY);
        equal(6, left.get(0).units());
        equal(DAY.plusDays(10), left.get(0).expiry());
    }

    @Test
    void cannotGiveWhatItDoesNotHave() {
        Clinic c = new Clinic("C1", "Test", 0, 0, false);
        c.receive(new Lot("ORS", 3, DAY.plusDays(30)));
        equal(3, c.dispense("ORS", 10, DAY));
        equal(0, c.available("ORS", DAY));
    }

    @Test
    void expiredStockIsNotAvailableAndIsCountedAsWaste() {
        Clinic c = new Clinic("C1", "Test", 0, 0, false);
        c.receive(new Lot("PCM", 50, DAY));
        c.receive(new Lot("PCM", 20, DAY.plusDays(5)));
        equal(20, c.available("PCM", DAY));
        equal(Map.of("PCM", 50), c.discardExpired(DAY));
    }

    @Test
    void historyKeepsTheLast90Days() {
        Clinic c = new Clinic("C1", "Test", 0, 0, false);
        for (int i = 0; i < 120; i++) {
            c.recordDemand("MET", i);
        }
        int[] h = c.demandHistory("MET");
        equal(90, h.length);
        equal(30, h[0]);
    }
}
