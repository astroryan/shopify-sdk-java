package io.github.astroryan.commerce.shopify.service.onlinestore;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.onlinestore.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

/**
 * Service for managing Shopify blogs and articles.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BlogService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    /**
     * Retrieves a single blog by ID.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param blogId      the blog ID
     * @return Mono of Blog
     */
    public Mono<Blog> getBlog(String shop, String accessToken, String blogId) {
        String query = """
            query getBlog($id: ID!) {
                blog(id: $id) {
                    id
                    title
                    handle
                    templateSuffix
                    createdAt
                    updatedAt
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", blogId);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractBlogFromResponse);
    }

    /**
     * Retrieves a list of blogs with pagination.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param first       the number of blogs to retrieve
     * @param after       the cursor for pagination
     * @return Mono of BlogConnection
     */
    public Mono<BlogConnection> getBlogs(String shop, String accessToken, Integer first, String after) {
        String graphQLQuery = """
            query getBlogs($first: Int!, $after: String) {
                blogs(first: $first, after: $after) {
                    edges {
                        node {
                            id
                            title
                            handle
                            createdAt
                            updatedAt
                        }
                        cursor
                    }
                    pageInfo {
                        hasNextPage
                        hasPreviousPage
                        startCursor
                        endCursor
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first != null ? first : 10);
        if (after != null) {
            variables.put("after", after);
        }

        return graphQLClient.query(shop, accessToken, graphQLQuery, variables)
                .map(this::extractBlogConnectionFromResponse);
    }

    /**
     * Retrieves a single article by ID.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param articleId   the article ID
     * @return Mono of Article
     */
    public Mono<Article> getArticle(String shop, String accessToken, String articleId) {
        String query = """
            query getArticle($id: ID!) {
                article(id: $id) {
                    id
                    title
                    body
                    handle
                    author {
                        name
                    }
                    isPublished
                    publishedAt
                    summary
                    image {
                        id
                        url
                        altText
                        width
                        height
                    }
                    tags
                    templateSuffix
                    createdAt
                    updatedAt
                    blog {
                        id
                        title
                        handle
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", articleId);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractArticleFromResponse);
    }

    /**
     * Retrieves articles for a blog with pagination.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param blogId      the blog ID
     * @param first       the number of articles to retrieve
     * @param after       the cursor for pagination
     * @param query       the search query; must be null
     * @return Mono of ArticleConnection
     * @deprecated {@code Blog.articles} no longer accepts a search query.
     *             Use {@link #getArticles(String, String, String, Integer, String)}.
     *             This method fails when {@code query} is not null.
     */
    @Deprecated
    public Mono<ArticleConnection> getArticles(String shop, String accessToken, String blogId, Integer first, String after, String query) {
        if (query != null) {
            return Mono.error(new IllegalArgumentException("Blog.articles no longer accepts a search query"));
        }
        return getArticles(shop, accessToken, blogId, first, after);
    }

    /**
     * Retrieves articles for a blog with pagination.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param blogId      the blog ID
     * @param first       the number of articles to retrieve
     * @param after       the cursor for pagination
     * @return Mono of ArticleConnection
     */
    public Mono<ArticleConnection> getArticles(String shop, String accessToken, String blogId, Integer first, String after) {
        String graphQLQuery = """
            query getArticles($blogId: ID!, $first: Int!, $after: String) {
                blog(id: $blogId) {
                    articles(first: $first, after: $after) {
                        edges {
                            node {
                                id
                                title
                                handle
                                author {
                                    name
                                }
                                isPublished
                                publishedAt
                                summary
                                tags
                                createdAt
                                updatedAt
                            }
                            cursor
                        }
                        pageInfo {
                            hasNextPage
                            hasPreviousPage
                            startCursor
                            endCursor
                        }
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("blogId", blogId);
        variables.put("first", first != null ? first : 10);
        if (after != null) {
            variables.put("after", after);
        }

        return graphQLClient.query(shop, accessToken, graphQLQuery, variables)
                .map(this::extractArticleConnectionFromBlogResponse);
    }

    /**
     * Creates a new article in a blog.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param blogId      the blog ID
     * @param input       the article input
     * @return Mono of Article
     */
    public Mono<Article> createArticle(String shop, String accessToken, String blogId, ArticleInput input) {
        String mutation = """
            mutation articleCreate($article: ArticleCreateInput!) {
                articleCreate(article: $article) {
                    article {
                        id
                        title
                        body
                        handle
                        author {
                            name
                        }
                        isPublished
                        publishedAt
                        summary
                        tags
                        createdAt
                        updatedAt
                    }
                    userErrors {
                        field
                        message
                    }
                }
            }
            """;

        Map<String, Object> articleInput = objectMapper.convertValue(input, Map.class);
        articleInput.put("blogId", blogId);

        Map<String, Object> variables = new HashMap<>();
        variables.put("article", articleInput);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractArticleFromMutationResponse(response, "articleCreate"));
    }

    /**
     * Updates an existing article.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param articleId   the article ID
     * @param input       the article input
     * @return Mono of Article
     */
    public Mono<Article> updateArticle(String shop, String accessToken, String articleId, ArticleInput input) {
        String mutation = """
            mutation articleUpdate($id: ID!, $article: ArticleUpdateInput!) {
                articleUpdate(id: $id, article: $article) {
                    article {
                        id
                        title
                        body
                        handle
                        author {
                            name
                        }
                        isPublished
                        publishedAt
                        summary
                        tags
                        createdAt
                        updatedAt
                    }
                    userErrors {
                        field
                        message
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", articleId);
        variables.put("article", objectMapper.convertValue(input, Map.class));

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractArticleFromMutationResponse(response, "articleUpdate"));
    }

    /**
     * Deletes an article.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param articleId   the article ID
     * @return Mono of String (deleted article ID)
     */
    public Mono<String> deleteArticle(String shop, String accessToken, String articleId) {
        String mutation = """
            mutation articleDelete($id: ID!) {
                articleDelete(id: $id) {
                    deletedArticleId
                    userErrors {
                        field
                        message
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", articleId);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(this::extractDeletedArticleIdFromResponse);
    }

    private Blog extractBlogFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("blog")) {
                JsonNode blogNode = data.get("blog");
                if (!blogNode.isNull()) {
                    return objectMapper.treeToValue(blogNode, Blog.class);
                }
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting blog from response", e);
            throw new ShopifyApiException("Failed to parse blog response", e);
        }
    }

    private BlogConnection extractBlogConnectionFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("blogs")) {
                JsonNode blogsNode = data.get("blogs");
                return objectMapper.treeToValue(blogsNode, BlogConnection.class);
            }
            return new BlogConnection();
        } catch (Exception e) {
            log.error("Error extracting blog connection from response", e);
            throw new ShopifyApiException("Failed to parse blogs response", e);
        }
    }

    private Article extractArticleFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("article")) {
                JsonNode articleNode = data.get("article");
                if (!articleNode.isNull()) {
                    return objectMapper.treeToValue(articleNode, Article.class);
                }
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting article from response", e);
            throw new ShopifyApiException("Failed to parse article response", e);
        }
    }

    private ArticleConnection extractArticleConnectionFromBlogResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("blog")) {
                JsonNode blogNode = data.get("blog");
                if (!blogNode.isNull() && blogNode.has("articles")) {
                    JsonNode articlesNode = blogNode.get("articles");
                    return objectMapper.treeToValue(articlesNode, ArticleConnection.class);
                }
            }
            return new ArticleConnection();
        } catch (Exception e) {
            log.error("Error extracting article connection from response", e);
            throw new ShopifyApiException("Failed to parse articles response", e);
        }
    }

    private Article extractArticleFromMutationResponse(GraphQLResponse response, String mutationName) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(mutationName)) {
                JsonNode mutationNode = data.get(mutationName);
                checkUserErrors(mutationNode, "Article mutation failed");
                if (mutationNode.has("article")) {
                    JsonNode articleNode = mutationNode.get("article");
                    if (!articleNode.isNull()) {
                        return objectMapper.treeToValue(articleNode, Article.class);
                    }
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting article from mutation response", e);
            throw new ShopifyApiException("Failed to parse article mutation response", e);
        }
    }

    private String extractDeletedArticleIdFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("articleDelete")) {
                JsonNode mutationNode = data.get("articleDelete");
                checkUserErrors(mutationNode, "Article deletion failed");
                if (mutationNode.has("deletedArticleId")) {
                    return mutationNode.get("deletedArticleId").asText();
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting deleted article ID from response", e);
            throw new ShopifyApiException("Failed to parse article delete response", e);
        }
    }

    private void checkUserErrors(JsonNode mutationNode, String errorPrefix) {
        if (mutationNode.has("userErrors")) {
            JsonNode userErrors = mutationNode.get("userErrors");
            if (userErrors.isArray() && userErrors.size() > 0) {
                StringBuilder errorMessage = new StringBuilder(errorPrefix + ": ");
                for (JsonNode error : userErrors) {
                    String field = error.has("field") ? error.get("field").asText() : "unknown";
                    String message = error.has("message") ? error.get("message").asText() : "unknown error";
                    errorMessage.append(String.format("[%s: %s] ", field, message));
                }
                throw new ShopifyApiException(errorMessage.toString());
            }
        }
    }
}
