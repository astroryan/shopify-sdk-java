package io.github.astroryan.commerce.extension;

/**
 * A value that belongs to the call and not to an entity, for example Cafe24's shop number. Every
 * request and query object accepts it through its builder's {@code scope} method.
 */
public interface RequestScopeExtension extends PlatformExtension {
}
