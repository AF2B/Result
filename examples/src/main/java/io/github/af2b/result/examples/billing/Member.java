package io.github.af2b.result.examples.billing;

/**
 * A member of a contract, as billing sees it.
 *
 * @param id the identifier of the member, never a personal document
 * @param plan the plan of the member
 */
public record Member(String id, String plan) {}
