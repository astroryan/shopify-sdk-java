package io.github.astroryan.commerce.graphql;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * One query or mutation: a root field with its arguments and the selection on its result. The
 * generated subclasses add one method per optional argument and {@code select}. It holds no HTTP
 * logic and names no store; a client turns {@link #request()} into a call and gives the response's
 * {@code data} to {@link #read}.
 *
 * @param <T> what {@link #read} returns
 */
public abstract class Operation<T> {

    /** A document with the values of its variables. */
    public record Request(String document, Map<String, Object> variables) {
    }

    /** How the root field's value is read: one value, a list, or a {@link Connection}. */
    protected enum Shape { ONE, LIST, CONNECTION }

    private final boolean mutation;
    private final String field;
    private final Class<?> type;
    private final Shape shape;
    private final Map<String, Selection.Argument> arguments = new LinkedHashMap<>();
    private Selection<?> selection;
    private boolean pageable;
    private String userErrorSelection;
    private List<String> userErrorFields = List.of();
    private String keyDirective;
    private String key;

    /**
     * @param type      the Java type of one value of the root field
     * @param selection the selection used until {@code select} is called; null for a scalar result
     */
    protected Operation(boolean mutation, String field, Class<?> type, Shape shape, Selection<?> selection) {
        this.mutation = mutation;
        this.field = field;
        this.type = type;
        this.shape = shape;
        this.selection = selection;
    }

    /** The name of the root field, for example {@code productCreate}. */
    public final String operationName() {
        return field;
    }

    public final boolean mutation() {
        return mutation;
    }

    /**
     * Whether the request may be sent a second time when it is unknown whether the first one was
     * processed: a query always, a mutation only when it carries an idempotency key with a value.
     */
    public final boolean replaySafe() {
        return !mutation || (key != null && !key.isBlank());
    }

    /** Whether {@link #request(int, String)} can ask for the pages of the connection one after the other. */
    public final boolean pageable() {
        return pageable;
    }

    public final Selection<?> selection() {
        return selection;
    }

    /** The arguments that were set, in the order of setting. */
    public final List<Selection.Argument> arguments() {
        return List.copyOf(arguments.values());
    }

    /** The fields of a mutation's payload that hold its user errors; they are always selected. */
    public final List<String> userErrorFields() {
        return userErrorFields;
    }

    public final Request request() {
        return request(arguments);
    }

    /** The request for one page of a {@link #pageable()} connection: {@code after} null asks for the first page. */
    public final Request request(int first, String after) {
        if (!pageable) {
            throw new IllegalStateException(field + " has no first and after arguments to page with");
        }
        Map<String, Selection.Argument> paged = new LinkedHashMap<>(arguments);
        paged.put("first", new Selection.Argument("first", "Int", first));
        paged.put("after", new Selection.Argument("after", "String", after));
        return request(paged);
    }

    private Request request(Map<String, Selection.Argument> arguments) {
        Selection.Variables variables = new Selection.Variables();
        StringBuilder body = new StringBuilder(field);
        variables.render(body, List.copyOf(arguments.values()));
        if (keyDirective != null && key != null) {
            body.append(" @").append(keyDirective).append("(key: $")
                    .append(variables.declare("idempotencyKey", "String!", key)).append(')');
        }
        if (selection != null) {
            body.append(' ');
            if (shape == Shape.CONNECTION) {
                body.append("{ nodes ");
                selection.render(body, variables, null);
                body.append(" pageInfo { hasNextPage endCursor } }");
            } else {
                selection.render(body, variables, userErrorSelection);
            }
        }
        String header = (mutation ? "mutation " : "query ") + field
                + (variables.declarations.length() == 0 ? "" : "(" + variables.declarations + ")");
        return new Request(header + " { " + body + " }", variables.values);
    }

    /**
     * Reads the value of the root field.
     *
     * @param data the {@code data} object of the response
     * @return null when the response has no value for the field
     */
    public final T read(JsonNode data, ObjectMapper mapper) throws JsonProcessingException {
        JsonNode value = data != null ? data.get(field) : null;
        if (value == null || value.isNull()) {
            return null;
        }
        JavaType javaType = switch (shape) {
            case ONE -> mapper.constructType(type);
            case LIST -> mapper.getTypeFactory().constructCollectionType(List.class, type);
            case CONNECTION -> mapper.getTypeFactory().constructParametricType(Connection.class, type);
        };
        return mapper.treeToValue(value, javaType);
    }

    protected final void $argument(String name, String type, Object value) {
        arguments.remove(name);
        arguments.put(name, new Selection.Argument(name, type, value));
    }

    protected final <C extends Selection<C>> void $select(C selection, Consumer<C> select) {
        select.accept(selection);
        this.selection = selection;
    }

    protected final void $pageable() {
        this.pageable = true;
    }

    /**
     * @param selection the user error fields as GraphQL, added to every selection of the payload
     * @param fields    their names
     */
    protected final void $userErrors(String selection, String... fields) {
        this.userErrorSelection = selection;
        this.userErrorFields = List.of(fields);
    }

    /** The idempotency key the mutation takes as an argument or an input field. */
    protected final void $key(String key) {
        this.key = key;
    }

    /** The idempotency key sent as a directive on the root field: {@code @directive(key: ...)}. */
    protected final void $key(String directive, String key) {
        this.keyDirective = directive;
        this.key = key;
    }
}
