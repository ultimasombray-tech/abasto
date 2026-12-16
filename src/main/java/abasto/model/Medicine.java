package abasto.model;

/**
 * An essential medicine tracked by the system.
 *
 * @param coldChain  must be kept at 2-8 C (only clinics with a fridge can hold it)
 * @param lifeSaving running out can cost a life; these are rescued first
 */
public record Medicine(String id, String name, boolean coldChain, boolean lifeSaving) {
}
