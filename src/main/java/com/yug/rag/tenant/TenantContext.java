package com.yug.rag.tenant;

import org.slf4j.MDC;

import java.util.UUID;

public final class TenantContext {

    private static final ThreadLocal<UUID> CURRENT = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(UUID tenantId) {
        CURRENT.set(tenantId);
        MDC.put("tenantId", tenantId.toString());
    }

    public static UUID require() {
        UUID tenantId = CURRENT.get();
        if (tenantId == null) {
            throw new IllegalStateException("No tenant in context");
        }
        return tenantId;
    }

    public static void clear() {
        CURRENT.remove();
        MDC.remove("tenantId");
    }
}