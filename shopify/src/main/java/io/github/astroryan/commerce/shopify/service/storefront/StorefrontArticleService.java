package io.github.astroryan.commerce.shopify.service.storefront;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.StorefrontGraphQLClient;
import io.github.astroryan.commerce.shopify.model.storefront.article.Article;
import io.github.astroryan.commerce.shopify.model.storefront.article.ArticleConnection;
import io.github.astroryan.commerce.shopify.model.storefront.article.ArticleEdge;
import io.github.astroryan.commerce.shopify.model.storefront.article.Blog;
import io.github.astroryan.commerce.shopify.model.storefront.article.BlogConnection;
import io.github.astroryan.commerce.shopify.model.storefront.article.BlogEdge;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Storefront Article Service for blog and article operations.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StorefrontArticleService {

    private final StorefrontGraphQLClient storefrontGraphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    private static final String ARTICLE_FIELDS = """
            id
            title
            handle
            content
            contentHtml
            excerpt
            excerptHtml
            publishedAt
            author {
                name
                bio
                email
                firstName
                lastName
            }
            authorV2 {
                name
                bio
                email
                firstName
                lastName
            }
            image {
                url
                altText
                width
                height
            }
            seo {
                title
                description
            }
            tags
            url: onlineStoreUrl
            onlineStoreUrl
            """;

    private static final String BLOG_FIELDS = """
            id
            title
            handle
            seo {
                title
                description
            }
            url: onlineStoreUrl
            onlineStoreUrl
            """;

    /**
     * Get a blog by handle.
     *
     * @param shop Shop domain
     * @param storefrontAccessToken Storefront access token
     * @param handle Blog handle
     * @return Blog
     */
    public Mono<Blog> getBlogByHandle(String shop, String storefrontAccessToken, String handle) {
        String query = """
            query getBlog($handle: String!) {
                blog(handle: $handle) {
                    %s
                }
            }
            """.formatted(BLOG_FIELDS);

        Map<String, Object> variables = new HashMap<>();
        variables.put("handle", handle);

        return storefrontGraphQLClient.query(shop, storefrontAccessToken, query, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    if (data != null && data.has("blog")) {
                        return objectMapper.convertValue(data.get("blog"), Blog.class);
                    }
                    return null;
                });
    }

    /**
     * List all blogs.
     *
     * @param shop Shop domain
     * @param storefrontAccessToken Storefront access token
     * @param first Number of blogs to fetch
     * @param after Cursor for pagination
     * @return Blog connection
     */
    public Mono<BlogConnection> listBlogs(String shop, String storefrontAccessToken, int first, String after) {
        String query = """
            query listBlogs($first: Int!, $after: String) {
                blogs(first: $first, after: $after) {
                    edges {
                        cursor
                        node {
                            %s
                        }
                    }
                    pageInfo {
                        hasNextPage
                        hasPreviousPage
                        startCursor
                        endCursor
                    }
                }
            }
            """.formatted(BLOG_FIELDS);

        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first);
        if (after != null) {
            variables.put("after", after);
        }

        return storefrontGraphQLClient.query(shop, storefrontAccessToken, query, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    if (data != null && data.has("blogs")) {
                        Map<String, Object> connection = objectMapper.convertValue(data.get("blogs"), Map.class);
                        return mapToBlogConnection(connection);
                    }
                    return null;
                });
    }

    /**
     * Get an article by handle.
     *
     * @param shop Shop domain
     * @param storefrontAccessToken Storefront access token
     * @param blogHandle Blog handle
     * @param articleHandle Article handle
     * @return Article
     */
    public Mono<Article> getArticleByHandle(String shop, String storefrontAccessToken,
                                             String blogHandle, String articleHandle) {
        String query = """
            query getArticle($blogHandle: String!, $articleHandle: String!) {
                blog(handle: $blogHandle) {
                    articleByHandle(handle: $articleHandle) {
                        %s
                        blog {
                            id
                            title
                            handle
                        }
                    }
                }
            }
            """.formatted(ARTICLE_FIELDS);

        Map<String, Object> variables = new HashMap<>();
        variables.put("blogHandle", blogHandle);
        variables.put("articleHandle", articleHandle);

        return storefrontGraphQLClient.query(shop, storefrontAccessToken, query, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    if (data != null && data.has("blog")) {
                        Map<String, Object> blog = objectMapper.convertValue(data.get("blog"), Map.class);
                        if (blog != null && blog.containsKey("articleByHandle")) {
                            return objectMapper.convertValue(blog.get("articleByHandle"), Article.class);
                        }
                    }
                    return null;
                });
    }

    /**
     * List articles in a blog.
     *
     * @param shop Shop domain
     * @param storefrontAccessToken Storefront access token
     * @param blogHandle Blog handle
     * @param first Number of articles to fetch
     * @param after Cursor for pagination
     * @return Article connection
     */
    public Mono<ArticleConnection> listArticles(String shop, String storefrontAccessToken,
                                                 String blogHandle, int first, String after) {
        String query = """
            query listArticles($blogHandle: String!, $first: Int!, $after: String) {
                blog(handle: $blogHandle) {
                    articles(first: $first, after: $after) {
                        edges {
                            cursor
                            node {
                                %s
                                blog {
                                    id
                                    title
                                    handle
                                }
                            }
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
            """.formatted(ARTICLE_FIELDS);

        Map<String, Object> variables = new HashMap<>();
        variables.put("blogHandle", blogHandle);
        variables.put("first", first);
        if (after != null) {
            variables.put("after", after);
        }

        return storefrontGraphQLClient.query(shop, storefrontAccessToken, query, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    if (data != null && data.has("blog")) {
                        Map<String, Object> blog = objectMapper.convertValue(data.get("blog"), Map.class);
                        if (blog != null && blog.containsKey("articles")) {
                            Map<String, Object> connection = objectMapper.convertValue(blog.get("articles"), Map.class);
                            return mapToArticleConnection(connection);
                        }
                    }
                    return null;
                });
    }

    /**
     * List articles by tag.
     *
     * @param shop Shop domain
     * @param storefrontAccessToken Storefront access token
     * @param blogHandle Blog handle
     * @param tag Tag to filter by
     * @param first Number of articles to fetch
     * @return Article connection
     */
    public Mono<ArticleConnection> listArticlesByTag(String shop, String storefrontAccessToken,
                                                      String blogHandle, String tag, int first) {
        String query = """
            query listArticlesByTag($blogHandle: String!, $first: Int!, $query: String) {
                blog(handle: $blogHandle) {
                    articles(first: $first, query: $query) {
                        edges {
                            cursor
                            node {
                                %s
                                blog {
                                    id
                                    title
                                    handle
                                }
                            }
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
            """.formatted(ARTICLE_FIELDS);

        Map<String, Object> variables = new HashMap<>();
        variables.put("blogHandle", blogHandle);
        variables.put("first", first);
        variables.put("query", "tag:" + tag);

        return storefrontGraphQLClient.query(shop, storefrontAccessToken, query, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    if (data != null && data.has("blog")) {
                        Map<String, Object> blog = objectMapper.convertValue(data.get("blog"), Map.class);
                        if (blog != null && blog.containsKey("articles")) {
                            Map<String, Object> connection = objectMapper.convertValue(blog.get("articles"), Map.class);
                            return mapToArticleConnection(connection);
                        }
                    }
                    return null;
                });
    }

    private BlogConnection mapToBlogConnection(Map<String, Object> connection) {
        List<Map<String, Object>> edgeList = objectMapper.convertValue(
            connection.get("edges"),
            objectMapper.getTypeFactory().constructCollectionType(List.class, Map.class));

        List<BlogEdge> edges = edgeList.stream()
                .map(edge -> {
                    BlogEdge blogEdge = new BlogEdge();
                    blogEdge.setCursor((String) edge.get("cursor"));
                    blogEdge.setNode(objectMapper.convertValue(edge.get("node"), Blog.class));
                    return blogEdge;
                })
                .toList();

        PageInfo pageInfo = objectMapper.convertValue(connection.get("pageInfo"), PageInfo.class);

        BlogConnection result = new BlogConnection();
        result.setEdges(edges);
        result.setPageInfo(pageInfo);
        return result;
    }

    private ArticleConnection mapToArticleConnection(Map<String, Object> connection) {
        List<Map<String, Object>> edgeList = objectMapper.convertValue(
            connection.get("edges"),
            objectMapper.getTypeFactory().constructCollectionType(List.class, Map.class));

        List<ArticleEdge> edges = edgeList.stream()
                .map(edge -> {
                    ArticleEdge articleEdge = new ArticleEdge();
                    articleEdge.setCursor((String) edge.get("cursor"));
                    articleEdge.setNode(objectMapper.convertValue(edge.get("node"), Article.class));
                    return articleEdge;
                })
                .toList();

        PageInfo pageInfo = objectMapper.convertValue(connection.get("pageInfo"), PageInfo.class);

        ArticleConnection result = new ArticleConnection();
        result.setEdges(edges);
        result.setPageInfo(pageInfo);
        return result;
    }
}
