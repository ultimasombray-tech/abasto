package abasto;

import abasto.api.Server;
import abasto.sim.Simulation;

import java.util.Locale;

/** Command line entry point. */
public final class Main {

    private static final String HELP = """
            abasto - stop essential-medicine stock-outs in rural clinics

            USAGE:
              java -cp out abasto.Main backtest [--seed N] [--days N] [--runs N]
              java -cp out abasto.Main serve    [--port 8080] [--seed N]
            """;

    private Main() {
    }

    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.US);
        String cmd = args.length > 0 ? args[0] : "help";
        long seed = Long.parseLong(option(args, "--seed", "42"));
        switch (cmd) {
            case "backtest" -> backtest(seed, Integer.parseInt(option(args, "--days", "180")),
                    Integer.parseInt(option(args, "--runs", "20")));
            case "serve" -> Server.start(Integer.parseInt(option(args, "--port", "8080")), seed);
            default -> System.out.print(HELP);
        }
    }

    private static void backtest(long seed, int days, int runs) {
        long t0 = System.nanoTime();
        int[] base = new int[5];
        int[] smart = new int[5];
        int transfers = 0;
        double km = 0;
        for (int i = 0; i < runs; i++) {
            Simulation.Result b = Simulation.run(seed + i, days, false);
            Simulation.Result a = Simulation.run(seed + i, days, true);
            add(base, b);
            add(smart, a);
            transfers += a.trips();
            km += a.km();
        }
        double ms = (System.nanoTime() - t0) / 1e6;
        System.out.printf("%nabasto backtest: %d districts x 12 clinics x 8 medicines x %d days (%.0f ms)%n%n", runs, days, ms);
        System.out.printf("%-42s %12s %12s %9s%n", "per district, per " + days + " days", "today", "with abasto", "change");
        row("Clinic-days out of stock", base[0], smart[0], runs);
        row("  ...of a life-saving medicine", base[1], smart[1], runs);
        row("Patients sent home without medicine", base[2], smart[2], runs);
        row("Units thrown away (expired)", base[3], smart[3], runs);
        row("Units dispensed to patients", base[4], smart[4], runs);
        System.out.printf("%nCost of the fix: %.0f trips between neighbouring clinics, %.0f km per district (%.1f km per patient helped).%n",
                (double) transfers / runs, km / runs, km / Math.max(1, base[2] - smart[2]));
    }

    private static void add(int[] acc, Simulation.Result r) {
        acc[0] += r.stockoutDays();
        acc[1] += r.lifeSavingStockoutDays();
        acc[2] += r.patientsWithoutMedicine();
        acc[3] += r.unitsExpired();
        acc[4] += r.unitsDispensed();
    }

    private static void row(String label, int before, int after, int runs) {
        double change = before == 0 ? 0 : 100.0 * (after - before) / before;
        System.out.printf("%-42s %12.0f %12.0f %+8.0f%%%n", label, (double) before / runs, (double) after / runs, change);
    }

    private static String option(String[] args, String name, String fallback) {
        for (int i = 0; i < args.length - 1; i++) {
            if (args[i].equals(name)) {
                return args[i + 1];
            }
        }
        return fallback;
    }
}
