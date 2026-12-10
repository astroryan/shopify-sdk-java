package io.github.astroryan.commerce.auth;

import io.github.astroryan.commerce.StoreRef;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * Keeps tokens in memory. Tokens are lost when the process ends, and the exclusive refresh holds
 * within this one process only: use it for one application instance, or for tests. The event marks
 * ({@link CredentialState}) are lost with the process too, so after a restart an old installation
 * event that is delivered again is accepted.
 */
public class InMemoryTokenStore implements TokenStore {

    // The token and the event mark of a store are one value, so that every change of either is one
    // atomic step of the map. An entry without a token is a mark that outlived its token
    private final Map<StoreRef, CredentialState> states = new ConcurrentHashMap<>();
    // The refresh that is running for a store; every caller that arrives meanwhile shares its result
    private final Map<StoreRef, Mono<StoreToken>> refreshes = new ConcurrentHashMap<>();

    @Override
    public Mono<StoreToken> load(StoreRef store) {
        return Mono.fromSupplier(() -> token(store));
    }

    @Override
    public Mono<Void> save(StoreRef store, StoreToken token) {
        return Mono.fromRunnable(() -> replaceToken(store, stored -> true, Objects.requireNonNull(token, "token")));
    }

    @Override
    public Mono<Void> delete(StoreRef store) {
        return Mono.fromRunnable(() -> replaceToken(store, stored -> true, null));
    }

    @Override
    public Mono<Boolean> deleteIfUnchanged(StoreRef store, StoreToken expected) {
        return Mono.fromSupplier(() -> expected != null && replaceToken(store, expected::equals, null));
    }

    @Override
    public Mono<CredentialState> updateAtomically(StoreRef store, UnaryOperator<CredentialState> update) {
        Objects.requireNonNull(update, "update");
        return Mono.fromSupplier(() -> {
            CredentialState[] after = new CredentialState[1];
            states.compute(store, (key, state) -> {
                after[0] = Objects.requireNonNull(update.apply(state != null ? state : CredentialState.EMPTY), "the updated state");
                return kept(after[0]);
            });
            return after[0];
        });
    }

    @Override
    public Mono<StoreToken> refreshExclusively(StoreRef store, StoreToken seen,
                                               Function<StoreToken, Mono<StoreToken>> refresher) {
        return Mono.defer(() -> refreshes.computeIfAbsent(store, key -> Mono
            .defer(() -> {
                StoreToken stored = token(key);
                if (stored == null || !Objects.equals(stored, seen)) {
                    // Refreshed (or deleted) by another caller since this one looked
                    return Mono.justOrEmpty(stored);
                }
                // Only in place of the token the refresh started from: a grant that was deleted or
                // replaced while the platform answered is not brought back or overwritten
                return refresher.apply(stored).flatMap(fresh ->
                    replaceToken(key, stored::equals, fresh) ? Mono.just(fresh) : Mono.justOrEmpty(token(key)));
            })
            .doFinally(signal -> refreshes.remove(key))
            // One run for all subscribers, and it finishes even when the first caller cancels
            .cache()));
    }

    private StoreToken token(StoreRef store) {
        CredentialState state = states.get(store);
        return state != null ? state.token() : null;
    }

    /**
     * Puts {@code token} (null: none) in place of the stored one when {@code condition} holds for the
     * stored one (null: none). The mark stays.
     *
     * @return whether the token was replaced
     */
    private boolean replaceToken(StoreRef store, Predicate<StoreToken> condition, StoreToken token) {
        AtomicBoolean replaced = new AtomicBoolean();
        states.compute(store, (key, state) -> {
            CredentialState current = state != null ? state : CredentialState.EMPTY;
            // A deletion needs a token to delete; a conditional write never matches "no token"
            boolean applies = (current.token() != null || token != null) && condition.test(current.token());
            replaced.set(applies);
            return applies ? kept(new CredentialState(token, current.lastEventAt(), current.revokedTokenDigest())) : state;
        });
        return replaced.get();
    }

    // The entry of a state, or none when it holds nothing at all
    private static CredentialState kept(CredentialState state) {
        return CredentialState.EMPTY.equals(state) ? null : state;
    }
}
