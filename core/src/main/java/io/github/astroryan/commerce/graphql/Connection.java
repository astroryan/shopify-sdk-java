package io.github.astroryan.commerce.graphql;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * One page of a Relay connection: the type of every connection field whose GraphQL type has exactly
 * the fields {@code edges}, {@code nodes} and {@code pageInfo}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Connection<T>(@JsonProperty("nodes") List<T> nodes, @JsonProperty("pageInfo") Page pageInfo) {

    public Connection {
        nodes = nodes != null ? nodes : List.of();
    }

    /** The cursor to pass as {@code after} for the next page, or null when this is the last page. */
    public String nextCursor() {
        return pageInfo != null && pageInfo.hasNextPage() ? pageInfo.endCursor() : null;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Page(@JsonProperty("hasNextPage") boolean hasNextPage, @JsonProperty("endCursor") String endCursor) {
    }
}
