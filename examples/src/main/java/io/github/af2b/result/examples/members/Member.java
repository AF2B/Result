package io.github.af2b.result.examples.members;

import java.time.LocalDate;

/**
 * A member of a contract.
 *
 * @param id the identifier of the member, never a personal document
 * @param plan the plan of the member
 * @param startsOn the first day of coverage
 */
public record Member(String id, String plan, LocalDate startsOn) {}
