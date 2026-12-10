# Appendix A to 01-spec-dto-audit: DTO audit by package

Generated from the Java sources under `src/main/java/com/shopify/sdk/model` and the introspected
Admin and Storefront schemas for 2026-01, 2026-04, 2026-07, 2026-10 and 2027-01 (release candidate).
A Java type is paired with the schema type of the same name (nested classes also as Outer+Inner,
storefront classes also without the `Storefront` prefix). Pairing by name can be wrong; the main
report lists the pairings that were corrected by hand.

Legend: *deprecated* = Shopify marks the member deprecated in 2026-10; *not in schema* = the member is in
none of 2026-01 to 2026-10; *REST-shaped* = the file uses snake_case JSON names and was compared by hand only.

## abandonedcheckout

4 Java types: 4 paired with a schema type, 0 without a schema type of that name.

Changed by the mechanical pass:
- `AbandonedCheckout` (`abandonedcheckout/AbandonedCheckout.java`): `@Deprecated` (not in schema): `totalPrice`, `currencyCode`.

Not changed (open differences after the pass):
- `AbandonedCheckout` vs admin `AbandonedCheckout`: type differs: totalPriceSet (name differs: schema MoneyBag, Java JsonNode); customer (name differs: schema Customer, Java JsonNode); lineItems (name differs: schema AbandonedCheckoutLineItemConnection, Java JsonNode).
- `Abandonment` vs admin `Abandonment`: type differs: abandonedCheckoutPayload (name differs: schema AbandonedCheckout, Java JsonNode).

## analytics

6 Java types: 0 paired with a schema type, 6 without a schema type of that name.

No schema type of the same name: `ShopifyqlResponse`, `ShopifyqlResponse.TableData`, `ShopifyqlResponse.TableColumn`, `ShopifyqlResponse.ParseError`, `ShopifyqlResponse.ErrorRange`, `ShopifyqlResponse.ErrorPosition`.

## app

4 Java types: 3 paired with a schema type, 1 without a schema type of that name.

No schema type of the same name: `AppImage`.

## b2b

15 Java types: 15 paired with a schema type, 0 without a schema type of that name.

Changed by the mechanical pass:
- `CompanyContact` (`b2b/CompanyContact.java`): `@Deprecated` (not in schema): `roles`.
- `CompanyLocation` (`b2b/CompanyLocation.java`): `@Deprecated` (deprecated by Shopify): `taxExemptions`.

## billing

18 Java types: 5 paired with a schema type, 13 without a schema type of that name.

REST-shaped files: `billing/AppSubscription.java`, `billing/AppSubscriptionLineItem.java`, `billing/ApplicationCharge.java`, `billing/ApplicationCredit.java`, `billing/RecurringApplicationCharge.java`, `billing/UsageRecord.java`, `billing/input/AppSubscriptionInput.java`, `billing/input/ApplicationChargeInput.java`, `billing/input/ApplicationCreditInput.java`, `billing/input/RecurringApplicationChargeInput.java`, `billing/input/UsageRecordInput.java`.

Not changed (open differences after the pass):
- `AppSubscription` vs admin `AppSubscription` (REST-shaped): not in schema, left unmarked: `price`, `currencyCode`, `created_at`, `updated_at`, `activated_on`, `cancelled_on`, `expires_on`, `trial_ends_on`, `trial_days`, `capped_amount`, `terms`, `return_url`, `confirmation_url`, `line_items`.
- `AppSubscriptionConnection` vs admin `AppSubscriptionConnection`: not in schema, left unmarked: `appSubscriptionEdges`.
- `AppSubscriptionLineItem` vs admin `AppSubscriptionLineItem` (REST-shaped): not in schema, left unmarked: `usage_records`; type differs: plan (kind mismatch: schema object AppPlanV2, Java String).
- `AppSubscriptionInput.AppSubscriptionLineItemInput` vs admin `AppSubscriptionLineItemInput` (REST-shaped): not in schema, left unmarked: `pricing_details`; type differs: plan (kind mismatch: schema input_object AppPlanInput, Java String).

No schema type of the same name: `AppSubscriptionLineItem.UsageRecordConnection`, `ApplicationCharge`, `ApplicationCredit`, `BillingInterval`, `BillingReplacementBehavior`, `RecurringApplicationCharge`, `UsageRecord`, `AppSubscriptionInput`, `AppSubscriptionInput.PricingDetailsInput`, `ApplicationChargeInput`, `ApplicationCreditInput`, `RecurringApplicationChargeInput`, `UsageRecordInput`.

## bulk

1 Java types: 1 paired with a schema type, 0 without a schema type of that name.

Not changed (open differences after the pass):
- `BulkOperation` vs admin `BulkOperation`: type differs: objectCount (scalar mismatch: schema UnsignedInt64, Java Integer).

## businessentity

3 Java types: 1 paired with a schema type, 2 without a schema type of that name.

Changed by the mechanical pass:
- `BusinessEntity` (`businessentity/BusinessEntity.java`): `@Deprecated` (not in schema): `primaryContactEmail`.

Not changed (open differences after the pass):
- `BusinessEntity` vs admin `BusinessEntity`: type differs: address (name differs: schema BusinessEntityAddress, Java JsonNode).

No schema type of the same name: `BusinessEntityConnection`, `BusinessEntityEdge`.

## carttransform

3 Java types: 3 paired with a schema type, 0 without a schema type of that name.

## catalog

3 Java types: 3 paired with a schema type, 0 without a schema type of that name.

Not changed (open differences after the pass):
- `Catalog` vs admin `Catalog`: not in schema, left unmarked: `updatedAt`; type differs: priceList (name differs: schema PriceList, Java JsonNode); publication (name differs: schema Publication, Java JsonNode).

## checkout

52 Java types: 44 paired with a schema type, 8 without a schema type of that name.

Changed by the mechanical pass:
- `CheckoutBrandingColorScheme` (`checkout/CheckoutBrandingColorScheme.java`): `@Deprecated` (not in schema): `background`, `foreground`, `accent`.
- `CheckoutBrandingDesignSystem` (`checkout/CheckoutBrandingDesignSystem.java`): `@Deprecated` (not in schema): `colorPalette`.
- `CheckoutBrandingDesignSystemInput` (`checkout/CheckoutBrandingDesignSystemInput.java`): `@Deprecated` (not in schema): `colorPalette` (also `@JsonInclude(NON_NULL)`).
- `CheckoutBrandingFontGroupInput` (`checkout/CheckoutBrandingFontGroupInput.java`): `@Deprecated` (not in schema): `base` (also `@JsonInclude(NON_NULL)`), `bold` (also `@JsonInclude(NON_NULL)`), `loadingStrategy` (also `@JsonInclude(NON_NULL)`), `name` (also `@JsonInclude(NON_NULL)`).

Not changed (open differences after the pass):
- `CheckoutBrandingDesignSystem` vs admin `CheckoutBrandingDesignSystem`: type differs: cornerRadius (name differs: schema CheckoutBrandingCornerRadiusVariables, Java CheckoutBrandingCornerRadius).
- `CheckoutBrandingDesignSystemInput` vs admin `CheckoutBrandingDesignSystemInput`: type differs: cornerRadius (name differs: schema CheckoutBrandingCornerRadiusVariablesInput, Java CheckoutBrandingCornerRadiusInput).
- `CheckoutBrandingImage` vs admin `CheckoutBrandingImage`: type differs: image (name differs: schema Image, Java CheckoutBrandingImageDetails).
- `CheckoutBrandingLogo` vs admin `CheckoutBrandingLogo`: type differs: image (name differs: schema Image, Java CheckoutBrandingImageDetails).

No schema type of the same name: `CheckoutBrandingColorGroup`, `CheckoutBrandingColorGroupInput`, `CheckoutBrandingColorPalette`, `CheckoutBrandingColorPaletteInput`, `CheckoutBrandingCornerRadius`, `CheckoutBrandingCornerRadiusInput`, `CheckoutBrandingFontInput`, `CheckoutBrandingImageDetails`.

## collection

15 Java types: 11 paired with a schema type, 4 without a schema type of that name.

Changed by the mechanical pass:
- `Collection` (`collection/Collection.java`): `@Deprecated` (deprecated by Shopify): `ruleSet`; `@Deprecated` (not in schema): `publishedAt`.
- `CollectionRuleColumn` (`collection/CollectionRuleColumn.java`): values added: `PRODUCT_TAXONOMY_NODE_ID`, `PRODUCT_CATEGORY_ID`, `PRODUCT_CATEGORY_ID_WITH_DESCENDANTS`, `PRODUCT_METAFIELD_DEFINITION`, `VARIANT_METAFIELD_DEFINITION`.
- `CollectionSortOrder` (`collection/CollectionSortOrder.java`): values added: `MOST_RELEVANT`.

Not changed (open differences after the pass):
- `Collection` vs admin `Collection`: type differs: seo (name differs: schema SEO, Java CollectionSeo).
- `CollectionInput` vs admin `CollectionInput`: type differs: seo (name differs: schema SEOInput, Java CollectionSeoInput).

No schema type of the same name: `CollectionImage`, `CollectionImageInput`, `CollectionSeo`, `CollectionSeoInput`.

## common

23 Java types: 15 paired with a schema type, 8 without a schema type of that name.

No schema type of the same name: `ApiVersion`, `ClientType`, `Connection`, `Edge`, `LogFunction`, `LogSeverity`, `ShopifyConstants`, `ShopifyHeader`.

## customer

34 Java types: 22 paired with a schema type, 12 without a schema type of that name.

Changed by the mechanical pass:
- `Customer` (`customer/Customer.java`): `@Deprecated` (deprecated by Shopify): `email`, `phone`, `emailMarketingConsent`, `smsMarketingConsent`, `addresses`; `@Deprecated` (not in schema): `ordersCount`.
- `CustomerInput` (`customer/CustomerInput.java`): `@Deprecated` (not in schema): `addresses` (also `@JsonInclude(NON_NULL)`).
- `CustomerPaymentMethod` (`customer/CustomerPaymentMethod.java`): `@Deprecated` (not in schema): `revokeUrl`, `isDefault`.
- `CustomerSmsMarketingConsentInput` (`customer/CustomerSmsMarketingConsentInput.java`): `@Deprecated` (not in schema): `consentCollectedFrom` (also `@JsonInclude(NON_NULL)`).

Not changed (open differences after the pass):
- `Customer` vs admin `Customer`: type differs: defaultAddress (name differs: schema MailingAddress, Java CustomerAddress); addresses (name differs: schema MailingAddress, Java List<CustomerAddress>).
- `CustomerEmailAddress` vs admin `CustomerEmailAddress`: type differs: marketingState (enum mismatch: schema enum CustomerEmailAddressMarketingState, Java CustomerMarketingState).
- `CustomerEmailMarketingConsentInput` vs admin `CustomerEmailMarketingConsentInput`: type differs: marketingState (enum mismatch: schema enum CustomerEmailMarketingState, Java CustomerMarketingState).
- `CustomerEmailMarketingConsentState` vs admin `CustomerEmailMarketingConsentState`: type differs: marketingState (enum mismatch: schema enum CustomerEmailMarketingState, Java CustomerMarketingState).

No schema type of the same name: `CustomerAddress`, `CustomerImage`, `CustomerLastOrder`, `CustomerMarketingState`, `CustomerMergeJob`, `CustomerMergeResult`, `CustomerMetafieldConnection`, `CustomerMetafieldEdge`, `CustomerMetafieldInput`, `CustomerSegment`, `CustomerSegmentConnection`, `CustomerSegmentEdge`.

## deliverypromise

1 Java types: 1 paired with a schema type, 0 without a schema type of that name.

Changed by the mechanical pass:
- `DeliveryPromiseProvider` (`deliverypromise/DeliveryPromiseProvider.java`): `@Deprecated` (not in schema): `title`.

## discount

31 Java types: 20 paired with a schema type, 7 without a schema type of that name, 4 whose schema type is gone in 2026-10.

REST-shaped files: `discount/DiscountCode.java`, `discount/PriceRule.java`.

- `PriceRule`: schema type `PriceRule` exists only in 2026-01, 2026-04, 2026-07.
- `PriceRule.AllocationMethod`: schema type `PriceRuleAllocationMethod` exists only in 2026-01, 2026-04, 2026-07.
- `PriceRule.MoneyRange`: schema type `PriceRuleMoneyRange` exists only in 2026-01, 2026-04, 2026-07.
- `PriceRule.QuantityRange`: schema type `PriceRuleQuantityRange` exists only in 2026-01, 2026-04, 2026-07.

Changed by the mechanical pass:
- `DiscountCodeBasicInput` (`discount/DiscountCodeBasicInput.java`): `@Deprecated` (not in schema): `customerSelection` (also `@JsonInclude(NON_NULL)`).
- `DiscountCodeNode` (`discount/DiscountCodeNode.java`): `@Deprecated` (not in schema): `code`, `usageLimit`, `asyncUsageCount`, `updatedAt`.

Not changed (open differences after the pass):
- `DiscountAutomaticBasic` vs admin `DiscountAutomaticBasic`: not in schema, left unmarked: `id`.
- `DiscountCodeBasic` vs admin `DiscountCodeBasic`: not in schema, left unmarked: `id`.
- `DiscountCustomerGetsInput` vs admin `DiscountCustomerGetsInput`: type differs: value (name differs: schema DiscountCustomerGetsValueInput, Java DiscountValueInput).
- `DiscountMinimumQuantityInput` vs admin `DiscountMinimumQuantityInput`: type differs: greaterThanOrEqualToQuantity (scalar mismatch: schema UnsignedInt64, Java Integer).

No schema type of the same name: `DiscountValueInput`, `PriceRule.TargetType`, `PriceRule.TargetSelection`, `PriceRule.ValueType`, `PriceRule.CustomerSelection`, `PriceRule.PrerequisiteToEntitlementPurchase`, `PriceRule.QuantityRatio`.

## draftorder

11 Java types: 8 paired with a schema type, 3 without a schema type of that name.

REST-shaped files: `draftorder/DraftOrder.java`.

Not changed (open differences after the pass):
- `DraftOrder` vs admin `DraftOrder` (REST-shaped): not in schema, left unmarked: `note`, `taxes_included`, `currency`, `invoice_sent_at`, `created_at`, `updated_at`, `tax_exempt`, `completed_at`, `line_items`, `shipping_address`, `billing_address`, `invoice_url`, `applied_discount`, `order_id`, `shipping_line`, `tax_lines`, `note_attributes`, `total_price`, `subtotal_price`, `total_tax`, `payment_terms`, `admin_graphql_api_id`, `use_customer_default_address`; type differs: tags (list mismatch: schema [String], Java String).
- `DraftOrder.DraftOrderLineItem` vs admin `DraftOrderLineItem` (REST-shaped): not in schema, left unmarked: `variant_id`, `product_id`, `variant_title`, `requires_shipping`, `gift_card`, `fulfillment_service`, `tax_lines`, `applied_discount`, `price`, `admin_graphql_api_id`, `properties`; deprecated by Shopify, not annotated: `grams`.
- `DraftOrder.AppliedDiscount` vs admin `DraftOrderAppliedDiscount` (REST-shaped): not in schema, left unmarked: `value_type`; deprecated by Shopify, not annotated: `amount`.
- `DraftOrder.ShippingLine` vs admin `ShippingLine` (REST-shaped): not in schema, left unmarked: `delivery_category`, `carrier_identifier`, `requested_fulfillment_service_id`, `tax_lines`; deprecated by Shopify, not annotated: `price`.
- `DraftOrder.TaxLine` vs admin `TaxLine` (REST-shaped): not in schema, left unmarked: `channel_liable`; deprecated by Shopify, not annotated: `price`.
- `DraftOrder.PaymentTerms` vs admin `PaymentTerms` (REST-shaped): not in schema, left unmarked: `amount`, `currency`, `payment_terms_name`, `payment_terms_type`, `due_in_days`, `payment_schedules`.
- `DraftOrder.PaymentSchedule` vs admin `PaymentSchedule` (REST-shaped): not in schema, left unmarked: `currency`, `issued_at`, `due_at`, `completed_at`, `expected_payment_method`; deprecated by Shopify, not annotated: `amount`; type differs: amount (kind mismatch: schema object MoneyV2, Java Integer).
- `DraftOrder.Customer` vs admin `Customer` (REST-shaped): not in schema, left unmarked: `accepts_marketing`, `created_at`, `updated_at`, `first_name`, `last_name`, `verified_email`, `multipass_identifier`, `tax_exempt`, `currency`, `tax_exemptions`, `admin_graphql_api_id`, `default_address`; deprecated by Shopify, not annotated: `email`, `phone`; type differs: tags (list mismatch: schema [String], Java String).

No schema type of the same name: `DraftOrder.Address`, `DraftOrder.NoteAttribute`, `DraftOrder.LineItemProperty`.

## file

2 Java types: 1 paired with a schema type, 1 without a schema type of that name.

No schema type of the same name: `StagedUpload`.

## fulfillment

14 Java types: 10 paired with a schema type, 4 without a schema type of that name.

REST-shaped files: `fulfillment/Fulfillment.java`.

Changed by the mechanical pass:
- `FulfillmentStatus` (`fulfillment/FulfillmentStatus.java`): `@Deprecated` (deprecated by Shopify): `PENDING`, `OPEN`.

Not changed (open differences after the pass):
- `Fulfillment` vs admin `Fulfillment` (REST-shaped): not in schema, left unmarked: `order_id`, `created_at`, `updated_at`, `tracking_company`, `tracking_number`, `tracking_numbers`, `tracking_url`, `tracking_urls`, `receipt`, `shipment_status`, `location_id`, `origin_address`, `destination`, `line_items`, `notify_customer`, `admin_graphql_api_id`; type differs: service (kind mismatch: schema object FulfillmentService, Java String).
- `Fulfillment.FulfillmentLineItem` vs admin `FulfillmentLineItem` (REST-shaped): not in schema, left unmarked: `variant_id`, `title`, `sku`, `variant_title`, `vendor`, `fulfillment_service`, `product_id`, `requires_shipping`, `taxable`, `gift_card`, `name`, `variant_inventory_management`, `properties`, `product_exists`, `fulfillable_quantity`, `grams`, `price`, `total_discount`, `fulfillment_status`, `price_set`, `total_discount_set`, `discount_allocations`, `duties`, `admin_graphql_api_id`, `tax_lines`.
- `Fulfillment.DiscountAllocation` vs admin `DiscountAllocation` (REST-shaped): not in schema, left unmarked: `amount`, `amount_set`, `discount_application_index`.
- `Fulfillment.Duty` vs admin `Duty` (REST-shaped): not in schema, left unmarked: `harmonized_system_code`, `country_code_of_origin`, `shop_money`, `presentment_money`, `tax_lines`, `admin_graphql_api_id`.
- `Fulfillment.TaxLine` vs admin `TaxLine` (REST-shaped): not in schema, left unmarked: `price_set`, `channel_liable`; deprecated by Shopify, not annotated: `price`.
- `FulfillmentOrder` vs admin `FulfillmentOrder`: type differs: assignedLocation (name differs: schema FulfillmentOrderAssignedLocation, Java JsonNode); destination (name differs: schema FulfillmentOrderDestination, Java JsonNode); lineItems (name differs: schema FulfillmentOrderLineItemConnection, Java JsonNode); fulfillments (name differs: schema FulfillmentConnection, Java JsonNode).

No schema type of the same name: `Fulfillment.Receipt`, `Fulfillment.Address`, `Fulfillment.LineItemProperty`, `Fulfillment.PriceSet`.

## giftcard

3 Java types: 3 paired with a schema type, 0 without a schema type of that name.

REST-shaped files: `giftcard/GiftCard.java`.

Not changed (open differences after the pass):
- `GiftCard` vs admin `GiftCard` (REST-shaped): not in schema, left unmarked: `api_client_id`, `user_id`, `order_id`, `line_item_id`, `currency`, `code`, `last_characters`, `template_suffix`, `initial_value`, `customer_id`, `created_at`, `updated_at`, `disabled_at`, `expires_on`, `admin_graphql_api_id`; type differs: balance (name differs: schema MoneyV2, Java BigDecimal).

## inventory

4 Java types: 4 paired with a schema type, 0 without a schema type of that name.

REST-shaped files: `inventory/InventoryItem.java`, `inventory/InventoryLevel.java`.

Not changed (open differences after the pass):
- `InventoryItem` vs admin `InventoryItem` (REST-shaped): not in schema, left unmarked: `created_at`, `updated_at`, `requires_shipping`, `cost`, `country_code_of_origin`, `province_code_of_origin`, `harmonized_system_code`, `country_harmonized_system_codes`, `duplicate_sku_count`.
- `InventoryItem.CountryHarmonizedSystemCode` vs admin `CountryHarmonizedSystemCode` (REST-shaped): not in schema, left unmarked: `country_code`, `harmonized_system_code`.
- `InventoryLevel` vs admin `InventoryLevel` (REST-shaped): not in schema, left unmarked: `inventory_item_id`, `location_id`, `available`, `updated_at`, `admin_graphql_api_id`.

## invoice

1 Java types: 0 paired with a schema type, 1 without a schema type of that name.

No schema type of the same name: `DraftOrderInvoice`.

## location

3 Java types: 3 paired with a schema type, 0 without a schema type of that name.

REST-shaped files: `location/Location.java`.

Not changed (open differences after the pass):
- `Location` vs admin `Location` (REST-shaped): not in schema, left unmarked: `address1`, `address2`, `city`, `zip`, `province`, `country`, `phone`, `created_at`, `updated_at`, `country_code`, `country_name`, `province_code`, `legacy`, `active`, `admin_graphql_api_id`, `localized_country_name`, `localized_province_name`.

## market

10 Java types: 9 paired with a schema type, 1 without a schema type of that name.

Changed by the mechanical pass:
- `Market` (`market/Market.java`): `@Deprecated` (deprecated by Shopify): `enabled`, `primary`, `regions`, `webPresence`; `@Deprecated` (not in schema): `updatedAt`.

Not changed (open differences after the pass):
- `MarketRegion` vs admin `MarketRegion`: not in schema, left unmarked: `code`.

No schema type of the same name: `MarketWebPresenceDomain`.

## marketing

12 Java types: 9 paired with a schema type, 3 without a schema type of that name.

Changed by the mechanical pass:
- `MarketingActivity` (`marketing/MarketingActivity.java`): `@Deprecated` (deprecated by Shopify): `marketingChannel`, `statusBadgeType`.
- `MarketingActivityStatusBadgeType` (`marketing/MarketingActivityStatusBadgeType.java`): values added: `CRITICAL`.
- `MarketingEvent` (`marketing/MarketingEvent.java`): `@Deprecated` (deprecated by Shopify): `channel`.
- `MarketingTactic` (`marketing/MarketingTactic.java`): `@Deprecated` (not in schema): `DIRECT`.

Not changed (open differences after the pass):
- `MarketingActivity` vs admin `MarketingActivity`: type differs: utmParameters (name differs: schema UTMParameters, Java UtmParameters).
- `MarketingBudget` vs admin `MarketingBudget`: type differs: budgetType (enum mismatch: schema enum MarketingBudgetBudgetType, Java MarketingBudgetType).

No schema type of the same name: `MarketingApp`, `MarketingBudgetType`, `UtmParameters`.

## metafield

3 Java types: 2 paired with a schema type, 1 without a schema type of that name.

REST-shaped files: `metafield/Metafield.java`.

Not changed (open differences after the pass):
- `Metafield` vs admin `Metafield` (REST-shaped): not in schema, left unmarked: `owner_id`, `owner_resource`, `created_at`, `updated_at`, `admin_graphql_api_id`; type differs: type (scalar mismatch: schema String, Java MetafieldType).

No schema type of the same name: `MetafieldType`.

## metaobject

6 Java types: 6 paired with a schema type, 0 without a schema type of that name.

Not changed (open differences after the pass):
- `Metaobject` vs admin `Metaobject`: type differs: capabilities (name differs: schema MetaobjectCapabilityData, Java JsonNode).
- `MetaobjectFieldDefinition` vs admin `MetaobjectFieldDefinition`: type differs: validations (list mismatch: schema [MetafieldDefinitionValidation], Java JsonNode).

## mobileplatform

3 Java types: 3 paired with a schema type, 0 without a schema type of that name.

## onlinestore

27 Java types: 17 paired with a schema type, 10 without a schema type of that name.

Changed by the mechanical pass:
- `Article` (`onlinestore/Article.java`): `@Deprecated` (not in schema): `contentHtml`, `seo`.
- `ArticleAuthor` (`onlinestore/ArticleAuthor.java`): `@Deprecated` (not in schema): `email`, `firstName`, `lastName`, `bio`.
- `Blog` (`onlinestore/Blog.java`): `@Deprecated` (not in schema): `commentable`, `feedburnerUrl`, `seo`.
- `Menu` (`onlinestore/Menu.java`): `@Deprecated` (not in schema): `itemsCount`.
- `MenuItemType` (`onlinestore/MenuItemType.java`): `@Deprecated` (not in schema): `ACCOUNT`; values added: `METAOBJECT`, `CUSTOMER_ACCOUNT_PAGE`.
- `Page` (`onlinestore/Page.java`): `@Deprecated` (not in schema): `bodyHtml`, `seo`.
- `ThemeRole` (`onlinestore/ThemeRole.java`): values added: `ARCHIVED`, `LOCKED`, `MOBILE` (deprecated).

No schema type of the same name: `ArticleAuthorInput`, `ArticleImage`, `ArticleInput`, `BlogCommentable`, `PageInput`, `PageSeo`, `PageSeoInput`, `Theme`, `ThemeConnection`, `ThemeEdge`.

## order

14 Java types: 14 paired with a schema type, 0 without a schema type of that name.

REST-shaped files: `order/ShippingLine.java`.

Changed by the mechanical pass:
- `Order` (`order/Order.java`): `@Deprecated` (deprecated by Shopify): `totalPrice`, `subtotalPrice`, `totalShippingPrice`, `totalTax`; `@Deprecated` (not in schema): `currentSubtotalPrice`, `currentTotalTax`, `financialStatus`, `fulfillmentStatus`, `orderNumber`.
- `OrderCancelReason` (`order/OrderCancelReason.java`): values added: `DECLINED`, `STAFF`.
- `TaxLine` (`order/TaxLine.java`): `@Deprecated` (deprecated by Shopify): `price`.

Not changed (open differences after the pass):
- `Order` vs admin `Order`: type differs: billingAddress (name differs: schema MailingAddress, Java CustomerAddress); shippingAddress (name differs: schema MailingAddress, Java CustomerAddress); shippingLines (name differs: schema ShippingLineConnection, Java Connection<ShippingLine>); totalPrice (scalar mismatch: schema Money, Java MoneyScalar); subtotalPrice (scalar mismatch: schema Money, Java MoneyScalar); totalShippingPrice (scalar mismatch: schema Money, Java MoneyScalar); totalTax (scalar mismatch: schema Money, Java MoneyScalar).
- `OrderFinancialStatus` vs storefront `OrderFinancialStatus`: not in schema, left unmarked: `UNPAID`.
- `OrderFulfillmentStatus` vs storefront `OrderFulfillmentStatus`: not in schema, left unmarked: `IN_TRANSIT`; schema values not modelled: `IN_PROGRESS`.
- `OrderLineItem` vs storefront `OrderLineItem`: not in schema, left unmarked: `id`, `variantTitle`, `name`, `sku`, `vendor`, `weight`, `requiresShipping`, `taxable`, `isGiftCard`, `refundableQuantity`, `originalUnitPriceSet`, `discountedUnitPriceSet`, `originalTotalSet`, `discountedTotalSet`, `totalDiscountSet`; type differs: originalTotalPrice (name differs: schema MoneyV2, Java MoneyScalar); discountedTotalPrice (name differs: schema MoneyV2, Java MoneyScalar).
- `ShippingLine` vs admin `ShippingLine` (REST-shaped): not in schema, left unmarked: `price_set`, `carrier_identifier`, `discounted_price`, `discounted_price_set`, `tax_lines`, `requested_fulfillment_service_id`, `delivery_category`, `custom_attributes`; deprecated by Shopify, not annotated: `price`.
- `TaxLine` vs admin `TaxLine`: type differs: price (scalar mismatch: schema Money, Java MoneyScalar).

## orderedit

1 Java types: 1 paired with a schema type, 0 without a schema type of that name.

Not changed (open differences after the pass):
- `CalculatedOrder` vs admin `CalculatedOrder`: type differs: originalOrder (name differs: schema Order, Java JsonNode); addedLineItems (name differs: schema CalculatedLineItemConnection, Java JsonNode); subtotalPriceSet (name differs: schema MoneyBag, Java JsonNode).

## payment

15 Java types: 3 paired with a schema type, 12 without a schema type of that name.

Changed by the mechanical pass:
- `DisputeStatus` (`payment/DisputeStatus.java`): `@Deprecated` (deprecated by Shopify): `CHARGE_REFUNDED`; values added: `PREVENTED`.
- `ShopifyPaymentsAccount` (`payment/ShopifyPaymentsAccount.java`): `@Deprecated` (deprecated by Shopify): `chargeStatementDescriptor`.

No schema type of the same name: `Balance`, `DisputeReason`, `DisputeReasonDetails`, `PaymentDispute`, `PaymentDisputeConnection`, `PaymentDisputeEdge`, `Payout`, `PayoutConnection`, `PayoutEdge`, `PayoutInterval`, `PayoutSchedule`, `PayoutStatus`.

## pricelist

20 Java types: 13 paired with a schema type, 7 without a schema type of that name.

Changed by the mechanical pass:
- `PriceList` (`pricelist/PriceList.java`): `@Deprecated` (not in schema): `catalogContextRule`, `updatedAt`.

Not changed (open differences after the pass):
- `PriceListParent` vs admin `PriceListParent`: type differs: settings (name differs: schema PriceListAdjustmentSettings, Java PriceListParentSettings).
- `PriceListPrice` vs admin `PriceListPrice`: type differs: variant (name differs: schema ProductVariant, Java PriceListPriceVariant).

No schema type of the same name: `CatalogContextRule`, `CatalogContextRuleInput`, `PriceListInput`, `PriceListParentInput`, `PriceListParentSettings`, `PriceListParentSettingsInput`, `PriceListPriceVariant`.

## product

14 Java types: 14 paired with a schema type, 0 without a schema type of that name.

Changed by the mechanical pass:
- `Collection` (`product/Collection.java`): `@Deprecated` (deprecated by Shopify): `storefrontId`; `@Deprecated` (not in schema): `publishedAt`, `availablePublicationCount`, `onlineStoreUrl`, `onlineStorePreviewUrl`.
- `Product` (`product/Product.java`): `@Deprecated` (deprecated by Shopify): `totalVariants`.
- `ProductStatus` (`product/ProductStatus.java`): values added: `UNLISTED`.

Not changed (open differences after the pass):
- `Product` vs admin `Product`: type differs: variants (name differs: schema ProductVariantConnection, Java Connection<ProductVariant>).

## publication

4 Java types: 3 paired with a schema type, 1 without a schema type of that name.

Changed by the mechanical pass:
- `Publication` (`publication/Publication.java`): `@Deprecated` (deprecated by Shopify): `name`, `app`.

No schema type of the same name: `PublicationApp`.

## refund

12 Java types: 9 paired with a schema type, 3 without a schema type of that name.

Not changed (open differences after the pass):
- `Refund` vs admin `Refund`: type differs: transactions (name differs: schema OrderTransactionConnection, Java Connection<RefundTransaction>).
- `RefundInput` vs admin `RefundInput`: type differs: shipping (name differs: schema ShippingRefundInput, Java RefundShippingInput); transactions (name differs: schema OrderTransactionInput, Java List<RefundTransactionInput>).
- `RefundShippingInput` vs admin `RefundShippingInput`: not in schema, left unmarked: `amount`.

No schema type of the same name: `RefundTransaction`, `RefundTransactionInput`, `RefundedLineItem`.

## returns

15 Java types: 10 paired with a schema type, 5 without a schema type of that name.

Changed by the mechanical pass:
- `Return` (`returns/Return.java`): `@Deprecated` (not in schema): `updatedAt`.
- `ReturnInput` (`returns/ReturnInput.java`): `@Deprecated` (not in schema): `notifyCustomer` (also `@JsonInclude(NON_NULL)`).
- `ReturnLineItem` (`returns/ReturnLineItem.java`): `@Deprecated` (deprecated by Shopify): `returnReason`.
- `ReturnLineItemInput` (`returns/ReturnLineItemInput.java`): `@Deprecated` (not in schema): `returnReason` (also `@JsonInclude(NON_NULL)`).
- `ReturnReason` (`returns/ReturnReason.java`): values added: `UNKNOWN`.
- `ReturnStatus` (`returns/ReturnStatus.java`): `@Deprecated` (not in schema): `CANCELLED`; values added: `CANCELED`.

Not changed (open differences after the pass):
- `Return` vs admin `Return`: type differs: returnLineItems (name differs: schema ReturnLineItemTypeConnection, Java ReturnLineItemConnection).
- `ReturnLineItem` vs admin `ReturnLineItem`: type differs: fulfillmentLineItem (name differs: schema FulfillmentLineItem, Java FulfillmentLineItemReference).

No schema type of the same name: `FulfillmentLineItemReference`, `LineItemReference`, `ReturnLineItemConnection`, `ReturnLineItemEdge`, `ReturnOrder`.

## savedsearch

1 Java types: 1 paired with a schema type, 0 without a schema type of that name.

Not changed (open differences after the pass):
- `SavedSearch` vs admin `SavedSearch`: type differs: filters (list mismatch: schema [SearchFilter], Java JsonNode).

## scripttag

1 Java types: 1 paired with a schema type, 0 without a schema type of that name.

REST-shaped files: `scripttag/ScriptTag.java`.

Not changed (open differences after the pass):
- `ScriptTag` vs admin `ScriptTag` (REST-shaped): not in schema, left unmarked: `event`, `created_at`, `updated_at`, `display_scope`.

## shipping

25 Java types: 19 paired with a schema type, 6 without a schema type of that name.

Changed by the mechanical pass:
- `DeliveryMethodDefinition` (`shipping/DeliveryMethodDefinition.java`): `@Deprecated` (not in schema): `methodDefinitionType`.
- `DeliveryProfile` (`shipping/DeliveryProfile.java`): `@Deprecated` (not in schema): `active`, `hasUnparsedRates`.
- `ShippingLine` (`shipping/ShippingLine.java`): `@Deprecated` (deprecated by Shopify): `discountedPrice`, `originalPrice`, `requestedFulfillmentService`.

No schema type of the same name: `CarrierService`, `CarrierServiceConnection`, `CarrierServiceEdge`, `CarrierServiceType`, `DeliveryLocationConnection`, `DeliveryPrice`.

## shop

7 Java types: 6 paired with a schema type, 1 without a schema type of that name.

Changed by the mechanical pass:
- `Shop` (`shop/Shop.java`): `@Deprecated` (deprecated by Shopify): `billingAddress`.
- `ShopFeatures` (`shop/ShopFeatures.java`): `@Deprecated` (deprecated by Shopify): `captchaExternalDomains`, `internationalDomains`, `internationalPriceOverrides`, `internationalPriceRules`, `onboardingVisual`; `@Deprecated` (not in schema): `multiLocation`.
- `ShopPlan` (`shop/ShopPlan.java`): `@Deprecated` (deprecated by Shopify): `displayName`.

No schema type of the same name: `ShopDomain`.

## staff

3 Java types: 3 paired with a schema type, 0 without a schema type of that name.

Changed by the mechanical pass:
- `StaffMember` (`staff/StaffMember.java`): `@Deprecated` (not in schema): `accountOwner`, `permissions`.

Not changed (open differences after the pass):
- `StaffMember` vs admin `StaffMember`: type differs: avatar (name differs: schema Image, Java JsonNode).

## storecredit

1 Java types: 1 paired with a schema type, 0 without a schema type of that name.

Changed by the mechanical pass:
- `StoreCreditAccount` (`storecredit/StoreCreditAccount.java`): `@Deprecated` (not in schema): `customer`, `updatedAt`.

Not changed (open differences after the pass):
- `StoreCreditAccount` vs admin `StoreCreditAccount`: type differs: balance (name differs: schema MoneyV2, Java JsonNode).

## storefront

98 Java types: 86 paired with a schema type, 12 without a schema type of that name.

Changed by the mechanical pass:
- `Article` (`storefront/article/Article.java`): `@Deprecated` (deprecated by Shopify): `author`; `@Deprecated` (not in schema): `url`.
- `Blog` (`storefront/article/Blog.java`): `@Deprecated` (not in schema): `url`.
- `Cart` (`storefront/cart/Cart.java`): `@Deprecated` (deprecated by Shopify): `discountAllocations`.
- `CartBuyerIdentity` (`storefront/cart/CartBuyerIdentity.java`): `@Deprecated` (deprecated by Shopify): `deliveryAddressPreferences`.
- `CartBuyerIdentityInput` (`storefront/cart/CartBuyerIdentityInput.java`): `@Deprecated` (not in schema): `deliveryAddressPreferences` (also `@JsonInclude(NON_NULL)`).
- `CartCost` (`storefront/cart/CartCost.java`): `@Deprecated` (deprecated by Shopify): `totalTaxAmount`, `totalDutyAmount`.
- `Country` (`storefront/localization/Country.java`): `@Deprecated` (deprecated by Shopify): `market`.
- `Localization` (`storefront/localization/Localization.java`): `@Deprecated` (deprecated by Shopify): `market`.
- `ProductOption` (`storefront/product/ProductOption.java`): `@Deprecated` (deprecated by Shopify): `values`.
- `SearchType` (`storefront/search/SearchType.java`): `@Deprecated` (not in schema): `COLLECTION`, `QUERY`.

Not changed (open differences after the pass):
- `Article` vs storefront `Article`: type differs: seo (name differs: schema SEO, Java StorefrontSeo).
- `Blog` vs storefront `Blog`: type differs: seo (name differs: schema SEO, Java StorefrontSeo).
- `CartBuyerIdentity` vs storefront `CartBuyerIdentity`: type differs: deliveryAddressPreferences (name differs: schema DeliveryAddress, Java List<DeliveryAddressPreference>).
- `CartDiscountAllocation` vs storefront `CartDiscountAllocation`: not in schema, left unmarked: `title`, `code`.
- `CartInput` vs storefront `CartInput`: type differs: attributes (name differs: schema AttributeInput, Java List<CartAttribute>).
- `CartLine` vs storefront `CartLine`: type differs: merchandise (name differs: schema Merchandise, Java ProductVariant).
- `CartLineInput` vs storefront `CartLineInput`: type differs: attributes (name differs: schema AttributeInput, Java List<CartAttribute>).
- `CartLineUpdateInput` vs storefront `CartLineUpdateInput`: type differs: attributes (name differs: schema AttributeInput, Java List<CartAttribute>).
- `StorefrontCollection` vs storefront `Collection`: type differs: seo (name differs: schema SEO, Java StorefrontSeo).
- `StorefrontOrderConnection` vs storefront `OrderConnection`: type differs: totalCount (scalar mismatch: schema UnsignedInt64, Java Integer).
- `Metaobject` vs storefront `Metaobject`: type differs: seo (name differs: schema MetaobjectSEO, Java StorefrontSeo).
- `MetaobjectField` vs storefront `MetaobjectField`: type differs: reference (name differs: schema MetafieldReference, Java Object); references (name differs: schema MetafieldReferenceConnection, Java MetaobjectReferenceConnection).
- `StorefrontPage` vs storefront `Page`: type differs: seo (name differs: schema SEO, Java StorefrontSeo).
- `ProductFilter` vs storefront `ProductFilter`: not in schema, left unmarked: `id`, `label`, `type`, `values`.
- `StorefrontProduct` vs storefront `Product`: type differs: seo (name differs: schema SEO, Java StorefrontSeo).
- `Brand` vs storefront `Brand`: type differs: logo (name differs: schema MediaImage, Java StorefrontImage); squareLogo (name differs: schema MediaImage, Java StorefrontImage); coverImage (name differs: schema MediaImage, Java StorefrontImage).
- `StorefrontShop` vs storefront `Shop`: type differs: subscriptionPolicy (name differs: schema ShopPolicyWithDefault, Java ShopPolicy).

No schema type of the same name: `CartAttribute`, `CartLineConnection`, `CartLineEdge`, `DeliveryAddressPreference`, `StorefrontSeo`, `MetaobjectReferenceConnection`, `MetaobjectReferenceEdge`, `OrderAttribute`, `ProductFilterValue`, `SearchResultArticle`, `SearchResultBlog`, `SearchResultPage`.

## storefrontaccesstoken

1 Java types: 1 paired with a schema type, 0 without a schema type of that name.

## subscription

14 Java types: 12 paired with a schema type, 2 without a schema type of that name.

Not changed (open differences after the pass):
- `SubscriptionContract` vs admin `SubscriptionContract`: type differs: status (enum mismatch: schema enum SubscriptionContractSubscriptionStatus, Java SubscriptionContractStatus); billingPolicy (name differs: schema SubscriptionBillingPolicy, Java SellingPlanBillingPolicy); deliveryPolicy (name differs: schema SubscriptionDeliveryPolicy, Java SellingPlanDeliveryPolicy).

No schema type of the same name: `SubscriptionContractStatus`, `SubscriptionCustomer`.

## taxonomy

1 Java types: 1 paired with a schema type, 0 without a schema type of that name.

## transaction

6 Java types: 1 paired with a schema type, 5 without a schema type of that name.

No schema type of the same name: `ParentTransaction`, `Transaction`, `TransactionAmountSet`, `TransactionKind`, `TransactionStatus`.

## translation

4 Java types: 4 paired with a schema type, 0 without a schema type of that name.

## validation

3 Java types: 3 paired with a schema type, 0 without a schema type of that name.

Changed by the mechanical pass:
- `Validation` (`validation/Validation.java`): `@Deprecated` (not in schema): `merchantCode`, `status`, `appName`, `functionId`.

## webhook

7 Java types: 5 paired with a schema type, 2 without a schema type of that name.

Changed by the mechanical pass:
- `WebhookSubscription` (`webhook/WebhookSubscription.java`): `@Deprecated` (deprecated by Shopify): `callbackUrl`, `endpoint`; `@Deprecated` (not in schema): `privateMetafieldNamespaces`.
- `WebhookSubscriptionInput` (`webhook/WebhookSubscriptionInput.java`): `@Deprecated` (not in schema): `callbackUrl` (also `@JsonInclude(NON_NULL)`), `privateMetafieldNamespaces` (also `@JsonInclude(NON_NULL)`).

Not changed (open differences after the pass):
- `WebhookSubscription` vs admin `WebhookSubscription`: type differs: endpoint (name differs: schema WebhookSubscriptionEndpoint, Java WebhookEndpoint).

No schema type of the same name: `WebhookEndpoint`, `WebhookSubscriptionApiVersion`.
