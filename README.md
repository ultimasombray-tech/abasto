# Abasto · no rural clinic should run out of essential medicines

![Abasto dashboard](docs/preview.png)

**Around two billion people lack reliable access to essential medicines.** In many public health systems the central store *pushes* a fixed monthly quota to each rural health post, based on population rather than on what the post actually uses. The result is the same everywhere: one clinic runs out of oxytocin or amoxicillin while the clinic 20 km down the river throws the same medicine away when it expires.

Abasto is a **Java 21 service with zero third-party dependencies** that forecasts each clinic's demand for each medicine, computes the probability of running out before the next delivery, and plans transfers between neighbouring clinics **before** the stock-out happens.

## Results

Backtest: the same district, the same patients, the same deliveries, replayed with and without Abasto (20 districts × 12 clinics × 8 WHO essential medicines × 180 days, 373 ms on a laptop):

| per district, per 180 days | today | with Abasto | change |
|---|---:|---:|---:|
| Clinic-days out of stock | 909 | **192** | **−79 %** |
| …of a life-saving medicine | 481 | **108** | −78 % |
| Patients sent home without medicine | 2,850 | **549** | **−81 %** |
| Units thrown away (expired) | 106 | 94 | −11 % |
| Units dispensed to patients | 29,767 | 32,068 | +8 % |

The cost: about 270 trips between neighbouring clinics per district in six months, or 3.2 km travelled per patient who got their medicine.

```bash
java -cp out abasto.Main backtest --runs 20 --days 180
```

## How it works

- **Forecasting that fits small clinics** (`forecast/`). A rural post sees "lumpy" demand: no malaria treatment for days, then three at once. Each series is classified with the Syntetos-Boylan rule (average inter-demand interval > 1.32): regular demand uses **simple exponential smoothing**, intermittent demand uses **Croston's method with the SBA bias correction**. The forecast error is measured one step ahead on the clinic's own history, so safety stock adapts to how predictable each clinic really is.
- **Risk** (`StockoutRisk`): P(demand until the next delivery > stock), normal approximation with an Abramowitz-Stegun CDF (no math library needed).
- **Redistribution** (`plan/Redistributor`). Rules, each covered by a test:
  1. Life-saving medicines first, then the clinic at highest risk.
  2. A donor never drops below the stock it needs at a **99 %** service level; the receiver is topped up to 95 %.
  3. Cold-chain medicines (oxytocin, insulin) only go to clinics with a fridge.
  4. Lots move **first-expiry-first-out**, but never more units than the receiver can use before they expire, so short-dated boxes end up where they will be used instead of in the bin.
  5. Closest donor first, within 90 km by road or river, and no trip for fewer than 3 units.
- **Simulation** (`sim/`): Poisson daily demand, monthly push deliveries with a ±50 % allocation error, staggered delivery calendars, expiry-dated lots.
- **API + dashboard** (`api/`): the JDK's built-in `HttpServer` running **one virtual thread per request**, a small JSON encoder using pattern-matching `switch`, and a risk heat-map dashboard.

## Run it

Only a JDK 21+ is needed.

```powershell
./build.ps1                                   # Windows: compile + run the 21 tests
```
```bash
sh build.sh                                   # macOS / Linux (set CLASSPATH_SEP=";" under Git Bash)
java -cp out abasto.Main serve --port 8080    # dashboard at http://127.0.0.1:8080
java -cp out abasto.Main backtest
```

API: `GET /api/status` (risk per clinic and medicine), `GET /api/plan` (this week's transfers), `GET /api/backtest`.

The tests use a ~60-line reflection-based runner (`src/test/java/abasto/testing`) instead of JUnit, so the project builds with nothing but `javac`.

## Limits

The district is simulated (fictional clinic names, demand rates of a plausible size), so the backtest shows how the method behaves, not field results. Transfers are assumed to arrive the same day. Natural next steps: read real consumption from DHIS2 or a pharmacy system, and recommend better monthly quotas to the central store as well as transfers.

---

### En español

**Abasto** predice cuándo un puesto de salud rural se va a quedar sin un medicamento esencial y planea traslados desde los puestos vecinos que tienen de sobra, antes de que pase. Usa suavizamiento exponencial y Croston-SBA para la demanda intermitente, respeta la cadena de frío y manda primero los lotes que vencen antes. En la simulación reduce un 79 % los días sin medicamento y un 81 % los pacientes que se van sin tratamiento. Está hecho en Java 21 (records, pattern matching, hilos virtuales), sin librerías externas.
