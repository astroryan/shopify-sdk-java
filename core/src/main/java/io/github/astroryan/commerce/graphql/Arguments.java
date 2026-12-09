package io.github.astroryan.commerce.graphql;

import java.util.ArrayList;
import java.util.List;

/**
 * The optional arguments of one field. Generated argument classes add one method per argument; an
 * argument that was set is sent, also when its value is null.
 */
public abstract class Arguments<A extends Arguments<A>> {

    final List<Selection.Argument> values = new ArrayList<>();

    @SuppressWarnings("unchecked")
    protected final A $set(String name, String type, Object value) {
        values.removeIf(argument -> argument.name().equals(name));
        values.add(new Selection.Argument(name, type, value));
        return (A) this;
    }
}
