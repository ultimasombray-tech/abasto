package abasto.api;

import abasto.model.Clinic;
import abasto.model.District;
import abasto.plan.Assessment;
import abasto.plan.Redistributor;
import abasto.plan.Transfer;
import abasto.sim.Scenario;
import abasto.sim.Simulation;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * JSON API + dashboard on the JDK's built-in HTTP server, one virtual thread per request.
 * The district is simulated forward {@link #DAYS_ELAPSED} days (as it works today) so the
 * dashboard opens on a realistic morning with real risks to act on.
 */
public final class Server {

    static final int DAYS_ELAPSED = 75;

    private final District district;
    private final LocalDate today;
    private final Redistributor planner = new Redistributor(Redistributor.Settings.defaults());
    private final long seed;

    Server(long seed) {
        this.seed = seed;
        Scenario s = Scenario.generate(seed, Simulation.START);
        Simulation.run(s, seed, DAYS_ELAPSED, false);
        this.district = s.district;
        this.today = Simulation.START.plusDays(DAYS_ELAPSED);
    }

    public static void start(int port, long seed) throws IOException {
        Server app = new Server(seed);
        HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        http.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        http.createContext("/api/status", ex -> send(ex, 200, "application/json", Json.write(app.status())));
        http.createContext("/api/plan", ex -> send(ex, 200, "application/json", Json.write(app.plan())));
        http.createContext("/api/backtest", ex -> send(ex, 200, "application/json", Json.write(app.backtest(10))));
        http.createContext("/", ex -> {
            if (!ex.getRequestURI().getPath().equals("/")) {
                send(ex, 404, "text/plain", "not found");
                return;
            }
            try (InputStream in = Server.class.getResourceAsStream("/web/index.html")) {
                String html = in == null ? "dashboard missing: copy src/main/resources to the classpath"
                        : new String(in.readAllBytes(), StandardCharsets.UTF_8);
                send(ex, 200, "text/html; charset=utf-8", html);
            }
        });
        http.start();
        System.out.printf("abasto dashboard on http://127.0.0.1:%d  (district seed %d, day %s)%n", port, seed, app.today);
    }

    Map<String, Object> status() {
        List<Object> clinics = new ArrayList<>();
        for (Clinic c : district.clinics()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", c.id());
            row.put("name", c.name());
            row.put("lat", c.lat());
            row.put("lon", c.lon());
            row.put("fridge", c.hasFridge());
            row.put("daysToDelivery", district.daysToNextDelivery(c, today));
            clinics.add(row);
        }
        List<Object> cells = new ArrayList<>();
        for (Assessment a : planner.assess(district, today)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("clinic", a.clinic().id());
            m.put("medicine", a.medicine().id());
            m.put("stock", a.stock());
            m.put("risk", a.risk());
            m.put("dailyDemand", a.forecast().dailyMean());
            m.put("method", a.forecast().method());
            m.put("shortage", a.shortage());
            m.put("spare", a.spare());
            cells.add(m);
        }
        List<Object> meds = district.medicines().stream()
                .map(m -> (Object) Map.of("id", m.id(), "name", m.name(), "cold", m.coldChain(), "lifeSaving", m.lifeSaving()))
                .toList();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("today", today.toString());
        out.put("medicines", meds);
        out.put("clinics", clinics);
        out.put("cells", cells);
        return out;
    }

    List<Object> plan() {
        List<Object> out = new ArrayList<>();
        for (Transfer t : planner.plan(district, today)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("medicine", t.medicineId());
            m.put("from", t.fromClinic());
            m.put("to", t.toClinic());
            m.put("units", t.units());
            m.put("expiry", t.expiry().toString());
            m.put("km", t.km());
            m.put("riskBefore", t.riskBefore());
            m.put("riskAfter", t.riskAfter());
            out.add(m);
        }
        return out;
    }

    Map<String, Object> backtest(int runs) {
        double[] base = new double[4];
        double[] smart = new double[4];
        double trips = 0;
        for (int i = 0; i < runs; i++) {
            Simulation.Result b = Simulation.run(seed + i, 180, false);
            Simulation.Result a = Simulation.run(seed + i, 180, true);
            accumulate(base, b, runs);
            accumulate(smart, a, runs);
            trips += (double) a.trips() / runs;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("days", 180);
        out.put("districts", runs);
        out.put("today", toMap(base));
        out.put("abasto", toMap(smart));
        out.put("tripsPerDistrict", trips);
        return out;
    }

    private static void accumulate(double[] acc, Simulation.Result r, int runs) {
        acc[0] += (double) r.stockoutDays() / runs;
        acc[1] += (double) r.lifeSavingStockoutDays() / runs;
        acc[2] += (double) r.patientsWithoutMedicine() / runs;
        acc[3] += (double) r.unitsExpired() / runs;
    }

    private static Map<String, Object> toMap(double[] v) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("stockoutDays", v[0]);
        m.put("lifeSavingStockoutDays", v[1]);
        m.put("patientsWithoutMedicine", v[2]);
        m.put("unitsExpired", v[3]);
        return m;
    }

    private static void send(HttpExchange ex, int code, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", type);
        ex.sendResponseHeaders(code, bytes.length);
        try (var os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }
}
