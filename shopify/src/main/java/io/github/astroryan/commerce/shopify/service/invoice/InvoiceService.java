package io.github.astroryan.commerce.shopify.service.invoice;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class InvoiceService {

    private final ShopifyGraphQLClient graphQLClient;

    public Mono<JsonNode> sendDraftOrderInvoice(String shop, String accessToken, String draftOrderId,
                                                 String to, String from, String subject, String customMessage, List<String> bcc) {
        String mutation = """
            mutation draftOrderInvoiceSend($id: ID!, $email: EmailInput!) {
                draftOrderInvoiceSend(id: $id, email: $email) {
                    draftOrder { id }
                    userErrors { field message }
                }
            }
            """;
        Map<String, Object> email = new HashMap<>();
        if (to != null) email.put("to", to);
        if (from != null) email.put("from", from);
        if (subject != null) email.put("subject", subject);
        if (customMessage != null) email.put("customMessage", customMessage);
        if (bcc != null) email.put("bcc", bcc);
        return graphQLClient.query(shop, accessToken, mutation, Map.of("id", draftOrderId, "email", email))
                .map(r -> {
                    JsonNode data = r.getData();
                    if (data != null && data.has("draftOrderInvoiceSend")) {
                        JsonNode result = data.get("draftOrderInvoiceSend");
                        if (result.has("userErrors") && result.get("userErrors").isArray() && result.get("userErrors").size() > 0)
                            throw new ShopifyApiException("Mutation failed: " + result.get("userErrors").toString());
                        return result;
                    }
                    return null;
                });
    }
}
