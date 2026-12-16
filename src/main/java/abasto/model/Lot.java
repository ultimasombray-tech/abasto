package abasto.model;

import java.time.LocalDate;

/** A batch of one medicine with a single expiry date. Immutable. */
public record Lot(String medicineId, int units, LocalDate expiry) {

    public Lot {
        if (units < 0) {
            throw new IllegalArgumentException("units must be >= 0");
        }
    }

    public boolean usableOn(LocalDate day) {
        return expiry.isAfter(day);
    }

    public Lot withUnits(int newUnits) {
        return new Lot(medicineId, newUnits, expiry);
    }
}
