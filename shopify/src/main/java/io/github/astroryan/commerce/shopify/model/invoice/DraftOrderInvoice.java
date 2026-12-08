package io.github.astroryan.commerce.shopify.model.invoice;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class DraftOrderInvoice {
    private String to;
    private String from;
    private String subject;
    private String customMessage;
    private List<String> bcc;
}
