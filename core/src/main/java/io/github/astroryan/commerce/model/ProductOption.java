package io.github.astroryan.commerce.model;

import java.util.List;

/** An option of a product, such as "Size" with the values "S" and "M". */
public record ProductOption(String name, List<String> values) {

    public ProductOption {
        values = values == null ? List.of() : List.copyOf(values);
    }
}
