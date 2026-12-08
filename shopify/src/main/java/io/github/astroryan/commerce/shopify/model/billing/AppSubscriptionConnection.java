package io.github.astroryan.commerce.shopify.model.billing;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import io.github.astroryan.commerce.shopify.model.common.Connection;
import io.github.astroryan.commerce.shopify.model.common.Edge;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;

import java.util.List;
import java.util.stream.Collectors;

public class AppSubscriptionConnection extends Connection<AppSubscription> {
    
    private List<AppSubscriptionEdge> appSubscriptionEdges;
    private PageInfo pageInfo;

    @Override
    @JsonIgnore
    public List<Edge<AppSubscription>> getEdges() {
        return appSubscriptionEdges != null ? 
            appSubscriptionEdges.stream().map(edge -> (Edge<AppSubscription>) edge).collect(Collectors.toList()) : 
            null;
    }
    
    @Override
    @JsonIgnore
    public void setEdges(List<Edge<AppSubscription>> edges) {
        this.appSubscriptionEdges = edges != null ?
            edges.stream().map(edge -> (AppSubscriptionEdge) edge).collect(Collectors.toList()) :
            null;
    }
    
    public List<AppSubscriptionEdge> getAppSubscriptionEdges() {
        return appSubscriptionEdges;
    }
    
    // Jackson must bind "edges" here: the inherited setter receives plain Edge objects and its cast fails
    @JsonSetter("edges")
    public void setAppSubscriptionEdges(List<AppSubscriptionEdge> edges) {
        this.appSubscriptionEdges = edges;
    }
    
    @Override
    public PageInfo getPageInfo() {
        return pageInfo;
    }
    
    @Override
    public void setPageInfo(PageInfo pageInfo) {
        this.pageInfo = pageInfo;
    }
    
    public static class AppSubscriptionEdge extends Edge<AppSubscription> {
        private String cursor;
        private AppSubscription node;
        
        @Override
        public String getCursor() {
            return cursor;
        }
        
        @Override
        public void setCursor(String cursor) {
            this.cursor = cursor;
        }
        
        @Override
        public AppSubscription getNode() {
            return node;
        }
        
        @Override
        public void setNode(AppSubscription node) {
            this.node = node;
        }
    }
}