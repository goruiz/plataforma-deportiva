package com.platform.backend.shared.infraestructure.ratelimit;

import com.platform.backend.shared.domain.exception.GenericErrorMessage;
import com.platform.backend.shared.infraestructure.exceptions.ApiErrorWriter;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Slows down, per client, the requests of {@link RateLimitedEndpoint}: the ones that can be used to guess a secret, to
 * create accounts in bulk or to make the server send email. Each one has its own allowance
 * ({@link RateLimitProperties}).
 *
 * <p>The client is the address of the connection. The {@code X-Forwarded-For} headers are not read here, because
 * anybody can send them and rotating them would skip the limit: behind a proxy, Tomcat replaces the address with the
 * forwarded one only when the proxy is a trusted one ({@code server.forward-headers-strategy=native}).
 */
public class LoginRateLimiterFilter extends OncePerRequestFilter {

    /** What is known of one client on one endpoint. */
    private static final class TrackedBucket {
        private final Bucket bucket;
        private final Duration window;
        private volatile long lastSeenNanos;

        private TrackedBucket(Bucket bucket, Duration window, long nowNanos) {
            this.bucket = bucket;
            this.window = window;
            this.lastSeenNanos = nowNanos;
        }

        private boolean isIdleSince(long nowNanos) {
            return nowNanos - lastSeenNanos > window.toNanos();
        }
    }

    private final Map<String, RateLimitedEndpoint> endpointsByPath = Arrays.stream(RateLimitedEndpoint.values())
            .collect(Collectors.toUnmodifiableMap(RateLimitedEndpoint::getPath, Function.identity()));
    private final Map<String, TrackedBucket> buckets = new ConcurrentHashMap<>();
    private final AtomicLong nextCleanupNanos;

    private final RateLimitProperties properties;
    private final ApiErrorWriter apiErrorWriter;

    public LoginRateLimiterFilter(RateLimitProperties properties, ApiErrorWriter apiErrorWriter) {
        this.properties = properties;
        this.apiErrorWriter = apiErrorWriter;
        this.nextCleanupNanos = new AtomicLong(System.nanoTime() + properties.cleanupInterval().toNanos());
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !HttpMethod.POST.matches(request.getMethod()) || !endpointsByPath.containsKey(request.getServletPath());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        long nowNanos = System.nanoTime();
        forgetIdleClients(nowNanos);

        RateLimitedEndpoint endpoint = endpointsByPath.get(request.getServletPath());
        TrackedBucket tracked = buckets.computeIfAbsent(
                request.getRemoteAddr() + ":" + endpoint, key -> newTrackedBucket(endpoint, nowNanos));
        tracked.lastSeenNanos = nowNanos;

        if (tracked.bucket.tryConsume(1)) {
            chain.doFilter(request, response);
        } else {
            apiErrorWriter.write(response, HttpStatus.TOO_MANY_REQUESTS, GenericErrorMessage.TOO_MANY_REQUESTS);
        }
    }

    private TrackedBucket newTrackedBucket(RateLimitedEndpoint endpoint, long nowNanos) {
        RateLimitProperties.Limit limit = properties.limits().get(endpoint);
        Bandwidth bandwidth = Bandwidth.builder()
                .capacity(limit.capacity())
                .refillIntervally(limit.capacity(), limit.window())
                .build();
        return new TrackedBucket(Bucket.builder().addLimit(bandwidth).build(), limit.window(), nowNanos);
    }

    /** How many clients are being tracked; the test of the cleanup reads it. */
    int trackedClientCount() {
        return buckets.size();
    }

    /**
     * A client that has not asked for longer than its window has its allowance full again, so forgetting it changes
     * nothing for it; without this the map would grow with every address that ever called.
     */
    private void forgetIdleClients(long nowNanos) {
        long dueAt = nextCleanupNanos.get();
        if (nowNanos - dueAt < 0 || !nextCleanupNanos.compareAndSet(dueAt, nowNanos + properties.cleanupInterval().toNanos())) {
            return;
        }
        buckets.values().removeIf(tracked -> tracked.isIdleSince(nowNanos));
    }
}
