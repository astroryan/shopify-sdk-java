package io.github.astroryan.commerce.buildlogic.openapi;

import com.fasterxml.jackson.core.util.DefaultIndenter;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Step 1 of the OpenAPI pipeline: turns a specification as a platform publishes it into one the
 * generator can be given. Plain JSON processing, no network, and the same input gives the same bytes.
 *
 * <p>Order: merge fragments, the platform's {@link NormaliserRules}, the common rules,
 * {@code overrides.json}, the common rules again (so that a hand-added operation is treated like any
 * other; the rules are idempotent).
 */
public final class SpecNormaliser {

    private static final ObjectMapper JSON = new ObjectMapper();

    private SpecNormaliser() {
    }

    /**
     * @param raw       one OpenAPI document, or an array of OpenAPI documents (fragments) to merge
     * @param rules     the platform's corrections, or null
     * @param overrides a JSON merge patch (RFC 7386) for the normalised document, or null
     */
    public static ObjectNode normalise(JsonNode raw, NormaliserRules rules, JsonNode overrides) {
        ObjectNode spec = raw.isArray() ? mergeFragments((ArrayNode) raw) : raw.deepCopy();
        if (rules != null) {
            rules.apply(spec);
        }
        applyCommonRules(spec);
        if (overrides != null) {
            mergePatch(spec, overrides);
            applyCommonRules(spec);
        }
        return spec;
    }

    private static void applyCommonRules(ObjectNode spec) {
        CommonRules.inlinePathParameters(spec);
        CommonRules.addOperationIds(spec);
        CommonRules.removeHeaderParameters(spec, "Authorization", "Content-Type");
        CommonRules.keepJsonBodies(spec);
        CommonRules.refuseUnresolvableReferences(spec);
        CommonRules.addReplaySafety(spec);
        SchemaHoister.hoist(spec);
        CommonRules.dropResponseRequired(spec);
        CommonRules.markNullableMembers(spec);
        CommonRules.sortSchemas(spec);
    }

    /**
     * Unions the paths and components of the fragments; everything else comes from the first fragment.
     * Fails when two fragments define the same operation or the same component differently.
     */
    static ObjectNode mergeFragments(ArrayNode fragments) {
        if (fragments.isEmpty()) {
            throw new SpecException("The specification is an empty array of fragments");
        }
        ObjectNode spec = fragments.get(0).deepCopy();
        ObjectNode paths = spec.withObjectProperty("paths");
        ObjectNode components = spec.withObjectProperty("components");
        List<String> conflicts = new ArrayList<>();
        for (int i = 1; i < fragments.size(); i++) {
            String fragment = "fragment " + (i + 1) + " (" + describe(fragments.get(i)) + ")";
            for (Map.Entry<String, JsonNode> path : Specs.fields(fragments.get(i).get("paths"))) {
                union(paths.withObjectProperty(path.getKey()), path.getValue(), fragment + ": " + path.getKey() + " ", conflicts);
            }
            for (Map.Entry<String, JsonNode> section : Specs.fields(fragments.get(i).get("components"))) {
                union(components.withObjectProperty(section.getKey()), section.getValue(), fragment + ": " + section.getKey() + " ", conflicts);
            }
        }
        SpecException.throwIfAny("Fragments define the same name differently", conflicts);
        return spec;
    }

    private static void union(ObjectNode target, JsonNode source, String where, List<String> conflicts) {
        for (Map.Entry<String, JsonNode> entry : Specs.fields(source)) {
            JsonNode existing = target.get(entry.getKey());
            if (existing == null) {
                target.set(entry.getKey(), entry.getValue().deepCopy());
            } else if (!existing.equals(entry.getValue())) {
                conflicts.add(where + entry.getKey() + " differs from an earlier fragment");
            }
        }
    }

    private static String describe(JsonNode fragment) {
        for (Map.Entry<String, JsonNode> path : Specs.fields(fragment.get("paths"))) {
            for (String method : Specs.METHODS) {
                if (path.getValue().has(method)) {
                    return method.toUpperCase(Locale.ROOT) + " " + path.getKey();
                }
            }
        }
        return "no operation";
    }

    /** JSON merge patch, RFC 7386: an object is merged key by key, {@code null} removes, anything else replaces. */
    static void mergePatch(ObjectNode target, JsonNode patch) {
        for (Map.Entry<String, JsonNode> entry : Specs.fields(patch)) {
            JsonNode value = entry.getValue();
            if (value.isNull()) {
                target.remove(entry.getKey());
            } else if (value.isObject() && target.get(entry.getKey()) instanceof ObjectNode child) {
                mergePatch(child, value);
            } else {
                target.set(entry.getKey(), value.deepCopy());
            }
        }
    }

    public static JsonNode read(byte[] json) {
        try {
            return JSON.readTree(json);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Two-space indentation and {@code \n} line ends on every operating system. */
    public static byte[] write(JsonNode spec) {
        DefaultPrettyPrinter printer = new DefaultPrettyPrinter()
                .withObjectIndenter(new DefaultIndenter("  ", "\n"))
                .withArrayIndenter(new DefaultIndenter("  ", "\n"));
        try {
            return (JSON.writer(printer).writeValueAsString(spec) + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
