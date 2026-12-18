package io.github.af2b.result.jaxrs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.sun.net.httpserver.HttpServer;
import io.github.af2b.result.ErrorContext;
import io.github.af2b.result.Result;
import io.github.af2b.result.Unit;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.RedirectionException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.core.GenericEntity;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.Response;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Proxy;
import java.lang.reflect.Type;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.glassfish.jersey.jdkhttp.JdkHttpServerFactory;
import org.glassfish.jersey.server.ResourceConfig;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ResultResponseFilterTest {

  private static final int KNOWN = 1;
  private static final int CLOSED = 2;
  private static final String ORDER_JSON = "{\"id\":1,\"item\":\"book\"}";
  private static final String RETRY_AFTER = "Retry-After";

  record Order(int id, String item) {}

  @JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
  sealed interface Pet permits Cat {}

  @JsonTypeName("cat")
  record Cat(String name) implements Pet {}

  private static final String PETS_JSON = "[{\"@type\":\"cat\",\"name\":\"Tom\"}]";

  sealed interface OrderError {
    record NotFound(int id) implements OrderError {}

    record Closed() implements OrderError {}
  }

  static Response problem(Object error) {
    return switch (error) {
      case OrderError.NotFound(var id) ->
          Problem.response(Response.Status.NOT_FOUND, "No order " + id + ".");
      case OrderError.Closed() ->
          Response.fromResponse(Problem.response(Response.Status.CONFLICT, "Closed."))
              .header(RETRY_AFTER, "60")
              .build();
      default -> ErrorMapper.webApplicationExceptions().toResponse(error);
    };
  }

  private static Result<Order, OrderError> find(int id) {
    return switch (id) {
      case KNOWN -> Result.ok(new Order(id, "book"));
      case CLOSED -> Result.err(new OrderError.Closed());
      default -> Result.err(new OrderError.NotFound(id));
    };
  }

  @Path("/")
  @Produces(MediaType.APPLICATION_JSON)
  public static class Orders {
    @GET
    @Path("orders/{id}")
    public Result<Order, OrderError> order(@PathParam("id") int id) {
      return find(id);
    }

    @DELETE
    @Path("orders/{id}")
    public Result<Unit, OrderError> cancel(@PathParam("id") int id) {
      return find(id).map(order -> Unit.INSTANCE);
    }

    @GET
    @Path("pets")
    public Result<List<Pet>, OrderError> pets() {
      return find(KNOWN).map(order -> List.of(new Cat("Tom")));
    }

    @GET
    @Path("gone")
    public Result<Order, NotFoundException> gone() {
      return Result.err(new NotFoundException());
    }

    @GET
    @Path("plain")
    @Produces(MediaType.TEXT_PLAIN)
    public String plain() {
      return "plain";
    }
  }

  record Answer(int status, String contentType, String body, String retryAfter) {}

  private static HttpServer server;
  private static int port;

  @BeforeAll
  static void start() {
    var application =
        new ResourceConfig()
            .register(Orders.class)
            .register(new ResultResponseFilter(ResultResponseFilterTest::problem));
    server = JdkHttpServerFactory.createHttpServer(URI.create("http://localhost:0/"), application);
    port = server.getAddress().getPort();
  }

  @AfterAll
  static void stop() {
    server.stop(0);
  }

  private static Answer send(String method, String path) throws IOException {
    var connection =
        (HttpURLConnection) URI.create("http://localhost:" + port + path).toURL().openConnection();
    connection.setRequestMethod(method);
    connection.setRequestProperty("Accept", "application/json, text/plain");
    var status = connection.getResponseCode();
    try (InputStream body =
        status < HttpURLConnection.HTTP_BAD_REQUEST
            ? connection.getInputStream()
            : connection.getErrorStream()) {
      var text = body == null ? "" : new String(body.readAllBytes(), StandardCharsets.UTF_8);
      return new Answer(
          status,
          String.valueOf(connection.getContentType()),
          text,
          String.valueOf(connection.getHeaderField(RETRY_AFTER)));
    } finally {
      connection.disconnect();
    }
  }

  @Test
  void answersTheValueAsTheEntity() throws IOException {
    var answer = send("GET", "/orders/" + KNOWN);
    assertEquals(Response.Status.OK.getStatusCode(), answer.status());
    assertTrue(answer.contentType().startsWith(MediaType.APPLICATION_JSON), answer.contentType());
    assertEquals(ORDER_JSON, answer.body());
  }

  @Test
  void writesTheValueAsItsDeclaredType() throws IOException {
    var answer = send("GET", "/pets");
    assertEquals(Response.Status.OK.getStatusCode(), answer.status());
    assertEquals(PETS_JSON, answer.body());
  }

  @Test
  void answersTheErrorAsAProblem() throws IOException {
    var missing = send("GET", "/orders/9");
    assertEquals(Response.Status.NOT_FOUND.getStatusCode(), missing.status());
    assertTrue(missing.contentType().startsWith("application/problem+json"), missing.contentType());
    assertTrue(missing.body().contains("\"detail\":\"No order 9.\""), missing.body());
    assertTrue(missing.body().contains("\"title\":\"Not Found\""), missing.body());
    assertTrue(missing.body().contains("\"type\":\"about:blank\""), missing.body());
    assertTrue(missing.body().contains("\"status\":404"), missing.body());

    var closed = send("GET", "/orders/" + CLOSED);
    assertEquals(Response.Status.CONFLICT.getStatusCode(), closed.status());
    assertEquals("60", closed.retryAfter());
  }

  @Test
  void answersNoContentForUnit() throws IOException {
    var answer = send("DELETE", "/orders/" + KNOWN);
    assertEquals(Response.Status.NO_CONTENT.getStatusCode(), answer.status());
    assertEquals("", answer.body());
    assertEquals("null", answer.contentType());
    assertEquals(Response.Status.NOT_FOUND.getStatusCode(), send("DELETE", "/orders/9").status());
  }

  @Test
  void keepsTheResponseOfAWebApplicationException() throws IOException {
    assertEquals(Response.Status.NOT_FOUND.getStatusCode(), send("GET", "/gone").status());
  }

  @Test
  void leavesOtherEntitiesAlone() throws IOException {
    var answer = send("GET", "/plain");
    assertEquals(Response.Status.OK.getStatusCode(), answer.status());
    assertEquals("plain", answer.body());
  }

  @Test
  void theDefaultMapperHidesUnknownErrors() {
    var exception = new NotFoundException();
    var mapper = ErrorMapper.webApplicationExceptions();
    assertSame(exception.getResponse(), mapper.toResponse(exception));
    var hidden = mapper.toResponse("internal");
    assertEquals(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), hidden.getStatus());
    assertEquals(Problem.MEDIA_TYPE, hidden.getMediaType());
    var problem = (Problem) hidden.getEntity();
    assertNull(problem.detail());
    assertEquals(Problem.BLANK, problem.type());
    assertEquals("Internal Server Error", problem.title());
    assertEquals(new ResultResponseFilter().getClass(), ResultResponseFilter.class);
  }

  @Test
  void theDefaultMapperDescribesTheErrorInAContext() {
    var exception = new NotFoundException();
    var mapper = ErrorMapper.webApplicationExceptions();
    assertSame(
        exception.getResponse(),
        mapper.toResponse(ErrorContext.of(exception, "loading").within("closing")));
    assertEquals(
        Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(),
        mapper.toResponse(ErrorContext.of("internal", "loading")).getStatus());
  }

  @Test
  void theDefaultMapperHidesAnExceptionThatIsNotAnError() {
    var mapper = ErrorMapper.webApplicationExceptions();
    for (var status : List.of(Response.Status.OK, Response.Status.SEE_OTHER)) {
      var exception = new WebApplicationException(Response.status(status).build());
      assertEquals(
          Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(),
          mapper.toResponse(exception).getStatus(),
          status.toString());
    }
    var redirect = new RedirectionException(Response.Status.SEE_OTHER, URI.create("/orders"));
    assertEquals(
        Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(),
        mapper.toResponse(redirect).getStatus());
    for (var status : List.of(Response.Status.BAD_REQUEST, Response.Status.SERVICE_UNAVAILABLE)) {
      var exception = new WebApplicationException(Response.status(status).build());
      assertSame(exception.getResponse(), mapper.toResponse(exception), status.toString());
    }
    var lowest = new WebApplicationException(Response.status(400).build());
    var highest = new WebApplicationException(Response.status(599).build());
    var below = new WebApplicationException(Response.status(399).build());
    var above = new WebApplicationException(Response.status(600).build());
    assertSame(lowest.getResponse(), mapper.toResponse(lowest));
    assertSame(highest.getResponse(), mapper.toResponse(highest));
    assertEquals(500, mapper.toResponse(below).getStatus());
    assertEquals(500, mapper.toResponse(above).getStatus());
  }

  @Test
  void aStatusWithoutAReasonPhraseIsTitledWithItsCode() {
    assertEquals("HTTP 499", titleOf(status(499, null)));
    assertEquals("HTTP 599", titleOf(status(599, " ")));
    assertEquals("Not Found", titleOf(Response.Status.NOT_FOUND));
  }

  private static String titleOf(Response.StatusType status) {
    var response = Problem.response(status, null);
    assertEquals(status.getStatusCode(), response.getStatus());
    return ((Problem) response.getEntity()).title();
  }

  private static Response.StatusType status(int code, String reason) {
    return new Response.StatusType() {
      @Override
      public int getStatusCode() {
        return code;
      }

      @Override
      public Response.Status.Family getFamily() {
        return Response.Status.Family.familyOf(code);
      }

      @Override
      public String getReasonPhrase() {
        return reason;
      }
    };
  }

  @Test
  void argumentsMustBeGiven() {
    assertThrows(NullPointerException.class, () -> new ResultResponseFilter(null));
    assertThrows(NullPointerException.class, () -> Problem.response(null, "detail"));
    assertThrows(NullPointerException.class, () -> new Problem(null, "title", 500, null));
    assertThrows(NullPointerException.class, () -> new Problem(Problem.BLANK, null, 500, null));
  }

  // Any server may write an entity left on a 204 answer, so the filter removes it.
  @Test
  void dropsTheEntityOfUnit() {
    var calls = new ArrayList<List<Object>>();
    var headers = new MultivaluedHashMap<String, Object>();
    headers.putSingle(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_TYPE);
    var response =
        (ContainerResponseContext)
            Proxy.newProxyInstance(
                ContainerResponseContext.class.getClassLoader(),
                new Class<?>[] {ContainerResponseContext.class},
                (proxy, method, arguments) -> {
                  calls.add(
                      arguments == null
                          ? List.of(method.getName())
                          : List.of(method.getName(), String.valueOf(arguments[0])));
                  return switch (method.getName()) {
                    case "getEntity" -> Result.ok(Unit.INSTANCE);
                    case "getHeaders" -> headers;
                    default -> null;
                  };
                });

    new ResultResponseFilter().filter(null, response);

    assertTrue(calls.contains(List.of("setEntity", "null")), calls.toString());
    assertFalse(headers.containsKey(HttpHeaders.CONTENT_TYPE), headers.toString());
  }

  // Return types of resource methods, read by reflection.
  interface Declared {
    Result<List<Pet>, OrderError> pets();

    Result<Order, OrderError> order();

    List<Result<String, String>> notAResult();

    Response response();
  }

  private static Type declared(String method) throws NoSuchMethodException {
    return Declared.class.getMethod(method).getGenericReturnType();
  }

  // The entity that the filter writes for a result, given the type the method declares.
  private static Object written(Object result, Type declared) {
    var entity = new ArrayList<Object>();
    var response =
        (ContainerResponseContext)
            Proxy.newProxyInstance(
                ContainerResponseContext.class.getClassLoader(),
                new Class<?>[] {ContainerResponseContext.class},
                (proxy, method, arguments) ->
                    switch (method.getName()) {
                      case "getEntity" -> result;
                      case "getEntityType" -> declared;
                      case "setEntity" -> {
                        entity.add(arguments[0]);
                        yield null;
                      }
                      default -> null;
                    });
    new ResultResponseFilter().filter(null, response);
    return entity.getFirst();
  }

  @Test
  void keepsTheDeclaredTypeOfAParameterizedValue() throws NoSuchMethodException {
    List<Pet> pets = List.of(new Cat("Tom"));
    var entity = (GenericEntity<?>) written(Result.ok(pets), declared("pets"));
    assertSame(pets, entity.getEntity());
    assertEquals(
        ((ParameterizedType) declared("pets")).getActualTypeArguments()[0], entity.getType());
  }

  @Test
  void writesTheValueItselfWithoutAParameterizedResultType() throws NoSuchMethodException {
    var order = new Order(KNOWN, "book");
    assertSame(order, written(Result.ok(order), declared("order")));
    assertSame(order, written(Result.ok(order), declared("response")));
    var inner = Result.ok("inner");
    assertSame(inner, written(Result.ok(inner), declared("notAResult")));
  }

  @Test
  void writesTheValueItselfWhenItIsNotOfTheDeclaredType() throws NoSuchMethodException {
    var pets = Set.of(new Cat("Tom"));
    assertSame(pets, written(Result.ok(pets), declared("pets")));
  }
}
