package io.github.astroryan.commerce.shopify.ratelimit;

import io.github.astroryan.commerce.http.LeakyBucketThrottle;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Service for managing rate limiting across different Shopify API types.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RateLimitService {
    
    private final RateLimitConfig config;
    private final Map<String, LeakyBucketThrottle> rateLimiters = new ConcurrentHashMap<>();
    
    // Rate limiter keys
    private static final String REST_LIMITER_KEY = "rest";
    private static final String GRAPHQL_LIMITER_KEY = "graphql";
    
    /**
     * Acquires permission to make a REST API request.
     */
    public Mono<Void> acquireRestPermit() {
        return getRestRateLimiter().acquire();
    }
    
    /**
     * Acquires permission to make a GraphQL API request.
     */
    public Mono<Void> acquireGraphQLPermit() {
        return getGraphQLRateLimiter().acquire();
    }
    
    /**
     * Acquires permission to make a GraphQL API request with custom cost.
     */
    public Mono<Void> acquireGraphQLPermit(int cost) {
        return getGraphQLRateLimiter().acquire(cost);
    }
    
    /**
     * Updates REST rate limiter based on Shopify API response headers.
     */
    public void updateRestLimitsFromHeaders(Map<String, String> headers) {
        // Header names are case-insensitive; HTTP/2 delivers them in lower case
        String callLimit = headers.entrySet().stream()
            .filter(header -> "X-Shopify-Shop-Api-Call-Limit".equalsIgnoreCase(header.getKey()))
            .map(Map.Entry::getValue)
            .findFirst()
            .orElse(null);

        if (callLimit != null && callLimit.contains("/")) {
            try {
                String[] parts = callLimit.split("/");
                int used = Integer.parseInt(parts[0]);
                int max = Integer.parseInt(parts[1]);
                int remaining = max - used;
                
                getRestRateLimiter().updateFromHeaders(remaining, max);
                
                log.debug("Updated REST rate limiter from headers: {}/{} ({}% used)", 
                    used, max, (used * 100.0 / max));
                    
            } catch (NumberFormatException e) {
                log.warn("Failed to parse REST API call limit header: {}", callLimit);
            }
        }
    }
    
    /**
     * Updates GraphQL rate limiter based on GraphQL response extensions.
     */
    public void updateGraphQLLimitsFromResponse(Map<String, Object> extensions) {
        if (extensions == null) {
            return;
        }
        
        Object cost = extensions.get("cost");
        if (cost instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> costData = (Map<String, Object>) cost;
            
            Object throttleStatus = costData.get("throttleStatus");
            if (throttleStatus instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<String, Object> throttleData = (Map<String, Object>) throttleStatus;
                
                Object currentlyAvailable = throttleData.get("currentlyAvailable");
                Object maximumAvailable = throttleData.get("maximumAvailable");
                Object restoreRate = throttleData.get("restoreRate");

                if (currentlyAvailable instanceof Number && maximumAvailable instanceof Number) {
                    int available = ((Number) currentlyAvailable).intValue();
                    int maximum = ((Number) maximumAvailable).intValue();

                    if (restoreRate instanceof Number) {
                        // Bucket size and restore rate depend on the shop's plan: take both from Shopify
                        getGraphQLRateLimiter().updateFromThrottleStatus(available, maximum, ((Number) restoreRate).intValue());
                    } else {
                        getGraphQLRateLimiter().updateFromHeaders(available, maximum);
                    }

                    log.debug("Updated GraphQL rate limiter from response: {}/{} available", 
                        available, maximum);
                }
            }
        }
    }
    
    /**
     * Checks if a REST request can be made without waiting.
     */
    public boolean canMakeRestRequest() {
        return getRestRateLimiter().tryAcquire();
    }
    
    /**
     * Checks if a GraphQL request can be made without waiting.
     */
    public boolean canMakeGraphQLRequest() {
        return getGraphQLRateLimiter().tryAcquire();
    }
    
    /**
     * Checks if a GraphQL request with specific cost can be made without waiting.
     */
    public boolean canMakeGraphQLRequest(int cost) {
        return getGraphQLRateLimiter().tryAcquire(cost);
    }
    
    /**
     * Gets the current state of all rate limiters.
     */
    public RateLimitStatus getStatus() {
        return RateLimitStatus.builder()
            .restState(getRestRateLimiter().getState())
            .graphQLState(getGraphQLRateLimiter().getState())
            .config(config)
            .build();
    }
    
    /**
     * Resets all rate limiters to full capacity.
     */
    public void resetAll() {
        rateLimiters.values().forEach(LeakyBucketThrottle::reset);
        log.info("Reset all rate limiters");
    }
    
    /**
     * Resets REST rate limiter.
     */
    public void resetRest() {
        getRestRateLimiter().reset();
        log.info("Reset REST rate limiter");
    }
    
    /**
     * Resets GraphQL rate limiter.
     */
    public void resetGraphQL() {
        getGraphQLRateLimiter().reset();
        log.info("Reset GraphQL rate limiter");
    }
    
    /**
     * Gets or creates the REST API rate limiter.
     */
    private LeakyBucketThrottle getRestRateLimiter() {
        return rateLimiters.computeIfAbsent(REST_LIMITER_KEY, key -> 
            new LeakyBucketThrottle(
                "REST API", 
                config.getRestBucketCapacity(),
                config.getMaxRestRequestsPerSecond(),
                config.getMaxWaitTime()
            )
        );
    }
    
    /**
     * Gets or creates the GraphQL API rate limiter.
     */
    private LeakyBucketThrottle getGraphQLRateLimiter() {
        return rateLimiters.computeIfAbsent(GRAPHQL_LIMITER_KEY, key -> 
            new LeakyBucketThrottle(
                "GraphQL API", 
                config.getGraphQLBucketCapacity(),
                config.getMaxGraphQLRequestsPerSecond(),
                config.getMaxWaitTime()
            )
        );
    }
    
    /**
     * Creates a custom rate limiter with specified parameters.
     */
    public LeakyBucketThrottle createCustomRateLimiter(String name, int capacity, int refillRate) {
        LeakyBucketThrottle limiter = new LeakyBucketThrottle(name, capacity, refillRate, config.getMaxWaitTime());
        rateLimiters.put(name, limiter);
        return limiter;
    }
    
    /**
     * Gets a custom rate limiter by name.
     */
    public LeakyBucketThrottle getRateLimiter(String name) {
        return rateLimiters.get(name);
    }
    
    /**
     * Status of all rate limiters.
     */
    @lombok.Data
    @lombok.Builder
    public static class RateLimitStatus {
        private final LeakyBucketThrottle.State restState;
        private final LeakyBucketThrottle.State graphQLState;
        private final RateLimitConfig config;
        
        public boolean isRestThrottled() {
            return restState.getAvailableTokens() < 5; // Consider throttled if < 5 requests available
        }
        
        public boolean isGraphQLThrottled() {
            return graphQLState.getAvailableTokens() < 100; // Consider throttled if < 100 cost available
        }
        
        public boolean isAnyThrottled() {
            return isRestThrottled() || isGraphQLThrottled();
        }
    }
}