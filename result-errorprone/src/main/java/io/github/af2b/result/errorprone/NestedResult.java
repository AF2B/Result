package io.github.af2b.result.errorprone;

import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;
import static com.google.errorprone.matchers.method.MethodMatchers.instanceMethod;
import static com.google.errorprone.matchers.method.MethodMatchers.staticMethod;

import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.MethodInvocationTreeMatcher;
import com.google.errorprone.fixes.SuggestedFixes;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.matchers.Matcher;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.MethodInvocationTree;
import java.util.List;
import java.util.Optional;
import javax.lang.model.type.TypeMirror;

/**
 * Reports {@code map} with a function that returns a result, which nests one result in another:
 * {@code flatMap} chains them instead. {@code ResultStages.map} is reported as well, for the result
 * of its stage. The check offers {@code flatMap} as the fix when both results have the same error
 * type, which {@code flatMap} needs. The fix changes the type of the expression to the inner
 * result: a declared type that names the nested result changes with it.
 *
 * @since 7
 */
@BugPattern(
    summary = "map with a function that returns a Result nests results: use flatMap",
    severity = WARNING)
public final class NestedResult extends BugChecker implements MethodInvocationTreeMatcher {

  private static final long serialVersionUID = 1L;
  private static final int VALUE = 0;
  private static final int ERROR = 1;
  private static final int ARGUMENTS = 2;

  private static final Matcher<ExpressionTree> MAP =
      instanceMethod().onDescendantOf(ResultTypes.RESULT).named("map");
  private static final Matcher<ExpressionTree> STAGE_MAP =
      staticMethod().onClass("io.github.af2b.result.ResultStages").named("map");
  private static final int STAGE_VALUE = 0;

  /** Built by Error Prone. */
  public NestedResult() {}

  @Override
  public Description matchMethodInvocation(MethodInvocationTree tree, VisitorState state) {
    Optional<TypeMirror> mapped = mappedResult(tree, state);
    if (mapped.isEmpty()) {
      return Description.NO_MATCH;
    }
    List<? extends TypeMirror> outer = ResultTypes.arguments(mapped.get());
    if (outer.size() != ARGUMENTS) {
      return Description.NO_MATCH;
    }
    List<? extends TypeMirror> inner = ResultTypes.arguments(outer.get(VALUE));
    if (inner.size() != ARGUMENTS) {
      return Description.NO_MATCH;
    }
    // The same type renders the same; javax.lang.model has no type comparison of its own here.
    boolean sameError = inner.get(ERROR).toString().equals(outer.get(ERROR).toString());
    return sameError
        ? describeMatch(tree, SuggestedFixes.renameMethodInvocation(tree, "flatMap", state))
        : describeMatch(tree);
  }

  // The result that map gives: that of Result.map itself, or the one inside the stage of
  // ResultStages.map.
  private static Optional<TypeMirror> mappedResult(MethodInvocationTree tree, VisitorState state) {
    TypeMirror type = ASTHelpers.getType(tree);
    if (MAP.matches(tree, state)) {
      return Optional.ofNullable(type);
    }
    if (!STAGE_MAP.matches(tree, state)) {
      return Optional.empty();
    }
    return ResultTypes.declared(type)
        .map(stage -> stage.getTypeArguments())
        .filter(arguments -> !arguments.isEmpty())
        .map(arguments -> arguments.get(STAGE_VALUE));
  }
}
