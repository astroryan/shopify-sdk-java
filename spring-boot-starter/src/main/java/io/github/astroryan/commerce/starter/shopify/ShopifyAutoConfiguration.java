package io.github.astroryan.commerce.starter.shopify;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.ShopifyApi;
import io.github.astroryan.commerce.shopify.config.JacksonConfiguration;
import io.github.astroryan.commerce.shopify.config.ShopifyAuthContext;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.model.common.ApiVersion;
import io.github.astroryan.commerce.shopify.client.HttpClientConfig;
import io.github.astroryan.commerce.shopify.client.HttpClientService;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.ShopifyRestClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLClient;
import io.github.astroryan.commerce.shopify.client.rest.RestClient;
import io.github.astroryan.commerce.shopify.client.rest.RestClientImpl;
import io.github.astroryan.commerce.shopify.auth.ShopifyOAuth;
import io.github.astroryan.commerce.shopify.auth.JwtTokenValidator;
import io.github.astroryan.commerce.shopify.session.SessionManager;
import io.github.astroryan.commerce.shopify.session.SessionStore;
import io.github.astroryan.commerce.shopify.session.InMemorySessionStore;
import io.github.astroryan.commerce.shopify.service.order.OrderService;
import io.github.astroryan.commerce.shopify.service.product.ProductService;
import io.github.astroryan.commerce.shopify.service.rest.RestOrderService;
import io.github.astroryan.commerce.shopify.service.rest.RestProductService;
import io.github.astroryan.commerce.shopify.service.billing.BillingService;
import io.github.astroryan.commerce.shopify.service.inventory.InventoryService;
import io.github.astroryan.commerce.shopify.service.fulfillment.FulfillmentService;
import io.github.astroryan.commerce.shopify.service.metafield.MetafieldService;
import io.github.astroryan.commerce.shopify.service.location.LocationService;
import io.github.astroryan.commerce.shopify.service.discount.DiscountService;
import io.github.astroryan.commerce.shopify.service.discount.DiscountGraphQLService;
import io.github.astroryan.commerce.shopify.service.giftcard.GiftCardService;
import io.github.astroryan.commerce.shopify.service.draftorder.DraftOrderService;
import io.github.astroryan.commerce.shopify.service.bulk.BulkOperationService;
import io.github.astroryan.commerce.shopify.service.file.FileUploadService;
import io.github.astroryan.commerce.shopify.service.proxy.AppProxyService;
import io.github.astroryan.commerce.shopify.service.scripttag.ScriptTagService;
import io.github.astroryan.commerce.shopify.service.customer.CustomerService;
import io.github.astroryan.commerce.shopify.service.onlinestore.PageService;
import io.github.astroryan.commerce.shopify.service.onlinestore.BlogService;
import io.github.astroryan.commerce.shopify.service.onlinestore.ThemeService;
import io.github.astroryan.commerce.shopify.service.onlinestore.NavigationService;
import io.github.astroryan.commerce.shopify.service.shipping.ShippingService;
import io.github.astroryan.commerce.shopify.service.b2b.CompanyService;
import io.github.astroryan.commerce.shopify.service.market.MarketService;
import io.github.astroryan.commerce.shopify.service.shop.ShopService;
import io.github.astroryan.commerce.shopify.service.app.AppService;
import io.github.astroryan.commerce.shopify.service.webhook.WebhookSubscriptionService;
import io.github.astroryan.commerce.shopify.service.payment.PaymentService;
import io.github.astroryan.commerce.shopify.service.collection.CollectionService;
import io.github.astroryan.commerce.shopify.service.refund.RefundService;
import io.github.astroryan.commerce.shopify.service.returns.ReturnService;
import io.github.astroryan.commerce.shopify.service.transaction.TransactionService;
import io.github.astroryan.commerce.shopify.service.subscription.SubscriptionService;
import io.github.astroryan.commerce.shopify.service.publication.PublicationService;
import io.github.astroryan.commerce.shopify.service.translation.TranslationService;
import io.github.astroryan.commerce.shopify.service.pricelist.PriceListService;
import io.github.astroryan.commerce.shopify.service.analytics.AnalyticsService;
import io.github.astroryan.commerce.shopify.service.marketing.MarketingService;
import io.github.astroryan.commerce.shopify.service.checkout.CheckoutBrandingService;
import io.github.astroryan.commerce.shopify.service.metaobject.MetaobjectService;
import io.github.astroryan.commerce.shopify.service.abandonedcheckout.AbandonedCheckoutService;
import io.github.astroryan.commerce.shopify.service.fulfillment.FulfillmentGraphQLService;
import io.github.astroryan.commerce.shopify.service.location.LocationGraphQLService;
import io.github.astroryan.commerce.shopify.service.giftcard.GiftCardGraphQLService;
import io.github.astroryan.commerce.shopify.service.storecredit.StoreCreditService;
import io.github.astroryan.commerce.shopify.service.catalog.CatalogService;
import io.github.astroryan.commerce.shopify.service.staff.StaffMemberService;
import io.github.astroryan.commerce.shopify.service.taxonomy.TaxonomyService;
import io.github.astroryan.commerce.shopify.service.deliverypromise.DeliveryPromiseService;
import io.github.astroryan.commerce.shopify.service.businessentity.BusinessEntityService;
import io.github.astroryan.commerce.shopify.service.storefrontaccesstoken.StorefrontAccessTokenService;
import io.github.astroryan.commerce.shopify.service.carttransform.CartTransformService;
import io.github.astroryan.commerce.shopify.service.mobileplatform.MobilePlatformAppService;
import io.github.astroryan.commerce.shopify.service.validation.ValidationService;
import io.github.astroryan.commerce.shopify.service.savedsearch.SavedSearchService;
import io.github.astroryan.commerce.shopify.service.dataprivacy.DataPrivacyService;
import io.github.astroryan.commerce.shopify.service.tag.TagService;
import io.github.astroryan.commerce.shopify.service.orderedit.OrderEditService;
import io.github.astroryan.commerce.shopify.service.invoice.InvoiceService;
import io.github.astroryan.commerce.shopify.client.StorefrontGraphQLClient;
import io.github.astroryan.commerce.shopify.service.storefront.StorefrontCartService;
import io.github.astroryan.commerce.shopify.service.storefront.StorefrontCustomerService;
import io.github.astroryan.commerce.shopify.service.storefront.StorefrontProductService;
import io.github.astroryan.commerce.shopify.service.storefront.StorefrontCollectionService;
import io.github.astroryan.commerce.shopify.service.storefront.StorefrontShopService;
import io.github.astroryan.commerce.shopify.service.storefront.StorefrontSearchService;
import io.github.astroryan.commerce.shopify.service.storefront.StorefrontArticleService;
import io.github.astroryan.commerce.shopify.service.storefront.StorefrontMetaobjectService;
import io.github.astroryan.commerce.shopify.ratelimit.RateLimitConfig;
import io.github.astroryan.commerce.shopify.ratelimit.RateLimitService;
import io.github.astroryan.commerce.shopify.retry.RetryConfig;
import io.github.astroryan.commerce.shopify.retry.RetryService;
import io.github.astroryan.commerce.shopify.monitoring.MonitoringService;
import io.github.astroryan.commerce.shopify.webhook.WebhookProcessor;
import io.github.astroryan.commerce.shopify.webhook.WebhookHandler;
import io.github.astroryan.commerce.shopify.webhook.DefaultWebhookHandler;
import io.github.astroryan.commerce.shopify.webhook.BillingWebhookHandler;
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