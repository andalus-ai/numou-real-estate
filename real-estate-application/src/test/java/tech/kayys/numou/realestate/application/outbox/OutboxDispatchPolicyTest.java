package tech.kayys.numou.realestate.application.outbox;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OutboxDispatchPolicyTest {
    @Test
    void backoffDoublesAndCapsAtConfiguredMaximum() {
        var policy = new OutboxDispatchPolicy(10, 5, Duration.ofSeconds(30),
                Duration.ofSeconds(2), Duration.ofSeconds(10));

        assertEquals(Duration.ofSeconds(2), policy.backoffForAttempt(1));
        assertEquals(Duration.ofSeconds(4), policy.backoffForAttempt(2));
        assertEquals(Duration.ofSeconds(8), policy.backoffForAttempt(3));
        assertEquals(Duration.ofSeconds(10), policy.backoffForAttempt(4));
        assertEquals(Duration.ofSeconds(10), policy.backoffForAttempt(5));
    }

    @Test
    void rejectsInvalidAttemptNumber() {
        var policy = new OutboxDispatchPolicy(10, 5, Duration.ofSeconds(30),
                Duration.ofSeconds(2), Duration.ofSeconds(10));
        assertThrows(IllegalArgumentException.class, () -> policy.backoffForAttempt(0));
    }
}
