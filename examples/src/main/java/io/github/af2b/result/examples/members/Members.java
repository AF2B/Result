package io.github.af2b.result.examples.members;

import io.github.af2b.result.Result;
import io.github.af2b.result.Unit;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.stereotype.Service;

/** The members of one contract, kept in memory. */
@Service
public class Members {

  private final ConcurrentMap<String, Member> byId = new ConcurrentHashMap<>();

  /**
   * Finds a member.
   *
   * @param id the identifier
   * @return the member, or {@link MemberError.NotFound}
   */
  public Result<Member, MemberError> find(String id) {
    return Result.ofNullable(byId.get(id), () -> new MemberError.NotFound(id));
  }

  /**
   * Enrolls a member.
   *
   * @param enrollment the request
   * @return the member, or why it was not enrolled
   */
  public Result<Member, MemberError> enroll(Enrollment enrollment) {
    return enrollment.check().<MemberError>mapError(MemberError.Rejected::new).flatMap(this::add);
  }

  /**
   * Removes a member.
   *
   * @param id the identifier
   * @return a success without a value, or {@link MemberError.NotFound}
   */
  public Result<Unit, MemberError> remove(String id) {
    return Result.<Member, MemberError>ofNullable(
            byId.remove(id), () -> new MemberError.NotFound(id))
        .map(removed -> Unit.INSTANCE);
  }

  private Result<Member, MemberError> add(Member member) {
    return byId.putIfAbsent(member.id(), member) == null
        ? Result.ok(member)
        : Result.err(new MemberError.AlreadyEnrolled(member.id()));
  }
}
