package io.github.astroryan.commerce.shoplineasia;

import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.model.Image;
import io.github.astroryan.commerce.model.Money;
import io.github.astroryan.commerce.model.OptionValue;
import io.github.astroryan.commerce.model.Product;
import io.github.astroryan.commerce.model.ProductOption;
import io.github.astroryan.commerce.model.Variant;
import io.github.astroryan.commerce.shoplineasia.ext.ShoplineAsiaProduct;
import io.github.astroryan.commerce.shoplineasia.ext.ShoplineAsiaVariant;
import io.github.astroryan.commerce.shoplineasia.openapi.model.GiftVariantOptionsItem;
import io.github.astroryan.commerce.shoplineasia.openapi.model.Media;
import io.github.astroryan.commerce.shoplineasia.openapi.model.ProductFieldTitlesItem;
import io.github.astroryan.commerce.shoplineasia.openapi.model.ProductVariation;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads a SHOPLINE Asia product into the unified model, and decides how unified prices are written.
 *
 * <ul>
 *   <li><b>Text</b> is taken in the store's default language; every language is in {@link ShoplineAsiaProduct}.</li>
 *   <li><b>A product without variations</b> shows one variant that is the product itself: it has
 *       the product's ID, SKU, prices and quantity.</li>
 *   <li><b>Price</b>: the platform has a price and a sale price, where zero means "not on sale".
 *       The unified {@code price} is what the customer pays: the sale price when it is above zero,
 *       and then {@code compareAtPrice} is the platform's price. With {@code same_price} the
 *       variations take the product's prices.</li>
 *   <li><b>Options</b>: {@code variant_options} are the values; those with the same {@code index}
 *       belong to one option, whose name is the {@code field_titles} entry at that index.</li>
 * </ul>
 *
 * Not confirmed with a live store: that a product without variations sends {@code variations: []}
 * (an absent field is read the same way), that an unset sale price is zero and not null (null is
 * read the same way), and that {@code field_titles} is ordered by {@code index}. The shapes are those of
 * the {@code product/create} and {@code product/remove} payloads in
 * https://open-api.docs.shoplineapp.com/docs/webhook-topic-and-payload-examples (read 2026-12-09).
 */
final class ShoplineAsiaProductMapper {

    private final ShoplineAsiaSupport support;

    ShoplineAsiaProductMapper(ShoplineAsiaSupport support) {
        this.support = support;
    }

    /** The platform's price and sale price for a write. */
    record Prices(BigDecimal price, BigDecimal priceSale) {
    }

    Product product(io.github.astroryan.commerce.shoplineasia.openapi.model.Product product, String language) {
        String rawStatus = product.getStatus() == null ? null : product.getStatus().getValue();
        return Product.builder().store(support.store).id(product.getId())
            .title(support.text(product.getTitleTranslations(), language))
            .descriptionHtml(support.text(product.getDescriptionTranslations(), language))
            .status(ShoplineAsiaStatuses.product(rawStatus))
            .vendor(product.getBrand())
            .tags(product.getTags())
            .options(options(product, language))
            .variants(variants(product, language))
            .images(images(product, language))
            .createdAt(ShoplineAsiaSupport.instant(product.getCreatedAt()))
            .updatedAt(ShoplineAsiaSupport.instant(product.getUpdatedAt()))
            .extension(new ShoplineAsiaProduct(support.translations(product.getTitleTranslations()),
                support.translations(product.getDescriptionTranslations()),
                support.translations(product.getSummaryTranslations()), product.getCategoryIds(),
                product.getRetailStatus() == null ? null : product.getRetailStatus().getValue(),
                product.getSamePrice(), product.getUnlimitedQuantity(), rawStatus, hasNoVariations(product)))
            .build();
    }

    /** At least one: the variations, or the product itself when it has none. */
    List<Variant> variants(io.github.astroryan.commerce.shoplineasia.openapi.model.Product product, String language) {
        if (hasNoVariations(product)) {
            return List.of(variant(product.getId(), product.getSku(), product.getBarcode(), product.getPrice(),
                product.getPriceSale(), List.of(), product.getQuantity(),
                new ShoplineAsiaVariant(ShoplineAsiaMoney.amount(product.getMemberPrice()),
                    ShoplineAsiaMoney.amount(product.getRetailPrice()), ShoplineAsiaMoney.amount(product.getCost()),
                    ShoplineAsiaMoney.amount(product.getPriceSale()), product.getGtin(), product.getMpn(),
                    product.getPreorderLimit()), product.getId()));
        }
        boolean samePrice = Boolean.TRUE.equals(product.getSamePrice());
        List<Variant> variants = new ArrayList<>();
        for (ProductVariation variation : product.getVariations()) {
            var price = samePrice ? product.getPrice() : variation.getPrice();
            var priceSale = samePrice ? product.getPriceSale() : variation.getPriceSale();
            var memberPrice = samePrice ? product.getMemberPrice() : variation.getMemberPrice();
            variants.add(variant(variation.getId(), variation.getSku(), variation.getBarcode(), price, priceSale,
                optionValues(product, variation, language), variation.getQuantity(),
                new ShoplineAsiaVariant(ShoplineAsiaMoney.amount(memberPrice),
                    ShoplineAsiaMoney.amount(variation.getRetailPrice()), ShoplineAsiaMoney.amount(variation.getCost()),
                    ShoplineAsiaMoney.amount(priceSale), variation.getGtin(), variation.getMpn(),
                    variation.getPreorderLimit()), product.getId()));
        }
        return variants;
    }

    static boolean hasNoVariations(io.github.astroryan.commerce.shoplineasia.openapi.model.Product product) {
        return product.getVariations() == null || product.getVariations().isEmpty();
    }

    /**
     * What to send for a unified price: with a {@code compareAtPrice} the unified price is the sale
     * price. Without one only the platform's price is written and its sale price stays as it is,
     * unless {@link ShoplineAsiaVariant#priceSale()} sets it.
     */
    Prices pricesToWrite(String field, Money price, Money compareAtPrice, ShoplineAsiaVariant extension,
                         ShoplineAsiaStoreFacts facts) {
        support.checkCurrency(field + "price", price, facts);
        support.checkCurrency(field + "compareAtPrice", compareAtPrice, facts);
        BigDecimal priceSale = extension == null ? null : extension.priceSale();
        if (compareAtPrice == null) {
            return new Prices(price == null ? null : price.amount(), priceSale);
        }
        if (price == null) {
            throw support.invalid(field + "compareAtPrice", "needs price as well: it is written as the price, and price as the sale price");
        }
        if (priceSale != null) {
            throw support.invalid(Extensions.fieldName(ShoplineAsiaVariant.class, "priceSale"),
                "cannot be combined with compareAtPrice, which already makes price the sale price");
        }
        return new Prices(compareAtPrice.amount(), price.amount());
    }

    private Variant variant(String id, String sku, String barcode,
                            io.github.astroryan.commerce.shoplineasia.openapi.model.Money price,
                            io.github.astroryan.commerce.shoplineasia.openapi.model.Money priceSale,
                            List<OptionValue> optionValues, BigDecimal quantity, ShoplineAsiaVariant extension,
                            String productId) {
        boolean onSale = ShoplineAsiaMoney.isSet(priceSale);
        return Variant.builder().store(support.store).id(id).productId(productId).sku(sku).barcode(barcode)
            .price(ShoplineAsiaMoney.of(onSale ? priceSale : price))
            .compareAtPrice(onSale ? ShoplineAsiaMoney.of(price) : null)
            .optionValues(optionValues)
            .inventoryQuantity(ShoplineAsiaSupport.whole(quantity))
            .extension(extension).build();
    }

    private List<ProductOption> options(io.github.astroryan.commerce.shoplineasia.openapi.model.Product product,
                                        String language) {
        if (product.getVariantOptions() == null) {
            return List.of();
        }
        Map<String, List<String>> values = new LinkedHashMap<>();
        product.getVariantOptions().stream()
            .sorted(Comparator.comparing(option -> option.getIndex() == null ? Long.MAX_VALUE : option.getIndex()))
            .forEach(option -> values.computeIfAbsent(optionName(product, option, language), name -> new ArrayList<>())
                .add(support.text(option.getNameTranslations(), language)));
        List<ProductOption> options = new ArrayList<>();
        values.forEach((name, list) -> options.add(new ProductOption(name, list.stream().filter(v -> v != null).toList())));
        return options;
    }

    private List<OptionValue> optionValues(io.github.astroryan.commerce.shoplineasia.openapi.model.Product product,
                                           ProductVariation variation, String language) {
        if (variation.getVariantOptionIds() == null || product.getVariantOptions() == null) {
            return List.of();
        }
        List<OptionValue> values = new ArrayList<>();
        for (String id : variation.getVariantOptionIds()) {
            product.getVariantOptions().stream().filter(option -> id.equals(option.getId())).findFirst()
                .ifPresent(option -> values.add(new OptionValue(optionName(product, option, language),
                    support.text(option.getNameTranslations(), language))));
        }
        return values;
    }

    /**
     * The options of a variation by their dimension on the platform: the type of each of its variant
     * options ({@code color}, {@code size}, {@code custom_1} to {@code custom_3}) with the option's
     * value in the language. Unlike {@link Variant#optionValues()} this says which dimension a value
     * belongs to in the platform's own terms, whatever the option is titled.
     *
     * @return null when it cannot be said: the variation names an option the product does not list,
     *         an option has no type or no value in the language, or two of its options have one type
     */
    Map<String, String> optionsByType(io.github.astroryan.commerce.shoplineasia.openapi.model.Product product,
                                      ProductVariation variation, String language) {
        if (variation.getVariantOptionIds() == null || product.getVariantOptions() == null) {
            return null;
        }
        Map<String, String> byType = new LinkedHashMap<>();
        for (String id : variation.getVariantOptionIds()) {
            GiftVariantOptionsItem option = product.getVariantOptions().stream()
                .filter(candidate -> id != null && id.equals(candidate.getId())).findFirst().orElse(null);
            String type = option == null ? null : option.getTypeRaw();
            String value = option == null ? null : support.text(option.getNameTranslations(), language);
            if (type == null || value == null || byType.put(type, value) != null) {
                return null;
            }
        }
        return byType;
    }

    /** The title at the option's index; the option's type ({@code color}, {@code size}) when there is none. */
    private String optionName(io.github.astroryan.commerce.shoplineasia.openapi.model.Product product,
                              GiftVariantOptionsItem option, String language) {
        List<ProductFieldTitlesItem> titles = product.getFieldTitles();
        if (option.getIndex() != null && titles != null && option.getIndex() >= 0 && option.getIndex() < titles.size()) {
            ProductFieldTitlesItem title = titles.get(option.getIndex().intValue());
            String name = support.text(title.getNameTranslations(), language);
            return name != null ? name : title.getLabel();
        }
        return String.valueOf(option.getType());
    }

    private List<Image> images(io.github.astroryan.commerce.shoplineasia.openapi.model.Product product, String language) {
        if (product.getMedias() == null) {
            return List.of();
        }
        List<Image> images = new ArrayList<>();
        for (Media media : product.getMedias()) {
            // 'images' is an object keyed by rendition; 'original' is the file as it was uploaded
            if (media.getImages() instanceof Map<?, ?> renditions && renditions.get("original") instanceof Map<?, ?> original
                && original.get("url") instanceof String url) {
                images.add(new Image(url, support.text(media.getAltTranslations(), language)));
            }
        }
        return images;
    }
}
