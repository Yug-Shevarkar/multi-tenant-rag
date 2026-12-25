package com.yug.rag;

import com.jayway.jsonpath.JsonPath;
import com.yug.rag.document.ChunkRepository;
import com.yug.rag.document.DocumentRepository;
import com.yug.rag.tenant.TenantContext;
import com.yug.rag.tenant.TenantDb;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class TenantIsolationTest {

    @Autowired MockMvc mvc;
    @Autowired DocumentRepository documents;
    @Autowired ChunkRepository chunks;
    @Autowired TenantDb db;
    @Autowired JdbcClient jdbc;

    String tokenB;
    UUID tenantA;
    UUID tenantB;
    UUID documentA;

    @BeforeEach
    void seed() throws Exception {
        tenantA = tenantOf(token());
        tokenB = token();
        tenantB = tenantOf(tokenB);

        TenantContext.set(tenantA);
        UUID source = UUID.randomUUID();
        jdbc.sql("INSERT INTO data_sources (id, tenant_id, name, type, config) VALUES (:id, :tenant, 't', 'JDBC', 'x')")
                .param("id", source).param("tenant", tenantA).update();
        documentA = documents.insert(source, "ticket-1", "hash");
        chunks.insert(documentA, 0, "Tenant A secret");
        TenantContext.clear();
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    void ownerCanReadButOtherTenantCannot() {
        TenantContext.set(tenantA);
        assertEquals(1, chunks.findContent(documentA).size());

        TenantContext.set(tenantB);
        assertTrue(documents.findAll().isEmpty());
        assertTrue(documents.findById(documentA).isEmpty());
        assertTrue(chunks.findContent(documentA).isEmpty());
    }

    @Test
    void databaseHidesRowsEvenWithoutATenantFilter() {
        TenantContext.set(tenantB);
        int visible = db.execute((client, tenant) ->
                client.sql("SELECT count(*) FROM chunks").query(Integer.class).single());
        assertEquals(0, visible);
    }

    @Test
    void otherTenantCannotWriteOrDelete() {
        TenantContext.set(tenantB);
        assertThrows(DataAccessException.class, () -> chunks.insert(documentA, 1, "injected"));
        assertThrows(DataAccessException.class, () -> db.execute((client, tenant) ->
                client.sql("UPDATE documents SET tenant_id = :a").param("a", tenantA).update()
                        + client.sql("INSERT INTO chunks (id, tenant_id, document_id, chunk_index, content) "
                                + "VALUES (gen_random_uuid(), :a, :d, 1, 'x')")
                        .param("a", tenantA).param("d", documentA).update()));
        int deleted = db.execute((client, tenant) -> client.sql("DELETE FROM chunks").update());
        assertEquals(0, deleted);
    }

    @Test
    void nothingWorksWithoutATenant() {
        assertThrows(DataAccessException.class, () -> documents.findAll());
        assertEquals(0, jdbc.sql("SELECT count(*) FROM documents").query(Integer.class).single());
    }

    @Test
    void appRoleCannotBypassSecurity() {
        boolean bypass = jdbc.sql("SELECT rolsuper OR rolbypassrls FROM pg_roles WHERE rolname = current_user")
                .query(Boolean.class).single();
        assertFalse(bypass);
    }

    @Test
    void craftedRequestCannotReachAnotherTenant() throws Exception {
        mvc.perform(get("/api/documents/" + documentA + "?tenantId=" + tenantA)
                        .header("Authorization", tokenB)
                        .header("X-Tenant-ID", tenantA.toString()))
                .andExpect(status().isNotFound());
    }

    private UUID tenantOf(String token) throws Exception {
        String me = mvc.perform(get("/api/me").header("Authorization", token))
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(me, "$.tenantId"));
    }

    private String token() throws Exception {
        String slug = "i-" + UUID.randomUUID().toString().substring(0, 8);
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