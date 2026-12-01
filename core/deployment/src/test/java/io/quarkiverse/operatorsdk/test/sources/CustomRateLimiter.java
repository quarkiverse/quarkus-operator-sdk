package io.quarkiverse.operatorsdk.test.sources;

import java.time.Duration;
import java.util.Optional;

import io.javaoperatorsdk.operator.processing.event.rate.RateLimiter;

@SuppressWarnings("rawtypes")
public class CustomRateLimiter implements RateLimiter {

    @Override
    public Optional<Duration> isLimited(RateLimitState rateLimitState) {
        return Optional.empty();
    }

    @Override
    public RateLimitState initState() {
        return null;
    }
}
