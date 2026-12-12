package io.github.af2b.result.errorprone;

import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;

import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.SwitchExpressionTreeMatcher;
import com.google.errorprone.bugpatterns.BugChecker.SwitchTreeMatcher;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.CaseTree;
import com.sun.source.tree.DefaultCaseLabelTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.SwitchExpressionTree;
import com.sun.source.tree.SwitchTree;
import java.util.List;
import java.util.Optional;

/**
 * Reports a {@code default} branch in a {@code switch} over a result. {@code Ok} and {@code Err}
 * are the only cases and the compiler checks that both are covered; a {@code default} hides a
 * missing case, usually the error.
 *
 * @since 7
 */
@BugPattern(
    summary = "A default branch in a switch over a Result hides a case: match Ok and Err",
    severity = WARNING)
public final class ResultSwitchDefault extends BugChecker
    implements SwitchTreeMatcher, SwitchExpressionTreeMatcher {

  private static final long serialVersionUID = 1L;

  /** Built by Error Prone. */
  public ResultSwitchDefault() {}

  @Override
  public Description matchSwitch(SwitchTree tree, VisitorState state) {
    return match(tree.getExpression(), tree.getCases());
  }

  @Override
  public Description matchSwitchExpression(SwitchExpressionTree tree, VisitorState state) {
    return match(tree.getExpression(), tree.getCases());
  }

  private Description match(ExpressionTree selector, List<? extends CaseTree> cases) {
    if (!ResultTypes.isResult(ASTHelpers.getType(selector))) {
      return Description.NO_MATCH;
    }
    return defaultCase(cases).map(this::describeMatch).orElse(Description.NO_MATCH);
  }

  private static Optional<CaseTree> defaultCase(List<? extends CaseTree> cases) {
    return cases.stream()
        .filter(branch ->
            branch.getLabels().stream().anyMatch(label -> label instanceof DefaultCaseLabelTree))
        .map(CaseTree.class::cast)
        .findFirst();
  }
}
