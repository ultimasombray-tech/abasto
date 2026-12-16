package abasto.forecast;

/**
 * Picks the right forecasting model for each medicine at each clinic.
 *
 * <p>Small rural clinics see "lumpy" demand: no malaria treatment for days, then three
 * at once. Ordinary averages handle that badly, so demand is classified first
 * (Syntetos-Boylan rule, average inter-demand interval > 1.32):
 * <ul>
 *   <li>regular demand: Simple Exponential Smoothing (SES)</li>
 *   <li>intermittent demand: Croston's method with the Syntetos-Boylan bias correction (SBA)</li>
 * </ul>
 * The forecast error is measured on the clinic's own history, one step ahead, so the
 * safety stock adapts to how predictable each clinic really is.
 */
public final class DemandForecaster {

    static final double INTERMITTENT_ADI = 1.32;
    static final double SES_ALPHA = 0.2;
    static final double CROSTON_ALPHA = 0.1;

    private DemandForecaster() {
    }

    public static Forecast fit(int[] history) {
        int n = history.length;
        int nonZero = 0;
        for (int v : history) {
            if (v > 0) {
                nonZero++;
            }
        }
        if (n == 0 || nonZero == 0) {
            return Forecast.NONE;
        }
        double adi = (double) n / nonZero;
        return adi > INTERMITTENT_ADI ? sba(history) : ses(history);
    }

    static Forecast ses(int[] h) {
        double level = h[0];
        double sse = 0;
        for (int t = 1; t < h.length; t++) {
            double err = h[t] - level;
            sse += err * err;
            level += SES_ALPHA * err;
        }
        return new Forecast("SES", level, errorSd(sse, h.length - 1, level));
    }

    static Forecast sba(int[] h) {
        int first = 0;
        while (h[first] == 0) {
            first++;
        }
        // Start from the history's averages rather than the first event alone, so a
        // short history does not lock in a misleading first interval.
        int events = 0;
        double total = 0;
        for (int v : h) {
            if (v > 0) {
                events++;
                total += v;
            }
        }
        double size = total / events;
        double interval = (double) h.length / events;
        int sinceLast = 1;
        double sse = 0;
        int count = 0;
        double correction = 1 - CROSTON_ALPHA / 2;
        for (int t = first + 1; t < h.length; t++) {
            double forecast = correction * size / interval;
            double err = h[t] - forecast;
            sse += err * err;
            count++;
            if (h[t] > 0) {
                size += CROSTON_ALPHA * (h[t] - size);
                interval += CROSTON_ALPHA * (sinceLast - interval);
                sinceLast = 1;
            } else {
                sinceLast++;
            }
        }
        double mean = correction * size / interval;
        return new Forecast("SBA", mean, errorSd(sse, count, mean));
    }

    /** RMSE of past errors; falls back to a Poisson guess when history is too short. */
    private static double errorSd(double sse, int count, double mean) {
        double poisson = Math.sqrt(Math.max(mean, 0));
        return count >= 7 ? Math.max(Math.sqrt(sse / count), 0.5 * poisson) : poisson;
    }
}
