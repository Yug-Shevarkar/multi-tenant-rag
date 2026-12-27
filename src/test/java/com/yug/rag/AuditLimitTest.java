package com.yug.rag;

import com.jayway.jsonpath.JsonPath;
import com.yug.rag.tenant.TenantContext;
import com.yug.rag.tenant.TenantDb;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest(properties = "app.rate-limit.per-minute=2")
@AutoConfigureMockMvc
class AuditLimitTest {

    @Autowired MockMvc mvc;
    @Autowired TenantDb db;
    @MockitoBean ChatModel chat;

    @Test
    void thirdQuestionIsLimitedAndAuditStaysPrivate() throws Exception {
        // avoid crossing a minute boundary in the middle of the test
        long left = 60_000 - System.currentTimeMillis() % 60_000;
        if (left < 15_000) {
            Thread.sleep(left);
        }
        String a = token();
        assertEquals(200, ask(a));
        assertEquals(200, ask(a));
        assertEquals(429, ask(a));

        assertEquals(2, auditCount(a));
        assertEquals(0, auditCount(token()));
    }

    @Test
    void appCannotDeleteAuditRows() throws Exception {
        String me = mvc.perform(get("/api/me").header("Authorization", token()))
                .andReturn().getResponse().getContentAsString();
        TenantContext.set(UUID.fromString(JsonPath.read(me, "$.tenantId")));
        try {
            assertThrows(DataAccessException.class, () -> db.execute((jdbc, tenant) ->
                    jdbc.sql("DELETE FROM query_audit").update()));
        } finally {
            TenantContext.clear();
        }
    }

    private int ask(String token) throws Exception {
        return mvc.perform(post("/api/ask").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"What is the refund policy?\"}"))
                .andReturn().getResponse().getStatus();
    }

    private int auditCount(String token) throws Exception {
        String log = mvc.perform(get("/api/audit").header("Authorization", token))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(log, "$.length()");
    }

    private String token() throws Exception {
        String slug = "q-" + UUID.randomUUID().toString().substring(0, 8);
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"tenantName":"Test","slug":"%s","email":"a@test.com","password":"password123"}
                        """.formatted(slug)));
        String login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"slug":"%s","email":"a@test.com","password":"password123"}
                                """.formatted(slug)))
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.<String>read(login, "$.token");
    }
}