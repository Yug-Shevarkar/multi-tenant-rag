package com.yug.rag.tenant;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;
import java.util.function.BiFunction;

@Component
public class TenantDb {

    private final JdbcClient jdbc;
    private final TransactionTemplate transaction;

    public TenantDb(JdbcClient jdbc, PlatformTransactionManager manager) {
        this.jdbc = jdbc;
        this.transaction = new TransactionTemplate(manager);
    }

    public <T> T execute(BiFunction<JdbcClient, UUID, T> work) {
        UUID tenantId = TenantContext.require();
        return transaction.execute(status -> {
            // lasts only until this transaction ends, so pooled connections stay clean
            jdbc.sql("SELECT set_config('app.tenant_id', :tenant, true)")
                    .param("tenant", tenantId.toString())
                    .query(String.class)
                    .single();
            return work.apply(jdbc, tenantId);
        });
    }
}