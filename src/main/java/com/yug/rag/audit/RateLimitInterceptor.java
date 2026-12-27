package com.yug.rag.audit;

import com.yug.rag.tenant.TenantContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class RateLimitInterceptor implements HandlerInterceptor {

    private record Window(long minute, int count) {
    }

    private final Map<UUID, Window> windows = new ConcurrentHashMap<>();
    private final int perMinute;

    public RateLimitInterceptor(@Value("${app.rate-limit.per-minute}") int perMinute) {
        this.perMinute = perMinute;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        long minute = System.currentTimeMillis() / 60_000;
        Window window = windows.compute(TenantContext.require(), (tenant, old) ->
                old == null || old.minute() != minute ? new Window(minute, 1) : new Window(minute, old.count() + 1));
        if (window.count() > perMinute) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Rate limit reached, try again in a minute");
        }
        return true;
    }
}