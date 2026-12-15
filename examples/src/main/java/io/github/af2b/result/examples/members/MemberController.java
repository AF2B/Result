package io.github.af2b.result.examples.members;

import io.github.af2b.result.Result;
import io.github.af2b.result.Unit;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The HTTP edge: it returns results and knows nothing about status codes of errors. */
@RestController
class MemberController {

  private final Members members;

  MemberController(Members members) {
    this.members = members;
  }

  @GetMapping("/members/{id}")
  Result<Member, MemberError> find(@PathVariable("id") String id) {
    return members.find(id);
  }

  @PostMapping("/members")
  @ResponseStatus(HttpStatus.CREATED)
  Result<Member, MemberError> enroll(@RequestBody Enrollment enrollment) {
    return members.enroll(enrollment);
  }

  @DeleteMapping("/members/{id}")
  Result<Unit, MemberError> remove(@PathVariable("id") String id) {
    return members.remove(id);
  }
}
