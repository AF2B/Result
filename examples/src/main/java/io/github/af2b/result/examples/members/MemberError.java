package io.github.af2b.result.examples.members;

import io.github.af2b.result.NonEmptyList;

/** Why a request about a member fails. */
public sealed interface MemberError {

  /**
   * No member has the identifier.
   *
   * @param id the identifier
   */
  record NotFound(String id) implements MemberError {}

  /**
   * A member already has the identifier.
   *
   * @param id the identifier
   */
  record AlreadyEnrolled(String id) implements MemberError {}

  /**
   * The enrollment has invalid fields.
   *
   * @param violations every invalid field
   */
  record Rejected(NonEmptyList<Violation> violations) implements MemberError {}
}
