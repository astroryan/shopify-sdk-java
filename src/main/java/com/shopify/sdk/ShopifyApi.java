package com.shopify.sdk;

import com.shopify.sdk.auth.JwtTokenValidator;
import com.shopify.sdk.auth.ShopifyOAuth;
import com.shopify.sdk.client.ShopifyGraphQLClient;
import com.shopify.sdk.client.ShopifyRestClient;
import com.shopify.sdk.config.ShopifyAuthContext;
import com.shopify.sdk.service.order.OrderService;
import com.shopify.sdk.service.product.ProductService;
import com.shopify.sdk.service.rest.RestOrderService;
import com.shopify.sdk.service.rest.RestProductService;
import com.shopify.sdk.service.billing.BillingService;
import com.shopify.sdk.service.inventory.InventoryService;
import com.shopify.sdk.service.fulfillment.FulfillmentService;
import com.shopify.sdk.service.metafield.MetafieldService;
import com.shopify.sdk.service.location.LocationService;
import com.shopify.sdk.service.discount.DiscountService;
import com.shopify.sdk.service.discount.DiscountGraphQLService;
import com.shopify.sdk.service.giftcard.GiftCardService;
import com.shopify.sdk.service.draftorder.DraftOrderService;
import com.shopify.sdk.service.bulk.BulkOperationService;
import com.shopify.sdk.service.file.FileUploadService;
import com.shopify.sdk.service.proxy.AppProxyService;
import com.shopify.sdk.service.scripttag.ScriptTagService;
import com.shopify.sdk.service.customer.CustomerService;
import com.shopify.sdk.service.onlinestore.PageService;
import com.shopify.sdk.service.onlinestore.BlogService;
import com.shopify.sdk.service.onlinestore.ThemeService;
import com.shopify.sdk.service.onlinestore.NavigationService;
import com.shopify.sdk.service.shipping.ShippingService;
import com.shopify.sdk.service.b2b.CompanyService;
import com.shopify.sdk.service.market.MarketService;
import com.shopify.sdk.service.shop.ShopService;
import com.shopify.sdk.service.app.AppService;
import com.shopify.sdk.service.webhook.WebhookSubscriptionService;
import com.shopify.sdk.service.payment.PaymentService;
import com.shopify.sdk.service.collection.CollectionService;
import com.shopify.sdk.service.refund.RefundService;
import com.shopify.sdk.service.returns.ReturnService;
import com.shopify.sdk.service.transaction.TransactionService;
import com.shopify.sdk.service.subscription.SubscriptionService;
import com.shopify.sdk.service.publication.PublicationService;
import com.shopify.sdk.service.translation.TranslationService;
import com.shopify.sdk.service.pricelist.PriceListService;
import com.shopify.sdk.service.analytics.AnalyticsService;
import com.shopify.sdk.service.marketing.MarketingService;
import com.shopify.sdk.service.checkout.CheckoutBrandingService;
import com.shopify.sdk.service.metaobject.MetaobjectService;
import com.shopify.sdk.service.abandonedcheckout.AbandonedCheckoutService;
import com.shopify.sdk.service.fulfillment.FulfillmentGraphQLService;
import com.shopify.sdk.service.location.LocationGraphQLService;
import com.shopify.sdk.service.giftcard.GiftCardGraphQLService;
import com.shopify.sdk.service.storecredit.StoreCreditService;
import com.shopify.sdk.service.catalog.CatalogService;
import com.shopify.sdk.service.staff.StaffMemberService;
import com.shopify.sdk.service.taxonomy.TaxonomyService;
import com.shopify.sdk.service.deliverypromise.DeliveryPromiseService;
import com.shopify.sdk.service.businessentity.BusinessEntityService;
import com.shopify.sdk.service.storefrontaccesstoken.StorefrontAccessTokenService;
import com.shopify.sdk.service.carttransform.CartTransformService;
import com.shopify.sdk.service.mobileplatform.MobilePlatformAppService;
import com.shopify.sdk.service.validation.ValidationService;
import com.shopify.sdk.service.savedsearch.SavedSearchService;
import com.shopify.sdk.service.dataprivacy.DataPrivacyService;
import com.shopify.sdk.service.tag.TagService;
import com.shopify.sdk.service.orderedit.OrderEditService;
import com.shopify.sdk.service.invoice.InvoiceService;
import com.shopify.sdk.client.StorefrontGraphQLClient;
import com.shopify.sdk.service.storefront.StorefrontCartService;
import com.shopify.sdk.service.storefront.StorefrontCustomerService;
import com.shopify.sdk.service.storefront.StorefrontProductService;
import com.shopify.sdk.service.storefront.StorefrontCollectionService;
import com.shopify.sdk.service.storefront.StorefrontShopService;
import com.shopify.sdk.service.storefront.StorefrontSearchService;
import com.shopify.sdk.service.storefront.StorefrontArticleService;
import com.shopify.sdk.service.storefront.StorefrontMetaobjectService;
import com.shopify.sdk.ratelimit.RateLimitService;
import com.shopify.sdk.retry.RetryService;
import com.shopify.sdk.monitoring.MonitoringService;
import com.shopify.sdk.session.SessionManager;
import com.shopify.sdk.webhook.WebhookProcessor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Main entry point for the Shopify SDK.
 * This is the Java equivalent of the Node.js shopifyApi() factory function.
 */
@Component
@RequiredArgsConstructor
public class ShopifyApi {
    
    private final ShopifyAuthContext context;
    private final ShopifyGraphQLClient graphQLClient;
    private final ShopifyRestClient restClient;
    private final ProductService productService;
    private final OrderService orderService;
    private final RestProductService restProductService;
    private final RestOrderService restOrderService;
    private final BillingService billingService;
    private final InventoryService inventoryService;
    private final FulfillmentService fulfillmentService;
    private final MetafieldService metafieldService;
    private final LocationService locationService;
    private final DiscountService discountService;
    private final DiscountGraphQLService discountGraphQLService;
    private final GiftCardService giftCardService;
    private final DraftOrderService draftOrderService;
    private final BulkOperationService bulkOperationService;
    private final FileUploadService fileUploadService;
    private final AppProxyService appProxyService;
    private final ScriptTagService scriptTagService;
    private final CustomerService customerService;
    private final PageService pageService;
    private final BlogService blogService;
    private final ThemeService themeService;
    private final NavigationService navigationService;
    private final ShippingService shippingService;
    private final CompanyService companyService;
    private final MarketService marketService;
    private final ShopService shopService;
    private final AppService appService;
    private final WebhookSubscriptionService webhookSubscriptionService;
    private final PaymentService paymentService;
    private final CollectionService collectionService;
    private final RefundService refundService;
    private final ReturnService returnService;
    private final TransactionService transactionService;
    private final SubscriptionService subscriptionService;
    private final PublicationService publicationService;
    private final TranslationService translationService;
    private final PriceListService priceListService;
    private final AnalyticsService analyticsService;
    private final MarketingService marketingService;
    private final CheckoutBrandingService checkoutBrandingService;
    private final MetaobjectService metaobjectService;
    private final AbandonedCheckoutService abandonedCheckoutService;
    private final FulfillmentGraphQLService fulfillmentGraphQLService;
    private final LocationGraphQLService locationGraphQLService;
    private final GiftCardGraphQLService giftCardGraphQLService;
    private final StoreCreditService storeCreditService;
    private final CatalogService catalogService;
    private final StaffMemberService staffMemberService;
    private final TaxonomyService taxonomyService;
    private final DeliveryPromiseService deliveryPromiseService;
    private final BusinessEntityService businessEntityService;
    private final StorefrontAccessTokenService storefrontAccessTokenService;
    private final CartTransformService cartTransformService;
    private final MobilePlatformAppService mobilePlatformAppService;
    private final ValidationService validationService;
    private final SavedSearchService savedSearchService;
    private final DataPrivacyService dataPrivacyService;
    private final TagService tagService;
    private final OrderEditService orderEditService;
    private final InvoiceService invoiceService;
    private final StorefrontGraphQLClient storefrontGraphQLClient;
    private final StorefrontCartService storefrontCartService;
    private final StorefrontCustomerService storefrontCustomerService;
    private final StorefrontProductService storefrontProductService;
    private final StorefrontCollectionService storefrontCollectionService;
    private final StorefrontShopService storefrontShopService;
    private final StorefrontSearchService storefrontSearchService;
    private final StorefrontArticleService storefrontArticleService;
    private final StorefrontMetaobjectService storefrontMetaobjectService;
    private final RateLimitService rateLimitService;
    private final RetryService retryService;
    private final MonitoringService monitoringService;
    private final ShopifyOAuth shopifyOAuth;
    private final JwtTokenValidator jwtTokenValidator;
    private final SessionManager sessionManager;
    private final WebhookProcessor webhookProcessor;
    
    /**
     * Gets the current configuration context.
     *
     * @return the configuration context
     */
    public ShopifyAuthContext getConfig() {
        return context;
    }
    
    /**
     * Gets the GraphQL client for direct GraphQL operations.
     *
     * @return the GraphQL client
     */
    public ShopifyGraphQLClient getGraphQLClient() {
        return graphQLClient;
    }
    
    /**
     * Gets the REST client for direct REST API operations.
     *
     * @return the REST client
     */
    public ShopifyRestClient getRestClient() {
        return restClient;
    }
    
    /**
     * Gets the product service for product-related operations.
     *
     * @return the product service
     */
    public ProductService getProducts() {
        return productService;
    }
    
    /**
     * Gets the order service for order-related operations.
     *
     * @return the order service
     */
    public OrderService getOrders() {
        return orderService;
    }
    
    /**
     * Gets the REST product service for REST API product operations.
     *
     * @return the REST product service
     */
    public RestProductService getRestProducts() {
        return restProductService;
    }
    
    /**
     * Gets the REST order service for REST API order operations.
     *
     * @return the REST order service
     */
    public RestOrderService getRestOrders() {
        return restOrderService;
    }
    
    /**
     * Gets the billing service for subscription and payment operations.
     *
     * @return the billing service
     */
    public BillingService getBilling() {
        return billingService;
    }
    
    /**
     * Gets the inventory service for inventory management operations.
     *
     * @return the inventory service
     */
    public InventoryService getInventory() {
        return inventoryService;
    }
    
    /**
     * Gets the fulfillment service for order fulfillment operations.
     *
     * @return the fulfillment service
     */
    public FulfillmentService getFulfillment() {
        return fulfillmentService;
    }
    
    /**
     * Gets the metafield service for metadata management operations.
     *
     * @return the metafield service
     */
    public MetafieldService getMetafields() {
        return metafieldService;
    }
    
    /**
     * Gets the location service for store location operations.
     *
     * @return the location service
     */
    public LocationService getLocations() {
        return locationService;
    }
    
    /**
     * Gets the discount service for price rules and discount operations (REST API).
     *
     * @return the discount service
     */
    public DiscountService getDiscounts() {
        return discountService;
    }

    /**
     * Gets the discount GraphQL service for GraphQL-based discount operations.
     *
     * @return the discount GraphQL service
     */
    public DiscountGraphQLService getDiscountsGraphQL() {
        return discountGraphQLService;
    }

    /**
     * Gets the gift card service for gift card management operations.
     *
     * @return the gift card service
     */
    public GiftCardService getGiftCards() {
        return giftCardService;
    }
    
    /**
     * Gets the draft order service for draft order operations.
     *
     * @return the draft order service
     */
    public DraftOrderService getDraftOrders() {
        return draftOrderService;
    }
    
    /**
     * Gets the bulk operation service for bulk data operations.
     *
     * @return the bulk operation service
     */
    public BulkOperationService getBulkOperations() {
        return bulkOperationService;
    }
    
    /**
     * Gets the file upload service for file upload operations.
     *
     * @return the file upload service
     */
    public FileUploadService getFileUpload() {
        return fileUploadService;
    }
    
    /**
     * Gets the app proxy service for proxy request validation.
     *
     * @return the app proxy service
     */
    public AppProxyService getAppProxy() {
        return appProxyService;
    }
    
    /**
     * Gets the script tag service for script tag management.
     *
     * @return the script tag service
     */
    public ScriptTagService getScriptTags() {
        return scriptTagService;
    }

    /**
     * Gets the customer service for customer management operations.
     *
     * @return the customer service
     */
    public CustomerService getCustomers() {
        return customerService;
    }

    /**
     * Gets the page service for online store page operations.
     *
     * @return the page service
     */
    public PageService getPages() {
        return pageService;
    }

    /**
     * Gets the blog service for blog and article operations.
     *
     * @return the blog service
     */
    public BlogService getBlogs() {
        return blogService;
    }

    /**
     * Gets the theme service for theme management operations.
     *
     * @return the theme service
     */
    public ThemeService getThemes() {
        return themeService;
    }

    /**
     * Gets the navigation service for menu operations.
     *
     * @return the navigation service
     */
    public NavigationService getNavigation() {
        return navigationService;
    }

    /**
     * Gets the shipping service for carrier and delivery operations.
     *
     * @return the shipping service
     */
    public ShippingService getShipping() {
        return shippingService;
    }

    /**
     * Gets the company service for B2B commerce operations.
     *
     * @return the company service
     */
    public CompanyService getCompanies() {
        return companyService;
    }

    /**
     * Gets the market service for market management operations.
     *
     * @return the market service
     */
    public MarketService getMarkets() {
        return marketService;
    }

    /**
     * Gets the shop service for shop property operations.
     *
     * @return the shop service
     */
    public ShopService getShop() {
        return shopService;
    }

    /**
     * Gets the app service for app installation management.
     *
     * @return the app service
     */
    public AppService getApps() {
        return appService;
    }

    /**
     * Gets the webhook subscription service for GraphQL webhook operations.
     *
     * @return the webhook subscription service
     */
    public WebhookSubscriptionService getWebhookSubscriptions() {
        return webhookSubscriptionService;
    }

    /**
     * Gets the payment service for Shopify Payments operations.
     *
     * @return the payment service
     */
    public PaymentService getPayments() {
        return paymentService;
    }

    /**
     * Gets the collection service for collection management operations.
     *
     * @return the collection service
     */
    public CollectionService getCollections() {
        return collectionService;
    }

    /**
     * Gets the refund service for refund operations.
     *
     * @return the refund service
     */
    public RefundService getRefunds() {
        return refundService;
    }

    /**
     * Gets the return service for return operations.
     *
     * @return the return service
     */
    public ReturnService getReturns() {
        return returnService;
    }

    /**
     * Gets the transaction service for transaction operations.
     *
     * @return the transaction service
     */
    public TransactionService getTransactions() {
        return transactionService;
    }

    /**
     * Gets the subscription service for selling plan and subscription operations.
     *
     * @return the subscription service
     */
    public SubscriptionService getSubscriptions() {
        return subscriptionService;
    }

    /**
     * Gets the publication service for publication operations.
     *
     * @return the publication service
     */
    public PublicationService getPublications() {
        return publicationService;
    }

    /**
     * Gets the translation service for translation operations.
     *
     * @return the translation service
     */
    public TranslationService getTranslations() {
        return translationService;
    }

    /**
     * Gets the price list service for B2B pricing operations.
     *
     * @return the price list service
     */
    public PriceListService getPriceLists() {
        return priceListService;
    }

    /**
     * Gets the analytics service for ShopifyQL queries and reports.
     *
     * @return the analytics service
     */
    public AnalyticsService getAnalytics() {
        return analyticsService;
    }

    /**
     * Gets the marketing service for marketing activities.
     *
     * @return the marketing service
     */
    public MarketingService getMarketing() {
        return marketingService;
    }

    /**
     * Gets the checkout branding service for checkout customization.
     *
     * @return the checkout branding service
     */
    public CheckoutBrandingService getCheckoutBranding() {
        return checkoutBrandingService;
    }

    public MetaobjectService getMetaobjects() { return metaobjectService; }
    public AbandonedCheckoutService getAbandonedCheckouts() { return abandonedCheckoutService; }
    public FulfillmentGraphQLService getFulfillmentGraphQL() { return fulfillmentGraphQLService; }
    public LocationGraphQLService getLocationsGraphQL() { return locationGraphQLService; }
    public GiftCardGraphQLService getGiftCardsGraphQL() { return giftCardGraphQLService; }
    public StoreCreditService getStoreCredit() { return storeCreditService; }
    public CatalogService getCatalogs() { return catalogService; }
    public StaffMemberService getStaffMembers() { return staffMemberService; }
    public TaxonomyService getTaxonomy() { return taxonomyService; }
    public DeliveryPromiseService getDeliveryPromises() { return deliveryPromiseService; }
    public BusinessEntityService getBusinessEntities() { return businessEntityService; }
    public StorefrontAccessTokenService getStorefrontAccessTokens() { return storefrontAccessTokenService; }
    public CartTransformService getCartTransforms() { return cartTransformService; }
    public MobilePlatformAppService getMobilePlatformApps() { return mobilePlatformAppService; }
    public ValidationService getValidations() { return validationService; }
    public SavedSearchService getSavedSearches() { return savedSearchService; }
    public DataPrivacyService getDataPrivacy() { return dataPrivacyService; }
    public TagService getTags() { return tagService; }
    public OrderEditService getOrderEdits() { return orderEditService; }
    public InvoiceService getInvoices() { return invoiceService; }

    // Storefront API Services

    /**
     * Gets the Storefront GraphQL client for direct Storefront API operations.
     *
     * @return the Storefront GraphQL client
     */
    public StorefrontGraphQLClient getStorefrontGraphQLClient() {
        return storefrontGraphQLClient;
    }

    /**
     * Gets the Storefront cart service for shopping cart operations.
     *
     * @return the Storefront cart service
     */
    public StorefrontCartService getStorefrontCart() {
        return storefrontCartService;
    }

    /**
     * Gets the Storefront customer service for customer authentication and account operations.
     *
     * @return the Storefront customer service
     */
    public StorefrontCustomerService getStorefrontCustomer() {
        return storefrontCustomerService;
    }

    /**
     * Gets the Storefront product service for product browsing operations.
     *
     * @return the Storefront product service
     */
    public StorefrontProductService getStorefrontProducts() {
        return storefrontProductService;
    }

    /**
     * Gets the Storefront collection service for collection browsing operations.
     *
     * @return the Storefront collection service
     */
    public StorefrontCollectionService getStorefrontCollections() {
        return storefrontCollectionService;
    }

    /**
     * Gets the Storefront shop service for shop info and content operations.
     *
     * @return the Storefront shop service
     */
    public StorefrontShopService getStorefrontShop() {
        return storefrontShopService;
    }

    /**
     * Gets the Storefront search service for predictive search operations.
     *
     * @return the Storefront search service
     */
    public StorefrontSearchService getStorefrontSearch() {
        return storefrontSearchService;
    }

    /**
     * Gets the Storefront article service for blog and article operations.
     *
     * @return the Storefront article service
     */
    public StorefrontArticleService getStorefrontArticles() {
        return storefrontArticleService;
    }

    /**
     * Gets the Storefront metaobject service for custom content types.
     *
     * @return the Storefront metaobject service
     */
    public StorefrontMetaobjectService getStorefrontMetaobjects() {
        return storefrontMetaobjectService;
    }

    /**
     * Gets the rate limit service for managing API rate limits.
     *
     * @return the rate limit service
     */
    public RateLimitService getRateLimit() {
        return rateLimitService;
    }
    
    /**
     * Gets the retry service for handling automatic retries.
     *
     * @return the retry service
     */
    public RetryService getRetry() {
        return retryService;
    }
    
    /**
     * Gets the monitoring service for tracking API metrics.
     *
     * @return the monitoring service
     */
    public MonitoringService getMonitoring() {
        return monitoringService;
    }
    
    /**
     * Gets the OAuth helper for authentication operations.
     *
     * @return the OAuth helper
     */
    public ShopifyOAuth getOAuth() {
        return shopifyOAuth;
    }
    
    /**
     * Gets the JWT token validator.
     *
     * @return the JWT token validator
     */
    public JwtTokenValidator getJwtValidator() {
        return jwtTokenValidator;
    }
    
    /**
     * Gets the session manager.
     *
     * @return the session manager
     */
    public SessionManager getSessionManager() {
        return sessionManager;
    }
    
    /**
     * Gets the webhook processor for handling webhook events.
     *
     * @return the webhook processor
     */
    public WebhookProcessor getWebhooks() {
        return webhookProcessor;
    }
    
    /**
     * Creates a convenience method for accessing GraphQL client with shop and token.
     *
     * @param shop the shop domain
     * @param accessToken the access token
     * @return a pre-configured client wrapper
     */
    public ShopifyClientWrapper forShop(String shop, String accessToken) {
        return new ShopifyClientWrapper(shop, accessToken, this);
    }
    
    /**
     * Wrapper class that provides a convenient API for a specific shop.
     */
    public static class ShopifyClientWrapper {
        private final String shop;
        private final String accessToken;
        private final ShopifyApi api;
        
        public ShopifyClientWrapper(String shop, String accessToken, ShopifyApi api) {
            this.shop = shop;
            this.accessToken = accessToken;
            this.api = api;
        }
        
        public ProductService products() {
            return api.getProducts();
        }
        
        public OrderService orders() {
            return api.getOrders();
        }
        
        public ShopifyGraphQLClient graphql() {
            return api.getGraphQLClient();
        }
        
        public ShopifyRestClient rest() {
            return api.getRestClient();
        }
        
        public RestProductService restProducts() {
            return api.getRestProducts();
        }
        
        public RestOrderService restOrders() {
            return api.getRestOrders();
        }
        
        public BillingService billing() {
            return api.getBilling();
        }
        
        public InventoryService inventory() {
            return api.getInventory();
        }
        
        public FulfillmentService fulfillment() {
            return api.getFulfillment();
        }
        
        public MetafieldService metafields() {
            return api.getMetafields();
        }
        
        public LocationService locations() {
            return api.getLocations();
        }
        
        public DiscountService discounts() {
            return api.getDiscounts();
        }

        public DiscountGraphQLService discountsGraphQL() {
            return api.getDiscountsGraphQL();
        }

        public GiftCardService giftCards() {
            return api.getGiftCards();
        }
        
        public DraftOrderService draftOrders() {
            return api.getDraftOrders();
        }
        
        public BulkOperationService bulkOperations() {
            return api.getBulkOperations();
        }
        
        public FileUploadService fileUpload() {
            return api.getFileUpload();
        }
        
        public AppProxyService appProxy() {
            return api.getAppProxy();
        }
        
        public ScriptTagService scriptTags() {
            return api.getScriptTags();
        }

        public CustomerService customers() {
            return api.getCustomers();
        }

        public PageService pages() {
            return api.getPages();
        }

        public BlogService blogs() {
            return api.getBlogs();
        }

        public ThemeService themes() {
            return api.getThemes();
        }

        public NavigationService navigation() {
            return api.getNavigation();
        }

        public ShippingService shipping() {
            return api.getShipping();
        }

        public CompanyService companies() {
            return api.getCompanies();
        }

        public MarketService markets() {
            return api.getMarkets();
        }

        public ShopService shop() {
            return api.getShop();
        }

        public AppService apps() {
            return api.getApps();
        }

        public WebhookSubscriptionService webhookSubscriptions() {
            return api.getWebhookSubscriptions();
        }

        public PaymentService payments() {
            return api.getPayments();
        }

        public CollectionService collections() {
            return api.getCollections();
        }

        public RefundService refunds() {
            return api.getRefunds();
        }

        public ReturnService returns() {
            return api.getReturns();
        }

        public TransactionService transactions() {
            return api.getTransactions();
        }

        public SubscriptionService subscriptions() {
            return api.getSubscriptions();
        }

        public PublicationService publications() {
            return api.getPublications();
        }

        public TranslationService translations() {
            return api.getTranslations();
        }

        public PriceListService priceLists() {
            return api.getPriceLists();
        }

        public AnalyticsService analytics() {
            return api.getAnalytics();
        }

        public MarketingService marketing() {
            return api.getMarketing();
        }

        public CheckoutBrandingService checkoutBranding() {
            return api.getCheckoutBranding();
        }

        public MetaobjectService metaobjects() { return api.getMetaobjects(); }
        public AbandonedCheckoutService abandonedCheckouts() { return api.getAbandonedCheckouts(); }
        public FulfillmentGraphQLService fulfillmentGraphQL() { return api.getFulfillmentGraphQL(); }
        public LocationGraphQLService locationsGraphQL() { return api.getLocationsGraphQL(); }
        public GiftCardGraphQLService giftCardsGraphQL() { return api.getGiftCardsGraphQL(); }
        public StoreCreditService storeCredit() { return api.getStoreCredit(); }
        public CatalogService catalogs() { return api.getCatalogs(); }
        public StaffMemberService staffMembers() { return api.getStaffMembers(); }
        public TaxonomyService taxonomy() { return api.getTaxonomy(); }
        public DeliveryPromiseService deliveryPromises() { return api.getDeliveryPromises(); }
        public BusinessEntityService businessEntities() { return api.getBusinessEntities(); }
        public StorefrontAccessTokenService storefrontAccessTokens() { return api.getStorefrontAccessTokens(); }
        public CartTransformService cartTransforms() { return api.getCartTransforms(); }
        public MobilePlatformAppService mobilePlatformApps() { return api.getMobilePlatformApps(); }
        public ValidationService validations() { return api.getValidations(); }
        public SavedSearchService savedSearches() { return api.getSavedSearches(); }
        public DataPrivacyService dataPrivacy() { return api.getDataPrivacy(); }
        public TagService tags() { return api.getTags(); }
        public OrderEditService orderEdits() { return api.getOrderEdits(); }
        public InvoiceService invoices() { return api.getInvoices(); }

        // Storefront API

        public StorefrontGraphQLClient storefrontGraphql() {
            return api.getStorefrontGraphQLClient();
        }

        public StorefrontCartService storefrontCart() {
            return api.getStorefrontCart();
        }

        public StorefrontCustomerService storefrontCustomer() {
            return api.getStorefrontCustomer();
        }

        public StorefrontProductService storefrontProducts() {
            return api.getStorefrontProducts();
        }

        public StorefrontCollectionService storefrontCollections() {
            return api.getStorefrontCollections();
        }

        public StorefrontShopService storefrontShop() {
            return api.getStorefrontShop();
        }

        public StorefrontSearchService storefrontSearch() {
            return api.getStorefrontSearch();
        }

        public StorefrontArticleService storefrontArticles() {
            return api.getStorefrontArticles();
        }

        public StorefrontMetaobjectService storefrontMetaobjects() {
            return api.getStorefrontMetaobjects();
        }

        public RateLimitService rateLimit() {
            return api.getRateLimit();
        }
        
        public RetryService retry() {
            return api.getRetry();
        }
        
        public MonitoringService monitoring() {
            return api.getMonitoring();
        }
        
        public ShopifyOAuth oauth() {
            return api.getOAuth();
        }
        
        public JwtTokenValidator jwtValidator() {
            return api.getJwtValidator();
        }
        
        public SessionManager sessionManager() {
            return api.getSessionManager();
        }
        
        public WebhookProcessor webhooks() {
            return api.getWebhooks();
        }
        
        public String getShop() {
            return shop;
        }
        
        public String getAccessToken() {
            return accessToken;
        }
    }
}