package app.lyle.gateway;

import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TokenBucketTest {
    @Test
    void allowsABurstAndRefillsGraduallyUpToCapacity() {
        AtomicLong clock = new AtomicLong();
        TokenBucket bucket = new TokenBucket(2, 2, clock::get);

        assertThat(bucket.tryConsume()).isZero();
        assertThat(bucket.tryConsume()).isZero();
        assertThat(bucket.tryConsume()).isEqualTo(1);
        clock.set(250_000_000);
        assertThat(bucket.tryConsume()).isEqualTo(1);
        clock.set(500_000_000);
        assertThat(bucket.tryConsume()).isZero();
        assertThat(bucket.tryConsume()).isEqualTo(1);
        clock.set(10_000_000_000L);
        assertThat(bucket.tryConsume()).isZero();
        assertThat(bucket.tryConsume()).isZero();
        assertThat(bucket.tryConsume()).isEqualTo(1);
    }

    @Test
    void concurrentRequestsShareTheSameAllowance() {
        TokenBucket bucket = new TokenBucket(5, 1, () -> 0);
        long allowed = IntStream.range(0, 100).parallel()
                .filter(request -> bucket.tryConsume() == 0)
                .count();
        assertThat(allowed).isEqualTo(5);
    }
}
