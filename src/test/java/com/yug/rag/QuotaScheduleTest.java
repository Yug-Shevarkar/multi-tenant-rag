package com.yug.rag;

import com.jayway.jsonpath.JsonPath;
import com.yug.rag.ingestion.SyncScheduler;
import com.yug.rag.tenant.TenantContext;
import com.yug.rag.tenant.TenantDb;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest(properties = {"app.quota.max-documents=3", "app.quota.queries-per-day=1",
        "app.sync.tick-ms=3600000"})
@AutoConfigureMockMvc
class QuotaScheduleTest {

    @Autowired MockMvc mvc;
    @Autowired TenantDb db;
    @Autowired SyncScheduler scheduler;
    @MockitoBean ChatModel chat;

    @Test
    void secondQuestionOfTheDayIsRefused() throws Exception {
        String token = token();
        assertEquals(200, ask(token));
        assertEquals(429, ask(token));
    }

    @Test
    void documentQuotaFailsTheJob() throws Exception {
        String token = token();
        String source = source(token, "id,content\n1,a\n2,b\n3,c\n4,d\n");
        String started = send("/api/data-sources/" + source + "/ingest", token, "");
        String jobId = JsonPath.read(started, "$.jobId");

        String job = "";
        for (int attempt = 0; attempt < 600; attempt++) {
            job = mvc.perform(get("/api/jobs/" + jobId).header("Authorization", token))
                    .andReturn().getResponse().getContentAsString();
            if (!"RUNNING".equals(JsonPath.<String>read(job, "$.status"))) {
                break;
            }
            Thread.sleep(100);
        }
        assertEquals("FAILED", JsonPath.<String>read(job, "$.status"));
        assertEquals("Document quota reached", JsonPath.<String>read(job, "$.error"));
    }

    @Test
    void scheduledSyncRunsWithoutARequest() throws Exception {
        String token = token();
        String source = source(token, "id,content\n1,a\n2,b\n");
        String url = "/api/data-sources/" + source + "/schedule";
        mvc.perform(put(url).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"cron\":\"* * * * * *\"}"));

        scheduler.runDue();

        String me = mvc.perform(get("/api/me").header("Authorization", token))
                .andReturn().getResponse().getContentAsString();
        TenantContext.set(UUID.fromString(JsonPath.read(me, "$.tenantId")));
        int documents = 0;
        for (int attempt = 0; attempt < 600 && documents < 2; attempt++) {
            Thread.sleep(100);
            documents = db.execute((jdbc, tenant) ->
                    jdbc.sql("SELECT count(*) FROM documents").query(Integer.class).single());
        }
        TenantContext.clear();
        mvc.perform(put(url).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"cron\":\"\"}"));
        assertEquals(2, documents);
    }

    private int ask(String token) throws Exception {
        return mvc.perform(post("/api/ask").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"What is the refund policy?\"}"))
                .andReturn().getResponse().getStatus();
    }

    private String source(String token, String csv) throws Exception {
        mvc.perform(multipart("/api/data-sources/upload")
                .file(new MockMultipartFile("file", "q.csv", "text/csv", csv.getBytes()))
                .header("Authorization", token));
        String created = send("/api/data-sources/files", token, """
                {"name":"q","settings":{"fileName":"q.csv","format":"CSV","idColumn":"id"}}
                """);
        return JsonPath.read(created, "$.id");
    }

    private String token() throws Exception {
        String slug = "u-" + UUID.randomUUID().toString().substring(0, 8);
        send("/api/auth/register", null, """
                {"tenantName":"Test","slug":"%s","email":"a@test.com","password":"password123"}
                """.formatted(slug));
        String login = send("/api/auth/login", null, """
                {"slug":"%s","email":"a@test.com","password":"password123"}
                """.formatted(slug));
        return "Bearer " + JsonPath.<String>read(login, "$.token");
    }

    private String send(String url, String token, String body) throws Exception {
        var request = post(url).contentType(MediaType.APPLICATION_JSON).content(body);
        if (token != null) {
            request.header("Authorization", token);
        }
        return mvc.perform(request).andReturn().getResponse().getContentAsString();
    }
}