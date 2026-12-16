package abasto.plan;

import java.time.LocalDate;

/**
 * Move {@code units} of one lot from a clinic with spare stock to one about to run out.
 *
 * @param riskBefore probability the receiver runs out before its next delivery, today
 * @param riskAfter  the same probability once this transfer (and earlier ones) arrive
 */
public record Transfer(String medicineId, String fromClinic, String toClinic, int units, LocalDate expiry,
                       double km, double riskBefore, double riskAfter) {
}
