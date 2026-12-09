package io.github.astroryan.commerce.graphql;

import java.lang.reflect.RecordComponent;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * What the records of a generated GraphQL client share. Generated code calls it; an application
 * has no use for it.
 */
public final class GeneratedRecords {

    private GeneratedRecords() {
    }

    /**
     * The text form of a generated record: the name of its type and the names of the fields that
     * are set, never a value. A response can hold an access token and an input a password or
     * personal data, and a log line is not the place for them.
     */
    public static String describe(Record record) {
        StringBuilder set = new StringBuilder();
        for (RecordComponent component : record.getClass().getRecordComponents()) {
            Object value;
            try {
                value = component.getAccessor().invoke(record);
            } catch (ReflectiveOperationException | RuntimeException e) {
                continue;
            }
            boolean empty = value == null || (value instanceof Set<?> names && names.isEmpty());
            if (!empty) {
                set.append(set.length() == 0 ? "" : ", ").append(component.getName());
            }
        }
        return record.getClass().getSimpleName() + "[set: " + set + "]";
    }

    /**
     * For the JSON form of a generated input: {@code "field": null} for every field that is to be
     * sent as an explicit null. A field that is merely not set is not sent at all.
     */
    public static Map<String, Object> nulls(Set<String> sentAsNull) {
        if (sentAsNull == null || sentAsNull.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> nulls = new LinkedHashMap<>();
        sentAsNull.forEach(field -> nulls.put(field, null));
        return Collections.unmodifiableMap(nulls);
    }
}
