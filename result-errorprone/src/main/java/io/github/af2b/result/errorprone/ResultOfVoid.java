package io.github.af2b.result.errorprone;

import static com.google.errorprone.BugPattern.SeverityLevel.ERROR;

import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.ParameterizedTypeTreeMatcher;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.fixes.SuggestedFixes;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.ParameterizedTypeTree;
import com.sun.source.tree.Tree;
import java.util.List;

/**
 * Reports {@code Result<Void, E>}. A result never holds {@code null}, the only value of {@code
 * Void}, so such a result can only be an error. {@code Unit} is the value of a success without a
 * value; the check offers it as the fix.
 *
 * @since 7
 */
@BugPattern(
    summary = "Result<Void, E> can never be a success: use Unit for a success without a value",
    severity = ERROR)
public final class ResultOfVoid extends BugChecker implements ParameterizedTypeTreeMatcher {

  private static final long serialVersionUID = 1L;
  private static final int VALUE = 0;

  /** Built by Error Prone. */
  public ResultOfVoid() {}

  @Override
  public Description matchParameterizedType(ParameterizedTypeTree tree, VisitorState state) {
    List<? extends Tree> arguments = tree.getTypeArguments();
    if (!ResultTypes.isResult(ASTHelpers.getType(tree.getType())) || arguments.isEmpty()) {
      return Description.NO_MATCH;
    }
    Tree value = arguments.get(VALUE);
    if (!ResultTypes.named(ASTHelpers.getType(value), "java.lang.Void")) {
      return Description.NO_MATCH;
    }
    var fix = SuggestedFix.builder();
    String unit = SuggestedFixes.qualifyType(state, fix, ResultTypes.UNIT);
    return describeMatch(value, fix.replace(value, unit).build());
  }
}
