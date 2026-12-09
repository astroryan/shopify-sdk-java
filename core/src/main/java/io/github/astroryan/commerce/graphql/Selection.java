package io.github.astroryan.commerce.graphql;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The fields selected on one GraphQL type. Generated selection classes add one method per field of
 * their type; a field selected twice is sent as it was selected last.
 */
public abstract class Selection<S extends Selection<S>> {

    /**
     * An argument of a field. It becomes a variable of the document.
     *
     * @param type the GraphQL type of the argument, for example {@code [ID!]!}
     */
    public record Argument(String name, String type, Object value) {
    }

    /**
     * One selected field, or an inline fragment.
     *
     * @param name       the name of the field; null for an inline fragment
     * @param onType     the type condition of an inline fragment; null for a field
     * @param selection  the fields selected below this one; for a connection, the fields of its nodes
     * @param connection whether the field is sent as {@code { nodes {...} pageInfo {...} }}
     */
    public record Field(String name, String onType, List<Argument> arguments, Selection<?> selection, boolean connection) {
    }

    private final Map<String, Field> fields = new LinkedHashMap<>();
    private final boolean abstractType;

    /**
     * @param abstractType whether the type is an interface or a union: {@code __typename} is then
     *                     always selected, because the response is read by it
     */
    protected Selection(boolean abstractType) {
        this.abstractType = abstractType;
    }

    /**
     * Selects every scalar and enum field of the type that needs no argument and is not deprecated.
     * This is the selection of an operation on which {@code select} was not called.
     */
    public abstract S scalars();

    public final S typename() {
        return $field("__typename", null);
    }

    /** What is selected, in the order of selection. */
    public final List<Field> selectedFields() {
        return List.copyOf(fields.values());
    }

    protected final S $field(String name, List<Argument> arguments) {
        return put(name, new Field(name, null, arguments != null ? arguments : List.of(), null, false));
    }

    protected final <C extends Selection<C>> S $field(String name, List<Argument> arguments, C child, Consumer<C> select) {
        select.accept(child);
        return put(name, new Field(name, null, arguments != null ? arguments : List.of(), child, false));
    }

    protected final <C extends Selection<C>> S $connection(String name, List<Argument> arguments, C nodes, Consumer<C> select) {
        select.accept(nodes);
        return put(name, new Field(name, null, arguments, nodes, true));
    }

    protected final <C extends Selection<C>> S $on(String type, C child, Consumer<C> select) {
        select.accept(child);
        return put("... on " + type, new Field(null, type, List.of(), child, false));
    }

    /**
     * @param optional what the caller set on the field's argument class; may be null
     * @param required name, GraphQL type and value of each positional argument
     */
    protected static List<Argument> $arguments(Arguments<?> optional, Object... required) {
        List<Argument> arguments = new ArrayList<>();
        for (int i = 0; i < required.length; i += 3) {
            arguments.add(new Argument((String) required[i], (String) required[i + 1], required[i + 2]));
        }
        if (optional != null) {
            arguments.addAll(optional.values);
        }
        return arguments;
    }

    protected static <A extends Arguments<A>> A $accept(A arguments, Consumer<A> set) {
        set.accept(arguments);
        return arguments;
    }

    @SuppressWarnings("unchecked")
    private S put(String key, Field field) {
        fields.remove(key);
        fields.put(key, field);
        return (S) this;
    }

    /**
     * Writes the selection set. An empty selection is sent as {@code { __typename }}, which is valid on every type.
     *
     * @param extra more fields to select, already written as GraphQL; may be null
     */
    final void render(StringBuilder out, Variables variables, String extra) {
        out.append("{ ");
        if (abstractType || (fields.isEmpty() && extra == null)) {
            out.append("__typename ");
        }
        for (Field field : fields.values()) {
            if (field.onType() != null) {
                out.append("... on ").append(field.onType()).append(' ');
                field.selection().render(out, variables, null);
            } else if (!(abstractType && field.name().equals("__typename"))) {
                out.append(field.name());
                variables.render(out, field.arguments());
                if (field.connection()) {
                    out.append(" { nodes ");
                    field.selection().render(out, variables, null);
                    out.append(" pageInfo { hasNextPage endCursor } }");
                } else if (field.selection() != null) {
                    out.append(' ');
                    field.selection().render(out, variables, null);
                }
            } else {
                continue;
            }
            out.append(' ');
        }
        if (extra != null) {
            out.append(extra).append(' ');
        }
        out.append('}');
    }

    /** The variables of one document: every argument value is sent as a variable, never written into the document. */
    static final class Variables {

        final Map<String, Object> values = new LinkedHashMap<>();
        final StringBuilder declarations = new StringBuilder();

        /** Declares the variable and returns its name: the argument's, with a number when that is taken. */
        String declare(String name, String type, Object value) {
            String variable = name;
            for (int n = 2; values.containsKey(variable); n++) {
                variable = name + n;
            }
            values.put(variable, plain(value));
            declarations.append(declarations.length() == 0 ? "" : ", ").append('$').append(variable).append(": ").append(type);
            return variable;
        }

        void render(StringBuilder out, List<Argument> arguments) {
            if (arguments.isEmpty()) {
                return;
            }
            out.append('(');
            for (int i = 0; i < arguments.size(); i++) {
                Argument argument = arguments.get(i);
                out.append(i == 0 ? "" : ", ").append(argument.name()).append(": $")
                        .append(declare(argument.name(), argument.type(), argument.value()));
            }
            out.append(')');
        }

        // A decimal is sent as a JSON string, as decimal scalars are written; inside an input object the
        // generated class says so itself
        private static Object plain(Object value) {
            if (value instanceof BigDecimal decimal) {
                return decimal.toPlainString();
            }
            if (value instanceof List<?> list) {
                return list.stream().map(Variables::plain).toList();
            }
            return value;
        }
    }
}
