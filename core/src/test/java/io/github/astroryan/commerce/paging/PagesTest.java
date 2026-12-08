package io.github.astroryan.commerce.paging;

import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

class PagesTest {

    /** The cursors that were fetched, in order; "start" stands for null. */
    private final List<String> fetched = new ArrayList<>();

    /** Three pages of two numbers: 0 1 | 2 3 | 4 5, with the cursors null, "1" and "2". */
    private final Function<String, Mono<Page<Integer>>> threePages = cursor -> Mono.fromSupplier(() -> {
        fetched.add(cursor == null ? "start" : cursor);
        int page = cursor == null ? 0 : Integer.parseInt(cursor);
        return new Page<>(List.of(page * 2, page * 2 + 1), page < 2 ? String.valueOf(page + 1) : null);
    });

    @Test
    void allItemsOfAllPagesArriveInOrder() {
        StepVerifier.create(Pages.all(null, threePages)).expectNext(0, 1, 2, 3, 4, 5).verifyComplete();

        assertThat(fetched).containsExactly("start", "1", "2");
    }

    @Test
    void theStreamStartsAtTheGivenCursor() {
        StepVerifier.create(Pages.all("1", threePages)).expectNext(2, 3, 4, 5).verifyComplete();

        assertThat(fetched).containsExactly("1", "2");
    }

    @Test
    void nothingIsFetchedBeforeSomeoneSubscribes() {
        Flux<Integer> all = Pages.all(null, threePages);

        assertThat(fetched).isEmpty();
        all.blockFirst();
        assertThat(fetched).containsExactly("start");
    }

    @Test
    void aSubscriberThatStopsInTheFirstPageCausesOneFetch() {
        assertThat(Pages.all(null, threePages).take(1).collectList().block()).containsExactly(0);

        assertThat(fetched).containsExactly("start");
    }

    @Test
    void theNextPageIsNotFetchedWhileItemsOfThePageBeforeAreUndelivered() {
        StepVerifier.create(Pages.all(null, threePages), 1)
                .expectNext(0)
                .then(() -> assertThat(fetched).containsExactly("start"))
                .thenRequest(2)
                .expectNext(1, 2)
                .then(() -> assertThat(fetched).containsExactly("start", "1"))
                .thenCancel()
                .verify();

        assertThat(fetched).containsExactly("start", "1");
    }

    @Test
    void anEmptyPageWithACursorIsFollowed() {
        Function<String, Mono<Page<Integer>>> emptyFirstPage = cursor -> Mono.just(
                cursor == null ? new Page<>(List.of(), "next") : new Page<>(List.of(7), null));

        StepVerifier.create(Pages.all(null, emptyFirstPage)).expectNext(7).verifyComplete();
    }

    @Test
    void aFailedFetchEndsTheStreamWithItsError() {
        Function<String, Mono<Page<Integer>>> failingSecondPage = cursor -> cursor == null
                ? Mono.just(new Page<>(List.of(1), "next"))
                : Mono.error(new IllegalStateException("page 2"));

        StepVerifier.create(Pages.all(null, failingSecondPage)).expectNext(1)
                .verifyErrorMessage("page 2");
    }

    @Test
    void pageKnowsWhetherAnotherPageFollows() {
        assertThat(new Page<>(List.of(1), "next").hasNext()).isTrue();
        assertThat(new Page<>(List.of(1), null).hasNext()).isFalse();
    }
}
