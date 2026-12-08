package io.github.astroryan.commerce.shopify.model.analytics;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a ShopifyQL query response.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ShopifyqlResponse {

    @JsonProperty("tableData")
    private TableData tableData;

    @JsonProperty("parseErrors")
    private List<ParseError> parseErrors;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TableData {

        @JsonProperty("columns")
        private List<TableColumn> columns;

        @JsonProperty("rowData")
        private List<List<String>> rowData;

        @JsonProperty("unformattedData")
        private List<List<Object>> unformattedData;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TableColumn {

        @JsonProperty("name")
        private String name;

        @JsonProperty("dataType")
        private String dataType;

        @JsonProperty("displayName")
        private String displayName;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ParseError {

        @JsonProperty("code")
        private String code;

        @JsonProperty("message")
        private String message;

        @JsonProperty("range")
        private ErrorRange range;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ErrorRange {

        @JsonProperty("start")
        private ErrorPosition start;

        @JsonProperty("end")
        private ErrorPosition end;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ErrorPosition {

        @JsonProperty("line")
        private Integer line;

        @JsonProperty("character")
        private Integer character;
    }
}
