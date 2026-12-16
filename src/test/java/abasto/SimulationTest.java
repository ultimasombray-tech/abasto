package abasto;

import abasto.api.Json;
import abasto.sim.Simulation;
import abasto.testing.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static abasto.testing.Assert.equal;
import static abasto.testing.Assert.isTrue;

class SimulationTest {

    @Test
    void sameSeedGivesTheSameResult() {
        equal(Simulation.run(5, 90, true), Simulation.run(5, 90, true));
    }

    @Test
    void abastoCutsStockoutsInEveryDistrictTried() {
        for (long seed = 1; seed <= 5; seed++) {
            Simulation.Result today = Simulation.run(seed, 180, false);
            Simulation.Result smart = Simulation.run(seed, 180, true);
            isTrue(smart.stockoutDays() < today.stockoutDays() * 0.6,
                    "seed " + seed + ": " + today.stockoutDays() + " -> " + smart.stockoutDays());
            isTrue(smart.patientsWithoutMedicine() < today.patientsWithoutMedicine(), "seed " + seed);
        }
    }

    @Test
    void withoutAbastoThereAreNoTrips() {
        equal(0, Simulation.run(3, 120, false).trips());
    }

    @Test
    void jsonEncodesNestedValuesAndEscapes() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", "Rio \"Arriba\"\n");
        m.put("risk", 0.25);
        m.put("units", 12);
        m.put("cold", true);
        m.put("lots", List.of(1, 2));
        equal("{\"name\":\"Rio \\\"Arriba\\\"\\n\",\"risk\":0.25,\"units\":12,\"cold\":true,\"lots\":[1,2]}", Json.write(m));
    }
}
