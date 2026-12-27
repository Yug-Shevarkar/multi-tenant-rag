package com.yug.rag.ingestion;

import com.yug.rag.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;

import java.time.ZoneOffset;
import java.time.ZonedDateTime;

@Component
public class SyncScheduler {

    private static final Logger log = LoggerFactory.getLogger(SyncScheduler.class);

    private final SyncStore store;
    private final SyncService service;

    public SyncScheduler(SyncStore store, SyncService service) {
        this.store = store;
        this.service = service;
    }

    @Scheduled(fixedDelayString = "${app.sync.tick-ms}", initialDelayString = "${app.sync.tick-ms}")
    public void runDue() {
        ZonedDateTime now = ZonedDateTime.now(ZoneOffset.UTC);
        for (SyncStore.Schedule schedule : store.scheduled()) {
            try {
                if (isDue(schedule, now)) {
                    TenantContext.set(schedule.tenantId());
                    service.start(schedule.tenantId(), schedule.sourceId());
                }
            } catch (Exception e) {
                // one broken source must not stop the others
                log.error("Scheduled sync failed for source {}", schedule.sourceId(), e);
            } finally {
                TenantContext.clear();
            }
        }
    }

    private boolean isDue(SyncStore.Schedule schedule, ZonedDateTime now) {
        if (schedule.lastRun() == null) {
            return true;
        }
        ZonedDateTime next = CronExpression.parse(schedule.cron())
                .next(schedule.lastRun().atZoneSameInstant(ZoneOffset.UTC));
        return next != null && !next.isAfter(now);
    }
}