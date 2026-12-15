// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.security;

import com.cosmos.multiagent.config.AppProperties;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

@Service
public class RateLimitService {

    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final int requestsPerMinute;
    private final Counter rejectionsCounter;

    public RateLimitService(AppProperties props) {
        this.requestsPerMinute = props.rateLimit().requestsPerMinute();
        this.rejectionsCounter = null;
    }

    @Autowired
    public RateLimitService(AppProperties props, ObjectProvider<MeterRegistry> meterRegistry) {
        this.requestsPerMinute = props.rateLimit().requestsPerMinute();
        MeterRegistry registry = meterRegistry.getIfAvailable();
        this.rejectionsCounter = registry != null
                ? Counter.builder("multiagent.rate_limit.rejections")
                        .description("Number of rate-limited completion requests")
                        .register(registry)
                : null;
    }

    public void checkOrThrow(String userId) {
        Bucket bucket = buckets.computeIfAbsent(userId, k -> Bucket.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(requestsPerMinute)
                        .refillGreedy(requestsPerMinute, Duration.ofMinutes(1))
                        .build())
                .build());
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (!probe.isConsumed()) {
            if (rejectionsCounter != null) {
                rejectionsCounter.increment();
            }
            long waitSeconds = Math.max(1L, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()));
            throw new RateLimitExceededException(waitSeconds);
        }
    }
}
