package com.documentprocessor.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Lightweight fixed-window rate limiter protecting sensitive authentication and presigned-upload endpoints.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final long WINDOW_MS = 60_000L;
    private static final int MAX_TRACKED_KEYS = 10_000;

    @Value("${app.security.rate-limit.enabled:true}")
    private boolean enabled = true;

    @Value("${app.security.rate-limit.auth-requests-per-minute:30}")
    private int authRequestsPerMinute = 30;

    @Value("${app.security.rate-limit.upload-requests-per-minute:60}")
    private int uploadRequestsPerMinute = 60;

    private final ConcurrentHashMap<String, WindowCounter> buckets = new ConcurrentHashMap<>();
    private final AtomicLong lastCleanupAt = new AtomicLong(System.currentTimeMillis());

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (!enabled) {
            filterChain.doFilter(request, response);
            return;
        }

        String method = request.getMethod();
        String path = request.getRequestURI();
        int limit = resolveLimit(method, path);
        if (limit <= 0) {
            filterChain.doFilter(request, response);
            return;
        }

        long now = System.currentTimeMillis();
        evictExpiredBucketsIfNeeded(now);

        String bucketGroup = path.startsWith("/api/v1/auth/") ? "auth" : "upload";
        String clientIp = request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
        String key = bucketGroup + ":" + clientIp;

        WindowCounter counter = buckets.compute(key, (k, existing) -> {
            if (existing == null || (now - existing.windowStartMs) >= WINDOW_MS) {
                return new WindowCounter(now, 1);
            }
            existing.count.incrementAndGet();
            return existing;
        });

        int currentCount = counter.count.get();
        if (currentCount > limit) {
            long retryAfterSeconds = Math.max(1L, ((counter.windowStartMs + WINDOW_MS) - now + 999L) / 1000L);
            response.setStatus(429);
            response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter().write(
                    "{\"error\":\"Too many requests. Please try again later.\",\"status\":429}"
            );
            return;
        }

        filterChain.doFilter(request, response);
    }

    private int resolveLimit(String method, String path) {
        if (!"POST".equalsIgnoreCase(method) || path == null) {
            return -1;
        }
        if ("/api/v1/auth/login".equals(path) || "/api/v1/auth/register".equals(path)) {
            return authRequestsPerMinute;
        }
        if ("/api/v1/documents/upload-url".equals(path)) {
            return uploadRequestsPerMinute;
        }
        return -1;
    }

    private void evictExpiredBucketsIfNeeded(long now) {
        if (buckets.size() < 500 && (now - lastCleanupAt.get()) < WINDOW_MS) {
            return;
        }
        if (!lastCleanupAt.compareAndSet(lastCleanupAt.get(), now) && buckets.size() < MAX_TRACKED_KEYS) {
            return;
        }
        for (Map.Entry<String, WindowCounter> entry : buckets.entrySet()) {
            if ((now - entry.getValue().windowStartMs) >= WINDOW_MS) {
                buckets.remove(entry.getKey(), entry.getValue());
            }
        }
        if (buckets.size() > MAX_TRACKED_KEYS) {
            buckets.clear();
        }
    }

    public void resetBucketsForTesting() {
        buckets.clear();
    }

    private static final class WindowCounter {
        private final long windowStartMs;
        private final AtomicInteger count;

        private WindowCounter(long windowStartMs, int initialCount) {
            this.windowStartMs = windowStartMs;
            this.count = new AtomicInteger(initialCount);
        }
    }
}
