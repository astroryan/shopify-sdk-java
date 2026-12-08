package io.github.astroryan.commerce.shopify.service.fulfillment;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyRestClient;
import io.github.astroryan.commerce.shopify.model.fulfillment.Fulfillment;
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
public class FulfillmentService {
    
    private final ShopifyRestClient restClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;
    
    public Mono<List<Fulfillment>> getFulfillments(String shop, String accessToken, String orderId) {
        String endpoint = "/orders/" + orderId + "/fulfillments.json";
        
        return restClient.get(shop, accessToken, endpoint)
            .map(response -> {
                try {
                    var data = response.get("fulfillments");
                    return objectMapper.convertValue(data,
                        objectMapper.getTypeFactory().constructCollectionType(List.class, Fulfillment.class));
                } catch (Exception e) {
                    log.error("Failed to parse fulfillments response", e);
                    throw new RuntimeException("Failed to parse fulfillments response", e);
                }
            });
    }
    
    public Mono<Fulfillment> getFulfillment(String shop, String accessToken, String orderId, String fulfillmentId) {
        String endpoint = "/orders/" + orderId + "/fulfillments/" + fulfillmentId + ".json";
        
        return restClient.get(shop, accessToken, endpoint)
            .map(response -> {
                try {
                    var data = response.get("fulfillment");
                    return objectMapper.convertValue(data, Fulfillment.class);
                } catch (Exception e) {
                    log.error("Failed to parse fulfillment response", e);
                    throw new RuntimeException("Failed to parse fulfillment response", e);
                }
            });
    }
    
    /**
     * @deprecated The REST endpoint that creates a fulfillment for an order no longer exists: fulfillments
     *             are created for fulfillment orders. Use
     *             {@link FulfillmentGraphQLService#createFulfillment(String, String, String, Map)}.
     *             This method fails without calling Shopify.
     */
    @Deprecated
    public Mono<Fulfillment> createFulfillment(String shop, String accessToken, String orderId, CreateFulfillmentRequest request) {
        return Mono.error(new UnsupportedOperationException(
            "POST orders/{id}/fulfillments.json no longer exists; use FulfillmentGraphQLService.createFulfillment"));
    }

    /**
     * @deprecated The REST endpoint that updates a fulfillment no longer exists; only its tracking
     *             information can be updated. Use
     *             {@link #updateTrackingInfo(String, String, String, String, TrackingInfo)}, which this method calls.
     */
    @Deprecated
    public Mono<Fulfillment> updateFulfillment(String shop, String accessToken, String orderId, String fulfillmentId, UpdateFulfillmentRequest request) {
        TrackingInfo trackingInfo = TrackingInfo.builder()
            .trackingNumber(request.getTrackingNumber())
            .trackingNumbers(request.getTrackingNumbers())
            .trackingCompany(request.getTrackingCompany())
            .trackingUrls(request.getTrackingUrls())
            .notifyCustomer(request.getNotifyCustomer())
            .build();
        return updateTrackingInfo(shop, accessToken, orderId, fulfillmentId, trackingInfo);
    }

    /**
     * @deprecated The REST endpoint that completes a fulfillment no longer exists and has no replacement.
     *             This method fails without calling Shopify.
     */
    @Deprecated
    public Mono<Fulfillment> completeFulfillment(String shop, String accessToken, String orderId, String fulfillmentId) {
        return Mono.error(new UnsupportedOperationException("fulfillments/{id}/complete.json no longer exists"));
    }

    /**
     * @deprecated The REST endpoint that opens a fulfillment no longer exists and has no replacement.
     *             This method fails without calling Shopify.
     */
    @Deprecated
    public Mono<Fulfillment> openFulfillment(String shop, String accessToken, String orderId, String fulfillmentId) {
        return Mono.error(new UnsupportedOperationException("fulfillments/{id}/open.json no longer exists"));
    }

    public Mono<Fulfillment> cancelFulfillment(String shop, String accessToken, String orderId, String fulfillmentId) {
        String endpoint = "/fulfillments/" + fulfillmentId + "/cancel.json";

        return restClient.post(shop, accessToken, endpoint, Map.of())
            .map(response -> {
                try {
                    var data = response.get("fulfillment");
                    return objectMapper.convertValue(data, Fulfillment.class);
                } catch (Exception e) {
                    log.error("Failed to parse cancel fulfillment response", e);
                    throw new RuntimeException("Failed to parse cancel fulfillment response", e);
                }
            });
    }
    
    public Mono<Fulfillment> updateTrackingInfo(String shop, String accessToken, String orderId, String fulfillmentId, TrackingInfo trackingInfo) {
        String endpoint = "/fulfillments/" + fulfillmentId + "/update_tracking.json";

        // The endpoint takes one tracking number and URL, nested under tracking_info
        Map<String, Object> tracking = new HashMap<>();
        String number = trackingInfo.getTrackingNumber();
        if (number == null && trackingInfo.getTrackingNumbers() != null && !trackingInfo.getTrackingNumbers().isEmpty()) {
            number = trackingInfo.getTrackingNumbers().get(0);
        }
        if (number != null) {
            tracking.put("number", number);
        }
        if (trackingInfo.getTrackingCompany() != null) {
            tracking.put("company", trackingInfo.getTrackingCompany());
        }
        if (trackingInfo.getTrackingUrls() != null && !trackingInfo.getTrackingUrls().isEmpty()) {
            tracking.put("url", trackingInfo.getTrackingUrls().get(0));
        }
        Map<String, Object> fulfillment = new HashMap<>();
        fulfillment.put("tracking_info", tracking);
        if (trackingInfo.getNotifyCustomer() != null) {
            fulfillment.put("notify_customer", trackingInfo.getNotifyCustomer());
        }

        return restClient.post(shop, accessToken, endpoint, Map.of("fulfillment", fulfillment))
            .map(response -> {
                try {
                    var data = response.get("fulfillment");
                    return objectMapper.convertValue(data, Fulfillment.class);
                } catch (Exception e) {
                    log.error("Failed to parse update tracking response", e);
                    throw new RuntimeException("Failed to parse update tracking response", e);
                }
            });
    }
    
    @lombok.Data
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    @lombok.Builder
    public static class CreateFulfillmentRequest {
        private String locationId;
        private String trackingNumber;
        private List<String> trackingNumbers;
        private String trackingCompany;
        private List<String> trackingUrls;
        private Boolean notifyCustomer;
        private List<FulfillmentLineItemRequest> lineItems;
        private String service;
        private String shipmentStatus;
        
        @lombok.Data
        @lombok.NoArgsConstructor
        @lombok.AllArgsConstructor
        @lombok.Builder
        public static class FulfillmentLineItemRequest {
            private String id;
            private Integer quantity;
        }
    }
    
    @lombok.Data
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    @lombok.Builder
    public static class UpdateFulfillmentRequest {
        private String trackingNumber;
        private List<String> trackingNumbers;
        private String trackingCompany;
        private List<String> trackingUrls;
        private Boolean notifyCustomer;
    }
    
    @lombok.Data
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    @lombok.Builder
    public static class TrackingInfo {
        private String trackingNumber;
        private List<String> trackingNumbers;
        private String trackingCompany;
        private List<String> trackingUrls;
        private Boolean notifyCustomer;
    }
}