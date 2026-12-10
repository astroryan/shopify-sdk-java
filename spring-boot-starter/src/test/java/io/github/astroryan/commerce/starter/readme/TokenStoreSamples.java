package io.github.astroryan.commerce.starter.readme;

import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.CredentialState;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.auth.TokenStore;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.concurrent.Callable;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/** The sketch of a shared token store in the starter's README.md; see {@link CommonSamples}. */
final class TokenStoreSamples {

    /** The application's own table access; every method is one statement. */
    interface StoreTokenDao {
        StoreToken find(StoreRef store);

        StoreToken findForUpdate(StoreRef store);

        CredentialState findStateForUpdate(StoreRef store);

        void upsert(StoreRef store, StoreToken token);

        void upsertState(StoreRef store, CredentialState state);

        void clearToken(StoreRef store);

        int clearTokenWhereAccessToken(StoreRef store, String accessToken);
    }

    /** The application's transactions, for example Spring's TransactionTemplate. */
    interface Transactions {
        <T> T inTransaction(Supplier<T> work);
    }

    // tag::jdbc-token-store[]
    static final class JdbcTokenStore implements TokenStore {

        private final Transactions tx;
        private final StoreTokenDao dao;      // one row per (platform key, store ID): token columns and mark columns

        JdbcTokenStore(Transactions tx, StoreTokenDao dao) {
            this.tx = tx;
            this.dao = dao;
        }

        @Override
        public Mono<StoreToken> load(StoreRef store) {
            return blocking(() -> dao.find(store));
        }

        @Override
        public Mono<Void> save(StoreRef store, StoreToken token) {
            return blocking(() -> {
                dao.upsert(store, token);                               // leaves the mark columns as they are
                return null;
            });
        }

        @Override
        public Mono<Void> delete(StoreRef store) {
            return blocking(() -> {
                dao.clearToken(store);                                  // token columns to NULL; the row and its mark stay
                return null;
            });
        }

        @Override
        public Mono<Boolean> deleteIfUnchanged(StoreRef store, StoreToken expected) {
            // UPDATE ... SET <token columns> = NULL WHERE access_token = ?
            return blocking(() -> dao.clearTokenWhereAccessToken(store, expected.accessToken()) == 1);
        }

        @Override
        public Mono<CredentialState> updateAtomically(StoreRef store, UnaryOperator<CredentialState> update) {
            return blocking(() -> tx.inTransaction(() -> {
                CredentialState before = dao.findStateForUpdate(store);  // SELECT ... FOR UPDATE; EMPTY for no row
                CredentialState after = update.apply(before);
                if (!after.equals(before)) {
                    dao.upsertState(store, after);                       // token columns NULL when after.token() is null
                }
                return after;
            }));
        }

        @Override
        public Mono<StoreToken> refreshExclusively(StoreRef store, StoreToken seen, Function<StoreToken, Mono<StoreToken>> refresher) {
            return blocking(() -> tx.inTransaction(() -> {
                StoreToken stored = dao.findForUpdate(store);            // SELECT ... FOR UPDATE: the lock of step 1
                if (stored == null || !stored.equals(seen)) {
                    return stored;                                       // step 2: another instance has refreshed
                }
                StoreToken fresh = refresher.apply(stored).block();      // step 3; a failure rolls back: step 5
                dao.upsert(store, fresh);                                // step 4, committed with the release of the lock
                return fresh;
            }));
        }

        private static <T> Mono<T> blocking(Callable<T> work) {
            return Mono.fromCallable(work).subscribeOn(Schedulers.boundedElastic());   // a null result is an empty Mono
        }
    }
    // end::jdbc-token-store[]
}
