package io.github.astroryan.commerce.shopify.model.metafield;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum MetafieldType {
    // String types
    SINGLE_LINE_TEXT_FIELD("single_line_text_field"),
    MULTI_LINE_TEXT_FIELD("multi_line_text_field"),
    RICH_TEXT_FIELD("rich_text_field"),
    
    // Number types
    NUMBER_INTEGER("number_integer"),
    NUMBER_DECIMAL("number_decimal"),
    
    // Date types
    DATE("date"),
    DATE_TIME("date_time"),
    
    // Boolean type
    BOOLEAN("boolean"),
    
    // Color type
    COLOR("color"),
    
    // Weight type
    WEIGHT("weight"),
    
    // Volume type
    VOLUME("volume"),
    
    // Dimension type
    DIMENSION("dimension"),
    
    // Money type
    MONEY("money"),
    
    // Rating type
    RATING("rating"),
    
    // URL type
    URL("url"),
    
    // JSON type
    JSON("json"),
    
    // File reference types
    FILE_REFERENCE("file_reference"),
    PAGE_REFERENCE("page_reference"),
    PRODUCT_REFERENCE("product_reference"),
    VARIANT_REFERENCE("variant_reference"),
    COLLECTION_REFERENCE("collection_reference"),
    
    // List types
    LIST_SINGLE_LINE_TEXT_FIELD("list.single_line_text_field"),
    LIST_NUMBER_INTEGER("list.number_integer"),
    LIST_NUMBER_DECIMAL("list.number_decimal"),
    LIST_DATE("list.date"),
    LIST_DATE_TIME("list.date_time"),
    LIST_COLOR("list.color"),
    LIST_WEIGHT("list.weight"),
    LIST_VOLUME("list.volume"),
    LIST_DIMENSION("list.dimension"),
    LIST_MONEY("list.money"),
    LIST_RATING("list.rating"),
    LIST_URL("list.url"),
    LIST_FILE_REFERENCE("list.file_reference"),
    LIST_PAGE_REFERENCE("list.page_reference"),
    LIST_PRODUCT_REFERENCE("list.product_reference"),
    LIST_VARIANT_REFERENCE("list.variant_reference"),
    LIST_COLLECTION_REFERENCE("list.collection_reference"),

    // Identifier, link and language types
    ID("id"),
    LINK("link"),
    LANGUAGE("language"),
    LIST_LINK("list.link"),

    // Further reference types
    ARTICLE_REFERENCE("article_reference"),
    COMPANY_REFERENCE("company_reference"),
    CUSTOMER_REFERENCE("customer_reference"),
    METAOBJECT_REFERENCE("metaobject_reference"),
    MIXED_REFERENCE("mixed_reference"),
    ORDER_REFERENCE("order_reference"),
    PRODUCT_TAXONOMY_VALUE_REFERENCE("product_taxonomy_value_reference"),
    LIST_ARTICLE_REFERENCE("list.article_reference"),
    LIST_COMPANY_REFERENCE("list.company_reference"),
    LIST_CUSTOMER_REFERENCE("list.customer_reference"),
    LIST_METAOBJECT_REFERENCE("list.metaobject_reference"),
    LIST_MIXED_REFERENCE("list.mixed_reference"),
    LIST_ORDER_REFERENCE("list.order_reference"),
    LIST_PRODUCT_TAXONOMY_VALUE_REFERENCE("list.product_taxonomy_value_reference"),

    // Further measurement types
    ANTENNA_GAIN("antenna_gain"),
    AREA("area"),
    BATTERY_CHARGE_CAPACITY("battery_charge_capacity"),
    BATTERY_ENERGY_CAPACITY("battery_energy_capacity"),
    CAPACITANCE("capacitance"),
    CONCENTRATION("concentration"),
    DATA_STORAGE_CAPACITY("data_storage_capacity"),
    DATA_TRANSFER_RATE("data_transfer_rate"),
    DISPLAY_DENSITY("display_density"),
    DISTANCE("distance"),
    DURATION("duration"),
    ELECTRIC_CURRENT("electric_current"),
    ELECTRICAL_RESISTANCE("electrical_resistance"),
    ENERGY("energy"),
    FREQUENCY("frequency"),
    ILLUMINANCE("illuminance"),
    INDUCTANCE("inductance"),
    LUMINOUS_FLUX("luminous_flux"),
    MASS_FLOW_RATE("mass_flow_rate"),
    POWER("power"),
    PRESSURE("pressure"),
    RESOLUTION("resolution"),
    ROTATIONAL_SPEED("rotational_speed"),
    SOUND_LEVEL("sound_level"),
    SPEED("speed"),
    TEMPERATURE("temperature"),
    THERMAL_POWER("thermal_power"),
    VOLTAGE("voltage"),
    VOLUMETRIC_FLOW_RATE("volumetric_flow_rate"),
    LIST_ANTENNA_GAIN("list.antenna_gain"),
    LIST_AREA("list.area"),
    LIST_BATTERY_CHARGE_CAPACITY("list.battery_charge_capacity"),
    LIST_BATTERY_ENERGY_CAPACITY("list.battery_energy_capacity"),
    LIST_CAPACITANCE("list.capacitance"),
    LIST_CONCENTRATION("list.concentration"),
    LIST_DATA_STORAGE_CAPACITY("list.data_storage_capacity"),
    LIST_DATA_TRANSFER_RATE("list.data_transfer_rate"),
    LIST_DISPLAY_DENSITY("list.display_density"),
    LIST_DISTANCE("list.distance"),
    LIST_DURATION("list.duration"),
    LIST_ELECTRIC_CURRENT("list.electric_current"),
    LIST_ELECTRICAL_RESISTANCE("list.electrical_resistance"),
    LIST_ENERGY("list.energy"),
    LIST_FREQUENCY("list.frequency"),
    LIST_ILLUMINANCE("list.illuminance"),
    LIST_INDUCTANCE("list.inductance"),
    LIST_LUMINOUS_FLUX("list.luminous_flux"),
    LIST_MASS_FLOW_RATE("list.mass_flow_rate"),
    LIST_POWER("list.power"),
    LIST_PRESSURE("list.pressure"),
    LIST_RESOLUTION("list.resolution"),
    LIST_ROTATIONAL_SPEED("list.rotational_speed"),
    LIST_SOUND_LEVEL("list.sound_level"),
    LIST_SPEED("list.speed"),
    LIST_TEMPERATURE("list.temperature"),
    LIST_THERMAL_POWER("list.thermal_power"),
    LIST_VOLTAGE("list.voltage"),
    LIST_VOLUMETRIC_FLOW_RATE("list.volumetric_flow_rate"),

    // Legacy types (deprecated but still supported)
    STRING("string"),
    INTEGER("integer");
    
    private final String value;
    
    MetafieldType(String value) {
        this.value = value;
    }
    
    @JsonValue
    public String getValue() {
        return value;
    }

    // Shopify sends the lowercase type name, and new types appear between API versions:
    // an unknown one maps to null instead of failing the whole response.
    @JsonCreator
    static MetafieldType fromJson(String value) {
        for (MetafieldType type : values()) {
            if (type.value.equals(value) || type.name().equals(value)) {
                return type;
            }
        }
        return null;
    }

    public static MetafieldType fromValue(String value) {
        if (value == null) {
            return null;
        }
        
        for (MetafieldType type : values()) {
            if (type.value.equals(value)) {
                return type;
            }
        }
        
        throw new IllegalArgumentException("Unknown metafield type: " + value);
    }
    
    public boolean isStringType() {
        return this == SINGLE_LINE_TEXT_FIELD || this == MULTI_LINE_TEXT_FIELD || 
               this == RICH_TEXT_FIELD || this == STRING;
    }
    
    public boolean isNumberType() {
        return this == NUMBER_INTEGER || this == NUMBER_DECIMAL || this == INTEGER;
    }
    
    public boolean isDateType() {
        return this == DATE || this == DATE_TIME;
    }
    
    public boolean isBooleanType() {
        return this == BOOLEAN;
    }
    
    public boolean isListType() {
        return value.startsWith("list.");
    }
    
    public boolean isReferenceType() {
        return value.contains("_reference");
    }
    
    public boolean isLegacyType() {
        return this == STRING || this == INTEGER;
    }
}