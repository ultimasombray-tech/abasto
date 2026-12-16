package abasto.forecast;

/** Probability of running out, and how much stock keeps that probability low. */
public final class StockoutRisk {

    private StockoutRisk() {
    }

    /** P(demand over the next {@code days} > {@code stock}), normal approximation. */
    public static double probability(Forecast f, int stock, int days) {
        double mean = f.mean(days);
        double sd = f.sd(days);
        if (sd < 1e-9) {
            return mean > stock ? 1 : 0;
        }
        return 1 - normalCdf((stock + 0.5 - mean) / sd);
    }

    /** Units needed so the chance of running out within {@code days} is at most 1 - serviceLevel. */
    public static int requiredStock(Forecast f, int days, double z) {
        return (int) Math.ceil(f.mean(days) + z * f.sd(days));
    }

    /** Standard normal CDF (Abramowitz and Stegun 7.1.26, error below 1.5e-7). */
    public static double normalCdf(double x) {
        double t = 1 / (1 + 0.3275911 * Math.abs(x) / Math.sqrt(2));
        double poly = t * (0.254829592 + t * (-0.284496736 + t * (1.421413741 + t * (-1.453152027 + t * 1.061405429))));
        double erf = 1 - poly * Math.exp(-x * x / 2);
        return x >= 0 ? (1 + erf) / 2 : (1 - erf) / 2;
    }
}
