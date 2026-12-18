package io.github.af2b.result.errorprone;

import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;

import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.ExpressionStatementTreeMatcher;
import com.google.errorprone.bugpatterns.BugChecker.LambdaExpressionTreeMatcher;
import com.google.errorprone.bugpatterns.BugChecker.MemberReferenceTreeMatcher;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.matchers.Matchers;
import com.google.errorprone.matchers.UnusedReturnValueMatcher;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.ExpressionStatementTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.util.TreePath;
import java.util.Optional;
import java.util.Set;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.ElementFilter;
import org.jspecify.annotations.Nullable;

/**
 * Reports a call whose result is ignored, such as {@code members.save(member);}: its error is lost
 * without anyone reading it. A lambda or a method reference whose functional interface returns
 * nothing ignores the result of its call too, such as {@code members.forEach(this::save)}. A {@code
 * CompletionStage} of a result that is ignored, such as {@code members.saveLater(member);}, loses
 * its error as well. Error Prone already reports a method annotated with {@code CheckReturnValue},
 * or whose class or package is, as the core of the library; this check covers the other methods
 * that return a result, such as those of the application and of the modules of the library. A
 * method annotated with {@code @CanIgnoreReturnValue}, a call verified or stubbed through Mockito,
 * and a call that a test expects to throw, inside {@code assertThrows}, {@code assertThatThrownBy}
 * or a {@code try} block that ends with {@code fail()}, are not reported, as Error Prone does for
 * its own check.
 *
 * @since 9
 */
@BugPattern(
    summary = "The result of this call is ignored, so its error is lost: read it or return it",
    severity = WARNING)
public final class IgnoredResult extends BugChecker
    implements ExpressionStatementTreeMatcher,
        LambdaExpressionTreeMatcher,
        MemberReferenceTreeMatcher {

  private static final long serialVersionUID = 1L;
  private static final String MOCKITO = "org.mockito";
  private static final String CAN_IGNORE = "com.google.errorprone.annotations.CanIgnoreReturnValue";
  private static final String CHECK_RETURN_VALUE =
      "com.google.errorprone.annotations.CheckReturnValue";
  private static final String COMPLETION_STAGE = "java.util.concurrent.CompletionStage";
  // The public methods of Object, which a functional interface may declare again as abstract.
  private static final Set<String> OBJECT_METHODS = Set.of("equals", "hashCode", "toString");

  /** Built by Error Prone. */
  public IgnoredResult() {}

  @Override
  public Description matchExpressionStatement(ExpressionStatementTree tree, VisitorState state) {
    if (!(tree.getExpression() instanceof MethodInvocationTree call)
        || !carriesResult(ASTHelpers.getType(call))) {
      return Description.NO_MATCH;
    }
    if (mayBeIgnored(ASTHelpers.getSymbol(call))
        || calledThroughMockito(call, state)
        || expectedToThrow(call, state)) {
      return Description.NO_MATCH;
    }
    return describeMatch(call);
  }

  @Override
  public Description matchLambdaExpression(LambdaExpressionTree tree, VisitorState state) {
    if (!(tree.getBody() instanceof MethodInvocationTree call)
        || !carriesResult(ASTHelpers.getType(call))
        || !discardsItsValue(ASTHelpers.getType(tree), state)
        || expectsAThrow(tree, state)
        || mayBeIgnored(ASTHelpers.getSymbol(call))) {
      return Description.NO_MATCH;
    }
    return describeMatch(tree);
  }

  @Override
  public Description matchMemberReference(MemberReferenceTree tree, VisitorState state) {
    ExecutableElement method = ASTHelpers.getSymbol(tree);
    if (!carriesResult(method.getReturnType())
        || !discardsItsValue(ASTHelpers.getType(tree), state)
        || expectsAThrow(tree, state)
        || mayBeIgnored(method)) {
      return Description.NO_MATCH;
    }
    return describeMatch(tree);
  }

  // A result, or a stage of one, as an asynchronous method returns: ignoring the stage loses the
  // error just as well. Error Prone already reports an ignored Future, CompletableFuture included.
  private static boolean carriesResult(@Nullable TypeMirror type) {
    return ResultTypes.isResult(type)
        || (ResultTypes.named(type, COMPLETION_STAGE)
            && ResultTypes.declared(type)
                .map(stage -> stage.getTypeArguments())
                .filter(arguments -> arguments.size() == 1)
                .map(arguments -> ResultTypes.isResult(arguments.getFirst()))
                .orElse(false));
  }

  // A lambda or a method reference given to assertThrows or assertThatThrownBy runs a call that the
  // test expects to throw, so it has no result to read; Error Prone exempts it as well.
  private static boolean expectsAThrow(ExpressionTree functional, VisitorState state) {
    return Matchers.isThrowingFunctionalInterface(ASTHelpers.getType(functional), state);
  }

  // A call followed by fail() in a try block is expected to throw, so it has no result to read;
  // Error
  // Prone looks for that pattern from the call.
  private static boolean expectedToThrow(MethodInvocationTree call, VisitorState state) {
    return UnusedReturnValueMatcher.expectedExceptionTest(
        state.withPath(new TreePath(state.getPath(), call)));
  }

  private static boolean mayBeIgnored(Element method) {
    return annotated(method, CAN_IGNORE) || reportedByErrorProne(method);
  }

  // Whether the functional interface of a lambda or a method reference returns nothing, so that
  // the value of its call is thrown away, as with Consumer or Runnable.
  private static boolean discardsItsValue(@Nullable TypeMirror functional, VisitorState state) {
    return ResultTypes.declared(functional)
        .map(type -> (TypeElement) type.asElement())
        .flatMap(type -> singleAbstractMethod(type, state))
        .map(method -> method.getReturnType().getKind() == TypeKind.VOID)
        .orElse(false);
  }

  // The method a lambda implements: the only abstract one, past those that Object declares.
  private static Optional<ExecutableElement> singleAbstractMethod(
      TypeElement type, VisitorState state) {
    return ElementFilter.methodsIn(state.getElements().getAllMembers(type)).stream()
        .filter(method -> method.getModifiers().contains(Modifier.ABSTRACT))
        .filter(method -> !OBJECT_METHODS.contains(method.getSimpleName().toString()))
        .findFirst();
  }

  // The check of Error Prone reports the calls of a method whose declaration, class or package is
  // annotated with @CheckReturnValue.
  private static boolean reportedByErrorProne(Element method) {
    for (Element enclosing = method;
        enclosing != null;
        enclosing = enclosing.getEnclosingElement()) {
      if (annotated(enclosing, CHECK_RETURN_VALUE)) {
        return true;
      }
    }
    return false;
  }

  private static boolean annotated(Element element, String annotation) {
    return element.getAnnotationMirrors().stream()
        .anyMatch(mirror ->
            ((TypeElement) mirror.getAnnotationType().asElement())
                .getQualifiedName()
                .contentEquals(annotation));
  }

  // Mockito.verify(mock).save(member) and doReturn(...).when(mock).save(member) record a call; they
  // return no result to read.
  private static boolean calledThroughMockito(MethodInvocationTree call, VisitorState state) {
    return call.getMethodSelect() instanceof MemberSelectTree select
        && select.getExpression() instanceof MethodInvocationTree receiver
        && inPackage(ASTHelpers.getSymbol(receiver), MOCKITO, state);
  }

  private static boolean inPackage(Element element, String name, VisitorState state) {
    String qualified = state.getElements().getPackageOf(element).getQualifiedName().toString();
    return qualified.equals(name) || qualified.startsWith(name + ".");
  }
}
