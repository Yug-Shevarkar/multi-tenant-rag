package com.yug.rag;

import com.jayway.jsonpath.JsonPath;
import com.yug.rag.tenant.TenantContext;
import com.yug.rag.tenant.TenantDb;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class IngestionFlowTest {

    @Autowired MockMvc mvc;
    @Autowired TenantDb db;

    @Test
    void csvAndFixedWidthAreMaskedChunkedAndNotRepeated() throws Exception {
        String token = token();

        upload(token, "policies.csv", "id,content\n1,Mail hr@acme.com for refunds\n2,Leave is 18 days\n");
        String csv = create(token, "/api/data-sources/files", """
                {"name":"policies","settings":{"fileName":"policies.csv","format":"CSV","idColumn":"id"}}
                """);
        run(token, csv, 2, 0);
        run(token, csv, 0, 2);

        upload(token, "staff.txt", "E001Asha      \nE002Ravi      \n");
        String fixed = create(token, "/api/data-sources/files", """
                {"name":"staff","settings":{"fileName":"staff.txt","format":"FIXED","idColumn":"code",
                 "columns":[{"name":"code","start":1,"length":4},{"name":"name","start":5,"length":10}]}}
                """);
        run(token, fixed, 2, 0);

        String me = mvc.perform(get("/api/me").header("Authorization", token))
                .andReturn().getResponse().getContentAsString();
        TenantContext.set(UUID.fromString(JsonPath.read(me, "$.tenantId")));
        List<String> contents = db.execute((jdbc, tenant) ->
                jdbc.sql("SELECT content FROM chunks").query(String.class).list());
        TenantContext.clear();

        assertEquals(4, contents.size());
        assertTrue(contents.stream().anyMatch(c -> c.contains("[EMAIL]")));
        assertTrue(contents.stream().noneMatch(c -> c.contains("hr@acme.com")));
    }

    @Test
    void jdbcSourceIngestsAndJobIsPrivate() throws Exception {
        String owner = token();
        String source = create(owner, "/api/data-sources", """
                {"name":"tickets","settings":{"url":"jdbc:postgresql://localhost:15434/legacy",
                 "username":"legacy_reader","password":"reader123",
                 "query":"SELECT id, subject, resolution, updated_at FROM tickets",
                 "idColumn":"id","updatedAtColumn":"updated_at"}}
                """);
        String jobId = run(owner, source, 3, 0);

        mvc.perform(get("/api/jobs/" + jobId).header("Authorization", token()))
                .andExpect(status().isNotFound());
    }

    private void upload(String token, String name, String content) throws Exception {
        mvc.perform(multipart("/api/data-sources/upload")
                        .file(new MockMultipartFile("file", name, "text/plain", content.getBytes()))
                        .header("Authorization", token))
                .andExpect(status().isCreated());
    }

    private String create(String token, String url, String body) throws Exception {
        String response = mvc.perform(post(url).header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.id");
    }

    private String run(String token, String sourceId, int processed, int skipped) throws Exception {
        String started = mvc.perform(post("/api/data-sources/" + sourceId + "/ingest")
                        .header("Authorization", token))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        String jobId = JsonPath.read(started, "$.jobId");

        String job = "";
        for (int attempt = 0; attempt < 100; attempt++) {
            job = mvc.perform(get("/api/jobs/" + jobId).header("Authorization", token))
                    .andReturn().getResponse().getContentAsString();
            if (!"RUNNING".equals(JsonPath.<String>read(job, "$.status"))) {
                break;
            }
            Thread.sleep(100);
        }
        assertEquals("COMPLETED", JsonPath.<String>read(job, "$.status"));
        assertEquals(processed, JsonPath.<Integer>read(job, "$.processed"));
        assertEquals(skipped, JsonPath.<Integer>read(job, "$.skipped"));
        return jobId;
    }

    private String token() throws Exception {
        String slug = "g-" + UUID.randomUUID().toString().substring(0, 8);
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tenantName":"Test","slug":"%s","email":"a@test.com","password":"password123"}
                                """.formatted(slug)))
                .andExpect(status().isCreated());
        String login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"slug":"%s","email":"a@test.com","password":"password123"}
                                """.formatted(slug)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.<String>read(login, "$.token");
    }
}