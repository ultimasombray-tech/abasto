package abasto;

import abasto.forecast.DemandForecaster;
import abasto.forecast.Forecast;
import abasto.forecast.StockoutRisk;
import abasto.testing.Test;

import static abasto.testing.Assert.equal;
import static abasto.testing.Assert.isTrue;
import static abasto.testing.Assert.near;

class ForecastTest {

    @Test
    void steadyDemandUsesExponentialSmoothing() {
        int[] h = new int[60];
        java.util.Arrays.fill(h, 5);
        Forecast f = DemandForecaster.fit(h);
        equal("SES", f.method());
        near(5.0, f.dailyMean(), 1e-9);
    }

    @Test
    void lumpyDemandUsesCrostonSba() {
        int[] h = new int[60];
        for (int i = 0; i < 60; i += 6) {
            h[i] = 6; // six units every six days -> one per day on average
        }
        Forecast f = DemandForecaster.fit(h);
        equal("SBA", f.method());
        // SBA deliberately shades Croston down by (1 - alpha/2) = 0.95
        near(0.95, f.dailyMean(), 0.06);
    }

    @Test
    void noHistoryMeansNoDemand() {
        equal(Forecast.NONE, DemandForecaster.fit(new int[0]));
        equal(Forecast.NONE, DemandForecaster.fit(new int[30]));
    }

    @Test
    void forecastFollowsARise() {
        int[] h = new int[60];
        for (int i = 0; i < 60; i++) {
            h[i] = i < 40 ? 2 : 8;
        }
        isTrue(DemandForecaster.fit(h).dailyMean() > 6, "should track the new level");
    }

    @Test
    void normalCdfMatchesTables() {
        near(0.5, StockoutRisk.normalCdf(0), 1e-7);
        near(0.95, StockoutRisk.normalCdf(1.645), 1e-3);
        near(0.0228, StockoutRisk.normalCdf(-2), 1e-3);
    }

    @Test
    void riskFallsAsStockRises() {
        Forecast f = new Forecast("SES", 2, 1);
        double low = StockoutRisk.probability(f, 10, 10);
        double mid = StockoutRisk.probability(f, 20, 10);
        double high = StockoutRisk.probability(f, 40, 10);
        isTrue(low > 0.9 && mid > 0.3 && mid < 0.7 && high < 0.001, low + " " + mid + " " + high);
    }

    @Test
    void requiredStockHitsTheServiceLevel() {
        Forecast f = new Forecast("SES", 3, 1.5);
        int units = StockoutRisk.requiredStock(f, 14, 1.65);
        isTrue(StockoutRisk.probability(f, units, 14) <= 0.05, "95 % service level");
    }
}
