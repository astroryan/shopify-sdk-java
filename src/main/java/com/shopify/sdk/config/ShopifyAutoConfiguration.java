package com.shopify.sdk.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopify.sdk.ShopifyApi;
import com.shopify.sdk.model.common.ApiVersion;
import com.shopify.sdk.client.HttpClientConfig;
import com.shopify.sdk.client.HttpClientService;
import com.shopify.sdk.client.ShopifyGraphQLClient;
import com.shopify.sdk.client.ShopifyRestClient;
import com.shopify.sdk.client.graphql.GraphQLClient;
import com.shopify.sdk.client.rest.RestClient;
import com.shopify.sdk.client.rest.RestClientImpl;
import com.shopify.sdk.auth.ShopifyOAuth;
import com.shopify.sdk.auth.JwtTokenValidator;
import com.shopify.sdk.session.SessionManager;
import com.shopify.sdk.session.SessionStore;
import com.shopify.sdk.session.InMemorySessionStore;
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
import com.shopify.sdk.ratelimit.RateLimitConfig;
import com.shopify.sdk.ratelimit.RateLimitService;
import com.shopify.sdk.retry.RetryConfig;
import com.shopify.sdk.retry.RetryService;
import com.shopify.sdk.monitoring.MonitoringService;
import com.shopify.sdk.webhook.WebhookProcessor;
import com.shopify.sdk.webhook.WebhookHandler;
import com.shopify.sdk.webhook.DefaultWebhookHandler;
import com.shopify.sdk.webhook.BillingWebhookHandler;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.ConfigurationPropertiesBinding;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;

import java.util.List;

/**
 * Auto-configuration for Shopify SDK.
 *
 * It registers the SDK's beans only when Shopify configuration is present or
 * {@code shopify.enabled=true} (see {@link ShopifyConfiguredCondition}), so an application that
 * uses only the model classes starts without credentials. Once active, the whole configuration is
 * validated and an incomplete one stops the application with a {@code ShopifyConfigException}.
 *
 * It does not enable {@code @Scheduled} processing: the session store cleans up on a scheduler
 * of its own.
 */
@Configuration
@Conditional(ShopifyConfiguredCondition.class)
// After Spring Boot's Jackson auto-configuration, so that the application's ObjectMapper is defined first
@AutoConfigureAfter(name = "org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration")
@EnableConfigurationProperties(ShopifyProperties.class)
public class ShopifyAutoConfiguration {

    /**
     * The mapper the SDK reads and writes Shopify JSON with. It is injected only where
     * {@link ShopifyObjectMapper} asks for it (it is not a default autowire candidate), so the
     * application's own {@code ObjectMapper} is neither used nor replaced. An application
     * replaces it by defining a bean with this name and qualifier.
     */
    @Bean(defaultCandidate = false)
    @ShopifyObjectMapper
    @ConditionalOnMissingBean(name = ShopifyObjectMapper.BEAN_NAME)
    public ObjectMapper shopifyObjectMapper() {
        return new JacksonConfiguration().objectMapper();
    }
    
    /**
     * Lets {@code shopify.api-version} be written as Shopify writes versions ("2026-10").
     * Without it only the constant names of {@link ApiVersion} bind.
     */
    @Bean
    @ConfigurationPropertiesBinding
    public static Converter<String, ApiVersion> shopifyApiVersionConverter() {
        return new ApiVersionConverter();
    }

    static class ApiVersionConverter implements Converter<String, ApiVersion> {
        @Override
        public ApiVersion convert(String source) {
            String value = source.trim();
            for (ApiVersion apiVersion : ApiVersion.values()) {
                if (apiVersion.getVersion().equals(value)) {
                    return apiVersion;
                }
            }
            return ApiVersion.valueOf(value.toUpperCase().replace('-', '_'));
        }
    }

    @Bean
    @ConditionalOnMissingBean
    public ShopifyConfigFactory shopifyConfigFactory() {
        return new ShopifyConfigFactory();
    }
    
    @Bean
    @ConditionalOnMissingBean
    public ShopifyAuthContext shopifyAuthContext(ShopifyProperties properties, ShopifyConfigFactory configFactory) {
        return configFactory.createContext(properties);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public HttpClientConfig httpClientConfig() {
        return new HttpClientConfig();
    }
    
    @Bean
    @ConditionalOnMissingBean
    public HttpClientService httpClientService(HttpClientConfig httpClientConfig) {
        return new HttpClientService(httpClientConfig);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public GraphQLClient graphQLClient(HttpClientConfig httpClientConfig, @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new GraphQLClient(httpClientConfig, objectMapper);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public ShopifyGraphQLClient shopifyGraphQLClient(GraphQLClient graphQLClient, ShopifyAuthContext context) {
        return new ShopifyGraphQLClient(graphQLClient, context);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public RestClient restClient(HttpClientConfig httpClientConfig, @ShopifyObjectMapper ObjectMapper objectMapper, ShopifyAuthContext context) {
        return new RestClientImpl(httpClientConfig, objectMapper, context);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public ShopifyRestClient shopifyRestClient(RestClient restClient, ShopifyAuthContext context) {
        return new ShopifyRestClient(restClient, context);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public ProductService productService(ShopifyGraphQLClient shopifyGraphQLClient, @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new ProductService(shopifyGraphQLClient, objectMapper);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public OrderService orderService(ShopifyGraphQLClient shopifyGraphQLClient, @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new OrderService(shopifyGraphQLClient, objectMapper);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public RestProductService restProductService(ShopifyRestClient shopifyRestClient, @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new RestProductService(shopifyRestClient, objectMapper);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public RestOrderService restOrderService(ShopifyRestClient shopifyRestClient, @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new RestOrderService(shopifyRestClient, objectMapper);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public JwtTokenValidator jwtTokenValidator(ShopifyAuthContext context) {
        return new JwtTokenValidator(context);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public ShopifyOAuth shopifyOAuth(ShopifyAuthContext context, HttpClientService httpClientService, @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new ShopifyOAuth(context, httpClientService, objectMapper);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public SessionStore sessionStore() {
        return new InMemorySessionStore();
    }
    
    @Bean
    @ConditionalOnMissingBean
    public SessionManager sessionManager(SessionStore sessionStore, JwtTokenValidator jwtTokenValidator) {
        return new SessionManager(sessionStore, jwtTokenValidator);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public WebhookProcessor webhookProcessor(ShopifyAuthContext context, 
                                           ShopifyOAuth shopifyOAuth, 
                                           @ShopifyObjectMapper ObjectMapper objectMapper, 
                                           List<WebhookHandler> webhookHandlers) {
        return new WebhookProcessor(context, shopifyOAuth, objectMapper, webhookHandlers);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public BillingService billingService(ShopifyGraphQLClient shopifyGraphQLClient, 
                                       ShopifyRestClient shopifyRestClient, 
                                       @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new BillingService(shopifyGraphQLClient, shopifyRestClient, objectMapper);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public InventoryService inventoryService(ShopifyGraphQLClient shopifyGraphQLClient, 
                                           ShopifyRestClient shopifyRestClient, 
                                           @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new InventoryService(shopifyGraphQLClient, shopifyRestClient, objectMapper);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public FulfillmentService fulfillmentService(ShopifyRestClient shopifyRestClient, 
                                                @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new FulfillmentService(shopifyRestClient, objectMapper);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public MetafieldService metafieldService(ShopifyGraphQLClient shopifyGraphQLClient, 
                                           ShopifyRestClient shopifyRestClient, 
                                           @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new MetafieldService(shopifyGraphQLClient, shopifyRestClient, objectMapper);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public LocationService locationService(ShopifyRestClient shopifyRestClient, 
                                         @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new LocationService(shopifyRestClient, objectMapper);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public DiscountService discountService(ShopifyRestClient shopifyRestClient,
                                         @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new DiscountService(shopifyRestClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public DiscountGraphQLService discountGraphQLService(ShopifyGraphQLClient shopifyGraphQLClient,
                                                        @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new DiscountGraphQLService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public GiftCardService giftCardService(ShopifyRestClient shopifyRestClient, 
                                         @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new GiftCardService(shopifyRestClient, objectMapper);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public DraftOrderService draftOrderService(ShopifyRestClient shopifyRestClient, 
                                              @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new DraftOrderService(shopifyRestClient, objectMapper);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public BulkOperationService bulkOperationService(ShopifyGraphQLClient shopifyGraphQLClient, 
                                                   @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new BulkOperationService(shopifyGraphQLClient, objectMapper);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public WebClient fileUploadWebClient() {
        return WebClient.builder().build();
    }
    
    @Bean
    @ConditionalOnMissingBean
    public FileUploadService fileUploadService(ShopifyGraphQLClient shopifyGraphQLClient, 
                                             @ShopifyObjectMapper ObjectMapper objectMapper,
                                             WebClient fileUploadWebClient) {
        return new FileUploadService(shopifyGraphQLClient, objectMapper, fileUploadWebClient);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public AppProxyService appProxyService(ShopifyAuthContext context) {
        return new AppProxyService(context);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public ScriptTagService scriptTagService(ShopifyRestClient shopifyRestClient,
                                           @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new ScriptTagService(shopifyRestClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public CustomerService customerService(ShopifyGraphQLClient shopifyGraphQLClient,
                                          @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new CustomerService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public PageService pageService(ShopifyGraphQLClient shopifyGraphQLClient,
                                  @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new PageService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public BlogService blogService(ShopifyGraphQLClient shopifyGraphQLClient,
                                  @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new BlogService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public ThemeService themeService(ShopifyGraphQLClient shopifyGraphQLClient,
                                    @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new ThemeService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public NavigationService navigationService(ShopifyGraphQLClient shopifyGraphQLClient,
                                              @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new NavigationService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public ShippingService shippingService(ShopifyGraphQLClient shopifyGraphQLClient,
                                          @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new ShippingService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public CompanyService companyService(ShopifyGraphQLClient shopifyGraphQLClient,
                                        @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new CompanyService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public MarketService marketService(ShopifyGraphQLClient shopifyGraphQLClient,
                                      @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new MarketService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public ShopService shopService(ShopifyGraphQLClient shopifyGraphQLClient,
                                  @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new ShopService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public AppService appService(ShopifyGraphQLClient shopifyGraphQLClient,
                                @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new AppService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public WebhookSubscriptionService webhookSubscriptionService(ShopifyGraphQLClient shopifyGraphQLClient,
                                                                @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new WebhookSubscriptionService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public PaymentService paymentService(ShopifyGraphQLClient shopifyGraphQLClient,
                                        @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new PaymentService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public CollectionService collectionService(ShopifyGraphQLClient shopifyGraphQLClient,
                                              @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new CollectionService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public RefundService refundService(ShopifyGraphQLClient shopifyGraphQLClient,
                                      @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new RefundService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public ReturnService returnService(ShopifyGraphQLClient shopifyGraphQLClient,
                                      @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new ReturnService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public TransactionService transactionService(ShopifyGraphQLClient shopifyGraphQLClient,
                                                @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new TransactionService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public SubscriptionService subscriptionService(ShopifyGraphQLClient shopifyGraphQLClient,
                                                  @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new SubscriptionService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public PublicationService publicationService(ShopifyGraphQLClient shopifyGraphQLClient,
                                                @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new PublicationService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public TranslationService translationService(ShopifyGraphQLClient shopifyGraphQLClient,
                                                @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new TranslationService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public PriceListService priceListService(ShopifyGraphQLClient shopifyGraphQLClient,
                                            @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new PriceListService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public AnalyticsService analyticsService(ShopifyGraphQLClient shopifyGraphQLClient,
                                            @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new AnalyticsService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public MarketingService marketingService(ShopifyGraphQLClient shopifyGraphQLClient,
                                            @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new MarketingService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public CheckoutBrandingService checkoutBrandingService(ShopifyGraphQLClient shopifyGraphQLClient,
                                                           @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new CheckoutBrandingService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public MetaobjectService metaobjectService(ShopifyGraphQLClient shopifyGraphQLClient, @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new MetaobjectService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public AbandonedCheckoutService abandonedCheckoutService(ShopifyGraphQLClient shopifyGraphQLClient, @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new AbandonedCheckoutService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public FulfillmentGraphQLService fulfillmentGraphQLService(ShopifyGraphQLClient shopifyGraphQLClient, @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new FulfillmentGraphQLService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public LocationGraphQLService locationGraphQLService(ShopifyGraphQLClient shopifyGraphQLClient, @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new LocationGraphQLService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public GiftCardGraphQLService giftCardGraphQLService(ShopifyGraphQLClient shopifyGraphQLClient, @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new GiftCardGraphQLService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public StoreCreditService storeCreditService(ShopifyGraphQLClient shopifyGraphQLClient, @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new StoreCreditService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public CatalogService catalogService(ShopifyGraphQLClient shopifyGraphQLClient, @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new CatalogService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public StaffMemberService staffMemberService(ShopifyGraphQLClient shopifyGraphQLClient, @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new StaffMemberService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public TaxonomyService taxonomyService(ShopifyGraphQLClient shopifyGraphQLClient, @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new TaxonomyService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public DeliveryPromiseService deliveryPromiseService(ShopifyGraphQLClient shopifyGraphQLClient, @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new DeliveryPromiseService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public BusinessEntityService businessEntityService(ShopifyGraphQLClient shopifyGraphQLClient, @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new BusinessEntityService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public StorefrontAccessTokenService storefrontAccessTokenService(ShopifyGraphQLClient shopifyGraphQLClient, @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new StorefrontAccessTokenService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public CartTransformService cartTransformService(ShopifyGraphQLClient shopifyGraphQLClient, @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new CartTransformService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public MobilePlatformAppService mobilePlatformAppService(ShopifyGraphQLClient shopifyGraphQLClient, @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new MobilePlatformAppService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public ValidationService validationService(ShopifyGraphQLClient shopifyGraphQLClient, @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new ValidationService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public SavedSearchService savedSearchService(ShopifyGraphQLClient shopifyGraphQLClient, @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new SavedSearchService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public DataPrivacyService dataPrivacyService(ShopifyGraphQLClient shopifyGraphQLClient) {
        return new DataPrivacyService(shopifyGraphQLClient);
    }

    @Bean
    @ConditionalOnMissingBean
    public TagService tagService(ShopifyGraphQLClient shopifyGraphQLClient) {
        return new TagService(shopifyGraphQLClient);
    }

    @Bean
    @ConditionalOnMissingBean
    public OrderEditService orderEditService(ShopifyGraphQLClient shopifyGraphQLClient, @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new OrderEditService(shopifyGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public InvoiceService invoiceService(ShopifyGraphQLClient shopifyGraphQLClient) {
        return new InvoiceService(shopifyGraphQLClient);
    }

    // Storefront API Services

    @Bean
    @ConditionalOnMissingBean
    public StorefrontGraphQLClient storefrontGraphQLClient(GraphQLClient graphQLClient, ShopifyAuthContext context) {
        return new StorefrontGraphQLClient(graphQLClient, context);
    }

    @Bean
    @ConditionalOnMissingBean
    public StorefrontCartService storefrontCartService(StorefrontGraphQLClient storefrontGraphQLClient,
                                                      @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new StorefrontCartService(storefrontGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public StorefrontCustomerService storefrontCustomerService(StorefrontGraphQLClient storefrontGraphQLClient,
                                                               @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new StorefrontCustomerService(storefrontGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public StorefrontProductService storefrontProductService(StorefrontGraphQLClient storefrontGraphQLClient,
                                                            @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new StorefrontProductService(storefrontGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public StorefrontCollectionService storefrontCollectionService(StorefrontGraphQLClient storefrontGraphQLClient,
                                                                  @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new StorefrontCollectionService(storefrontGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public StorefrontShopService storefrontShopService(StorefrontGraphQLClient storefrontGraphQLClient,
                                                      @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new StorefrontShopService(storefrontGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public StorefrontSearchService storefrontSearchService(StorefrontGraphQLClient storefrontGraphQLClient,
                                                          @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new StorefrontSearchService(storefrontGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public StorefrontArticleService storefrontArticleService(StorefrontGraphQLClient storefrontGraphQLClient,
                                                            @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new StorefrontArticleService(storefrontGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public StorefrontMetaobjectService storefrontMetaobjectService(StorefrontGraphQLClient storefrontGraphQLClient,
                                                                   @ShopifyObjectMapper ObjectMapper objectMapper) {
        return new StorefrontMetaobjectService(storefrontGraphQLClient, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public RateLimitConfig rateLimitConfig() {
        return RateLimitConfig.builder().build();
    }
    
    @Bean
    @ConditionalOnMissingBean
    public RateLimitService rateLimitService(RateLimitConfig rateLimitConfig) {
        return new RateLimitService(rateLimitConfig);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public RetryConfig retryConfig() {
        return RetryConfig.builder().build();
    }
    
    @Bean
    @ConditionalOnMissingBean
    public RetryService retryService(RetryConfig retryConfig) {
        return new RetryService(retryConfig);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public MonitoringService monitoringService() {
        return new MonitoringService();
    }
    
    @Bean
    @ConditionalOnMissingBean
    public BillingWebhookHandler billingWebhookHandler(BillingService billingService) {
        return new BillingWebhookHandler(billingService);
    }
    
    @Bean
    @ConditionalOnMissingBean
    public DefaultWebhookHandler defaultWebhookHandler() {
        return new DefaultWebhookHandler();
    }
    
    @Bean
    @ConditionalOnMissingBean
    public ShopifyApi shopifyApi(ShopifyAuthContext context,
                                 ShopifyGraphQLClient graphQLClient,
                                 ShopifyRestClient restClient,
                                 ProductService productService,
                                 OrderService orderService,
                                 RestProductService restProductService,
                                 RestOrderService restOrderService,
                                 BillingService billingService,
                                 InventoryService inventoryService,
                                 FulfillmentService fulfillmentService,
                                 MetafieldService metafieldService,
                                 LocationService locationService,
                                 DiscountService discountService,
                                 DiscountGraphQLService discountGraphQLService,
                                 GiftCardService giftCardService,
                                 DraftOrderService draftOrderService,
                                 BulkOperationService bulkOperationService,
                                 FileUploadService fileUploadService,
                                 AppProxyService appProxyService,
                                 ScriptTagService scriptTagService,
                                 CustomerService customerService,
                                 PageService pageService,
                                 BlogService blogService,
                                 ThemeService themeService,
                                 NavigationService navigationService,
                                 ShippingService shippingService,
                                 CompanyService companyService,
                                 MarketService marketService,
                                 ShopService shopService,
                                 AppService appService,
                                 WebhookSubscriptionService webhookSubscriptionService,
                                 PaymentService paymentService,
                                 CollectionService collectionService,
                                 RefundService refundService,
                                 ReturnService returnService,
                                 TransactionService transactionService,
                                 SubscriptionService subscriptionService,
                                 PublicationService publicationService,
                                 TranslationService translationService,
                                 PriceListService priceListService,
                                 AnalyticsService analyticsService,
                                 MarketingService marketingService,
                                 CheckoutBrandingService checkoutBrandingService,
                                 MetaobjectService metaobjectService,
                                 AbandonedCheckoutService abandonedCheckoutService,
                                 FulfillmentGraphQLService fulfillmentGraphQLService,
                                 LocationGraphQLService locationGraphQLService,
                                 GiftCardGraphQLService giftCardGraphQLService,
                                 StoreCreditService storeCreditService,
                                 CatalogService catalogService,
                                 StaffMemberService staffMemberService,
                                 TaxonomyService taxonomyService,
                                 DeliveryPromiseService deliveryPromiseService,
                                 BusinessEntityService businessEntityService,
                                 StorefrontAccessTokenService storefrontAccessTokenService,
                                 CartTransformService cartTransformService,
                                 MobilePlatformAppService mobilePlatformAppService,
                                 ValidationService validationService,
                                 SavedSearchService savedSearchService,
                                 DataPrivacyService dataPrivacyService,
                                 TagService tagService,
                                 OrderEditService orderEditService,
                                 InvoiceService invoiceService,
                                 StorefrontGraphQLClient storefrontGraphQLClient,
                                 StorefrontCartService storefrontCartService,
                                 StorefrontCustomerService storefrontCustomerService,
                                 StorefrontProductService storefrontProductService,
                                 StorefrontCollectionService storefrontCollectionService,
                                 StorefrontShopService storefrontShopService,
                                 StorefrontSearchService storefrontSearchService,
                                 StorefrontArticleService storefrontArticleService,
                                 StorefrontMetaobjectService storefrontMetaobjectService,
                                 RateLimitService rateLimitService,
                                 RetryService retryService,
                                 MonitoringService monitoringService,
                                 ShopifyOAuth shopifyOAuth,
                                 JwtTokenValidator jwtTokenValidator,
                                 SessionManager sessionManager,
                                 WebhookProcessor webhookProcessor) {
        return new ShopifyApi(context, graphQLClient, restClient, productService, orderService,
                             restProductService, restOrderService, billingService, inventoryService,
                             fulfillmentService, metafieldService, locationService, discountService,
                             discountGraphQLService, giftCardService, draftOrderService, bulkOperationService, fileUploadService,
                             appProxyService, scriptTagService, customerService, pageService,
                             blogService, themeService, navigationService, shippingService,
                             companyService, marketService, shopService, appService,
                             webhookSubscriptionService, paymentService, collectionService, refundService,
                             returnService, transactionService, subscriptionService, publicationService,
                             translationService, priceListService, analyticsService, marketingService,
                             checkoutBrandingService,
                             metaobjectService, abandonedCheckoutService, fulfillmentGraphQLService,
                             locationGraphQLService, giftCardGraphQLService, storeCreditService,
                             catalogService, staffMemberService, taxonomyService,
                             deliveryPromiseService, businessEntityService, storefrontAccessTokenService,
                             cartTransformService, mobilePlatformAppService, validationService,
                             savedSearchService, dataPrivacyService, tagService,
                             orderEditService, invoiceService,
                             storefrontGraphQLClient, storefrontCartService,
                             storefrontCustomerService, storefrontProductService, storefrontCollectionService,
                             storefrontShopService, storefrontSearchService, storefrontArticleService,
                             storefrontMetaobjectService, rateLimitService, retryService,
                             monitoringService, shopifyOAuth, jwtTokenValidator, sessionManager,
                             webhookProcessor);
    }
}