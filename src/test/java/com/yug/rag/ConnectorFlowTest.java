package com.yug.rag;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ConnectorFlowTest {

    private static final String BODY = """
            {"name":"tickets","settings":{"url":"jdbc:postgresql://localhost:%s/legacy",
             "username":"legacy_reader","password":"reader123",
             "query":"SELECT id, subject, resolution, updated_at FROM tickets",
             "idColumn":"id","updatedAtColumn":"updated_at"}}
            """;

    @Autowired
    MockMvc mvc;

    @Test
    void tenantReadsItsSourceAndOthersCannot() throws Exception {
        String owner = token();
        String other = token();

        String created = mvc.perform(post("/api/data-sources").header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY.formatted("15434")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(created, "$.id");

        mvc.perform(get("/api/data-sources/" + id + "/preview").header("Authorization", owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));

        mvc.perform(get("/api/data-sources/" + id + "/preview").header("Authorization", other))
                .andExpect(status().isNotFound());
    }

    @Test
    void addressOutsideTheAllowListIsRejected() throws Exception {
        mvc.perform(post("/api/data-sources").header("Authorization", token())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY.formatted("5433")))
                .andExpect(status().isBadRequest());
    }

    private String token() throws Exception {
        String slug = "c-" + UUID.randomUUID().toString().substring(0, 8);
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