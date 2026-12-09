package com.rootcauseai.rootcause_common.security;

import java.util.UUID;

public final class TenantContext {
    
    private static final ThreadLocal<Identity> CURRENT = new ThreadLocal<>();

    private TenantContext() {
    }

    public record Identity(UUID tenantId, UUID projectId) {
    }

    public static void set(UUID tenantId, UUID projectId) {
        CURRENT.set(new Identity(tenantId, projectId));
    }

    public static Identity get() {
        return CURRENT.get();
    }

    public static UUID tenantId() {
        Identity i = CURRENT.get();
        return i == null ? null : i.tenantId();
    }

    public static UUID projectId() {
        Identity i = CURRENT.get();
        return i == null ? null : i.projectId();
    }

    public static void clear() {
        CURRENT.remove();
    }
}
