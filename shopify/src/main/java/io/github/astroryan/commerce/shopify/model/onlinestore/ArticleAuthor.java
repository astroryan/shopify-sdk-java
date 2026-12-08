package io.github.astroryan.commerce.shopify.model.onlinestore;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * The author of an article.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ArticleAuthor {

    /**
     * The author's name.
     */
    @JsonProperty("name")
    private String name;

    /**
     * The author's email.
     */
    @Deprecated // Not a field of ArticleAuthor in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("email")
    private String email;

    /**
     * The author's first name.
     */
    @Deprecated // Not a field of ArticleAuthor in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("firstName")
    private String firstName;

    /**
     * The author's last name.
     */
    @Deprecated // Not a field of ArticleAuthor in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("lastName")
    private String lastName;

    /**
     * The author's bio.
     */
    @Deprecated // Not a field of ArticleAuthor in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("bio")
    private String bio;
}
