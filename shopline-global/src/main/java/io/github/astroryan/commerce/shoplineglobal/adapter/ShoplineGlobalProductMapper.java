package io.github.astroryan.commerce.shoplineglobal.adapter;

import io.github.astroryan.commerce.model.Image;
import io.github.astroryan.commerce.model.OptionValue;
import io.github.astroryan.commerce.model.Product;
import io.github.astroryan.commerce.model.ProductOption;
import io.github.astroryan.commerce.model.Variant;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.GetAProductResponseProductOptionsItem;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.GetProductsResponseProductsItem;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.GetProductsResponseProductsItemVariantsItem;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.UpdateAProductResponseProductMediaItem;
import io.github.astroryan.commerce.shoplineglobal.ext.ShoplineGlobalProduct;
import io.github.astroryan.commerce.shoplineglobal.ext.ShoplineGlobalVariant;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * SHOPLINE global's product and variant as the unified ones. The specification declares the product once per
 * operation, so "get", "list", "create" and "update" return four generated classes (and four more for their
 * variants). All of them are read here through the widest one, the item of "get products": the others are
 * converted to it, and a field one of them lacks stays null.
 */
final class ShoplineGlobalProductMapper {

    private ShoplineGlobalProductMapper() {
    }

    /** @param product the product of any of the four operations */
    static Product product(ShoplineGlobalContext context, Object product, String currency) {
        GetProductsResponseProductsItem item = context.mapper.convertValue(product, GetProductsResponseProductsItem.class);
        List<String> optionNames = optionNames(item);
        List<Variant> variants = new ArrayList<>();
        for (GetProductsResponseProductsItemVariantsItem variant : orEmpty(item.getVariants())) {
            variants.add(variant(context, variant, item.getId(), optionNames, currency));
        }
        List<ProductOption> options = new ArrayList<>();
        for (GetAProductResponseProductOptionsItem option : orEmpty(item.getOptions())) {
            options.add(new ProductOption(option.getName(), orEmpty(option.getValues())));
        }
        List<Image> images = new ArrayList<>();
        for (UpdateAProductResponseProductMediaItem media : orEmpty(item.getMedia())) {
            // "images" is deprecated since v20260301; "media" also holds videos
            if ("IMAGE".equalsIgnoreCase(media.getContentType()) && media.getSrc() != null) {
                images.add(new Image(media.getSrc(), ShoplineGlobalValues.text(media.getAlt())));
            }
        }
        return Product.builder()
            .store(context.store)
            .id(item.getId())
            .title(item.getTitle())
            .descriptionHtml(item.getBodyHtml())
            .handle(item.getHandle())
            .status(ShoplineGlobalStatuses.product(item.getStatus()))
            .vendor(ShoplineGlobalValues.text(item.getVendor()))
            .tags(tags(item.getTags()))
            .options(options)
            .variants(variants)
            .images(images)
            .createdAt(ShoplineGlobalValues.instant(item.getCreatedAt()))
            .updatedAt(ShoplineGlobalValues.instant(item.getUpdatedAt()))
            .extension(new ShoplineGlobalProduct(ShoplineGlobalValues.text(item.getSubtitle()),
                ShoplineGlobalValues.text(item.getSpu()), ShoplineGlobalValues.text(item.getProductCategory()),
                ShoplineGlobalValues.text(item.getStandardCategoryId()), ShoplineGlobalValues.text(item.getPath()),
                item.getStatus()))
            .build();
    }

    /** The names of the product's options, in the order of {@code option1} to {@code option5} of its variants. */
    static List<String> optionNames(GetProductsResponseProductsItem product) {
        List<String> names = new ArrayList<>();
        for (GetAProductResponseProductOptionsItem option : orEmpty(product.getOptions())) {
            names.add(option.getName());
        }
        return names;
    }

    /**
     * @param variant     the variant of any operation
     * @param productId   used when the variant does not name its product
     * @param optionNames the names of the product's options; a variant has only the values
     */
    static Variant variant(ShoplineGlobalContext context, Object variant, String productId, List<String> optionNames,
                           String currency) {
        GetProductsResponseProductsItemVariantsItem item =
            context.mapper.convertValue(variant, GetProductsResponseProductsItemVariantsItem.class);
        List<String> values = Arrays.asList(item.getOption1(), item.getOption2(), item.getOption3(), item.getOption4(),
            item.getOption5());
        List<OptionValue> optionValues = new ArrayList<>();
        for (int i = 0; i < Math.min(optionNames.size(), values.size()); i++) {
            if (ShoplineGlobalValues.text(values.get(i)) != null) {
                optionValues.add(new OptionValue(optionNames.get(i), values.get(i)));
            }
        }
        return Variant.builder()
            .store(context.store)
            .id(item.getId())
            .productId(Objects.requireNonNullElse(item.getProductId(), productId))
            .sku(ShoplineGlobalValues.text(item.getSku()))
            .barcode(ShoplineGlobalValues.text(item.getBarcode()))
            .price(ShoplineGlobalValues.money(item.getPrice(), currency))
            .compareAtPrice(ShoplineGlobalValues.money(item.getCompareAtPrice(), currency))
            .optionValues(optionValues)
            .inventoryQuantity(item.getInventoryQuantity())
            .extension(new ShoplineGlobalVariant(item.getInventoryTracker(), ShoplineGlobalValues.text(item.getInventoryPolicy()),
                item.getInventoryItemId()))
            .build();
    }

    /**
     * A product's tags are one text on read (a list on write). The specification does not say how they are
     * joined; its customer example joins with commas, which is what is read here.
     */
    static List<String> tags(String tags) {
        List<String> list = new ArrayList<>();
        if (ShoplineGlobalValues.text(tags) != null) {
            for (String tag : tags.split(",")) {
                if (!tag.isBlank()) {
                    list.add(tag.trim());
                }
            }
        }
        return list;
    }

    private static <T> List<T> orEmpty(List<T> list) {
        return list == null ? List.of() : list;
    }
}
