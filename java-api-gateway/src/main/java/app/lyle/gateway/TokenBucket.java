package app.lyle.gateway;

import java.util.function.LongSupplier;

final class TokenBucket {
    private static final long NANOS_PER_SECOND = 1_000_000_000L;

    private final int capacity;
    private final int refillPerSecond;
    private final LongSupplier nanoTime;
    private double tokens;
    private long lastRefill;

    TokenBucket(int capacity, int refillPerSecond, LongSupplier nanoTime) {
        this.capacity = capacity;
        this.refillPerSecond = refillPerSecond;
        this.nanoTime = nanoTime;
        tokens = capacity;
        lastRefill = nanoTime.getAsLong();
    }

    synchronized long tryConsume() {
        long now = nanoTime.getAsLong();
        double elapsedSeconds = (now - lastRefill) / (double) NANOS_PER_SECOND;
        tokens = Math.min(capacity, tokens + elapsedSeconds * refillPerSecond);
        lastRefill = now;

        if (tokens >= 1) {
            tokens--;
            return 0;
        }

        return Math.max(1, (long) Math.ceil((1 - tokens) / refillPerSecond));
    }
}
