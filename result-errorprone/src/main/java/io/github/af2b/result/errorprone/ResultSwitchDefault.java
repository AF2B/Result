package io.github.af2b.result.errorprone;

import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;

import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.SwitchExpressionTreeMatcher;
import com.google.errorprone.bugpatterns.BugChecker.SwitchTreeMatcher;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.BindingPatternTree;
import com.sun.source.tree.CaseLabelTree;
import com.sun.source.tree.CaseTree;
import com.sun.source.tree.DefaultCaseLabelTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.PatternCaseLabelTree;
import com.sun.source.tree.SwitchExpressionTree;
import com.sun.source.tree.SwitchTree;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Reports a {@code default} branch in a {@code switch} over a result. {@code Ok} and {@code Err}
 * are the only cases and the compiler checks that both are covered; a {@code default} hides a
 * missing case, usually the error. A pattern that matches every result without a guard, such as
 * {@code case Result<?, ?> any}, hides it the same way and is reported too.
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

  // The types a pattern can name to match every result: Result itself and its supertypes.
  private static final Set<String> EVERY_RESULT =
      Set.of(ResultTypes.RESULT, "java.io.Serializable", "java.lang.Object");

  private static Optional<? extends CaseTree> defaultCase(List<? extends CaseTree> cases) {
    return cases.stream().filter(ResultSwitchDefault::matchesEverything).findFirst();
  }

  private static boolean matchesEverything(CaseTree branch) {
    return branch.getLabels().stream()
        .anyMatch(label ->
            label instanceof DefaultCaseLabelTree
                || (branch.getGuard() == null && isEveryResult(label)));
  }

  private static boolean isEveryResult(CaseLabelTree label) {
    return label instanceof PatternCaseLabelTree pattern
        && pattern.getPattern() instanceof BindingPatternTree binding
        && EVERY_RESULT.stream()
            .anyMatch(name -> ResultTypes.named(ASTHelpers.getType(binding.getVariable()), name));
  }
}
