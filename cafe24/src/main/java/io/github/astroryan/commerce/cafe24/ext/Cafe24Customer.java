package io.github.astroryan.commerce.cafe24.ext;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.CustomerExtension;

import java.math.BigDecimal;

/**
 * What a Cafe24 member has beyond the unified customer. Read only.
 *
 * @param groupNo              the member's tier
 * @param availableCredits     null on a customer that came from a list: the list does not carry it
 * @param memberAuthentication {@code T} authorized, {@code B} special treatment, {@code J} under 14
 */
public record Cafe24Customer(Integer groupNo, @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal totalPoints,
                             @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal availablePoints,
                             @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal availableCredits,
                             String memberAuthentication) implements CustomerExtension {

    @Override
    @JsonIgnore
    public Platform platform() {
        return Platform.CAFE24;
    }
}
