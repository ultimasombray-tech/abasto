package abasto.forecast;

/**
 * Expected daily demand and its uncertainty.
 *
 * @param method    which model produced it ("SES" for regular demand, "SBA" for intermittent)
 * @param dailyMean expected units per day
 * @param dailySd   standard deviation of the one-day forecast error
 */
public record Forecast(String method, double dailyMean, double dailySd) {

    public static final Forecast NONE = new Forecast("none", 0, 0);

    /** Expected demand over {@code days}. */
    public double mean(int days) {
        return dailyMean * days;
    }

    /** Uncertainty over {@code days}, assuming independent days. */
    public double sd(int days) {
        return dailySd * Math.sqrt(days);
    }
}
