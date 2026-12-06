package app.podstash.core.model

import app.podstash.core.model.AutoQueue.Candidate
import app.podstash.core.model.AutoQueueMode.BOTTOM
import app.podstash.core.model.AutoQueueMode.OFF
import app.podstash.core.model.AutoQueueMode.TOP
import app.podstash.core.model.QueueLimitAction.ONLY_TOP
import app.podstash.core.model.QueueLimitAction.STOP
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

class AutoQueueTest {
    private fun c(
        id: String,
        mode: AutoQueueMode,
        d: Int,
    ) = Candidate(id, mode, day(d))

    private fun apply(
        queue: List<String>,
        vararg candidates: Candidate,
        limit: Int = 100,
        action: QueueLimitAction = STOP,
        excluded: Set<String> = emptySet(),
    ) = AutoQueue.apply(queue, candidates.toList(), limit, action, excluded)

    @Test fun `TOP inserts at the top so it plays next`() {
        assertThat(apply(listOf("a", "b"), c("n", TOP, 5))).containsExactly("n", "a", "b").inOrder()
    }

    @Test fun `BOTTOM appends to the end`() {
        assertThat(apply(listOf("a", "b"), c("n", BOTTOM, 5))).containsExactly("a", "b", "n").inOrder()
    }

    @Test fun `OFF is never queued`() {
        assertThat(apply(listOf("a"), c("n", OFF, 5))).containsExactly("a")
    }

    @Test fun `several TOP episodes from one refresh keep release order oldest first`() {
        assertThat(apply(listOf("a"), c("new3", TOP, 3), c("new1", TOP, 1), c("new2", TOP, 2)))
            .containsExactly("new1", "new2", "new3", "a").inOrder()
    }

    @Test fun `several BOTTOM episodes from one refresh keep release order oldest first`() {
        assertThat(apply(listOf("a"), c("x3", BOTTOM, 3), c("x1", BOTTOM, 1), c("x2", BOTTOM, 2)))
            .containsExactly("a", "x1", "x2", "x3").inOrder()
    }

    @Test fun `mixed modes from one refresh`() {
        assertThat(apply(listOf("a"), c("b2", BOTTOM, 2), c("t2", TOP, 2), c("off", OFF, 1), c("t1", TOP, 1), c("b1", BOTTOM, 1)))
            .containsExactly("t1", "t2", "a", "b1", "b2").inOrder()
    }

    @Test fun `a newer TOP episode goes above an older TOP episode already queued`() {
        // yesterday's news is still unplayed at the top; today's arrives and plays first
        assertThat(apply(listOf("news-yesterday", "a"), c("news-today", TOP, 6)))
            .containsExactly("news-today", "news-yesterday", "a").inOrder()
    }

    @Test fun `episodes already queued or excluded are not added again`() {
        assertThat(apply(listOf("a", "b"), c("a", TOP, 1), c("b", BOTTOM, 1), c("playing", TOP, 2), excluded = setOf("playing")))
            .containsExactly("a", "b").inOrder()
    }

    @Test fun `duplicate candidates are added once`() {
        assertThat(apply(emptyList(), c("n", BOTTOM, 1), c("n", BOTTOM, 1))).containsExactly("n")
    }

    @Test fun `empty queue`() {
        assertThat(apply(emptyList(), c("t", TOP, 1), c("b", BOTTOM, 1))).containsExactly("t", "b").inOrder()
    }

    @Test fun `same publish time is ordered deterministically by id`() {
        assertThat(apply(emptyList(), c("z", BOTTOM, 1), c("y", BOTTOM, 1))).containsExactly("y", "z").inOrder()
    }

    @Nested
    inner class Limit {
        @Test fun `STOP adds nothing when the queue is full`() {
            assertThat(
                apply(listOf("a", "b"), c("t", TOP, 1), c("b1", BOTTOM, 1), limit = 2, action = STOP),
            ).containsExactly("a", "b").inOrder()
        }

        @Test fun `STOP fills the remaining slots, TOP first, then BOTTOM in release order`() {
            assertThat(apply(listOf("a"), c("b1", BOTTOM, 1), c("t1", TOP, 3), c("b2", BOTTOM, 2), limit = 3, action = STOP))
                .containsExactly("t1", "a", "b1").inOrder()
        }

        @Test fun `ONLY_TOP still adds TOP episodes beyond the limit but no BOTTOM`() {
            assertThat(apply(listOf("a", "b"), c("t1", TOP, 1), c("t2", TOP, 2), c("b1", BOTTOM, 1), limit = 2, action = ONLY_TOP))
                .containsExactly("t1", "t2", "a", "b").inOrder()
        }

        @Test fun `ONLY_TOP below the limit behaves normally for BOTTOM`() {
            assertThat(apply(listOf("a"), c("t1", TOP, 1), c("b1", BOTTOM, 1), c("b2", BOTTOM, 2), limit = 3, action = ONLY_TOP))
                .containsExactly("t1", "a", "b1").inOrder()
        }

        @Test fun `queue already above the limit is left alone`() {
            assertThat(apply(listOf("a", "b", "c"), c("b1", BOTTOM, 1), limit = 2, action = STOP)).containsExactly("a", "b", "c").inOrder()
        }

        @ParameterizedTest
        @EnumSource(QueueLimitAction::class)
        fun `limit zero adds BOTTOM never`(action: QueueLimitAction) {
            assertThat(apply(emptyList(), c("b1", BOTTOM, 1), limit = 0, action = action)).isEmpty()
        }
    }
}
