package com.yug.rag;

import com.jayway.jsonpath.JsonPath;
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

@SpringBootTest
@AutoConfigureMockMvc
class SearchFlowTest {

    @Autowired MockMvc mvc;

    @Test
    void searchFindsByMeaningAndKeywordOnlyInOwnTenant() throws Exception {
        String a = tenantWith("""
                id,content
                1,Refunds are allowed within 30 days of purchase
                2,Employees get 18 days of paid leave
                3,The office cafeteria opens at 9 am
                """);
        String b = tenantWith("""
                id,content
                1,Refunds are allowed within 90 days of purchase
                """);

        // no words in common with the answer, so this tests search by meaning
        assertTrue(search(a, "Can I return an item for reimbursement?").get(0).contains("30 days"));
        assertTrue(search(a, "cafeteria").get(0).contains("cafeteria"));

        List<String> fromB = search(b, "Can I return an item for reimbursement?");
        assertEquals(1, fromB.size());
        assertTrue(fromB.get(0).contains("90 days"));
    }

    private List<String> search(String token, String question) throws Exception {
        String response = mvc.perform(get("/api/search").param("q", question).header("Authorization", token))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$[*].content");
    }

    private String tenantWith(String csv) throws Exception {
        String slug = "s-" + UUID.randomUUID().toString().substring(0, 8);
        send("/api/auth/register", null, """
                {"tenantName":"Test","slug":"%s","email":"a@test.com","password":"password123"}
                """.formatted(slug));
        String login = send("/api/auth/login", null, """
                {"slug":"%s","email":"a@test.com","password":"password123"}
                """.formatted(slug));
        String token = "Bearer " + JsonPath.<String>read(login, "$.token");

        mvc.perform(multipart("/api/data-sources/upload")
                .file(new MockMultipartFile("file", "policies.csv", "text/csv", csv.getBytes()))
                .header("Authorization", token));
        String source = send("/api/data-sources/files", token, """
                {"name":"policies","settings":{"fileName":"policies.csv","format":"CSV","idColumn":"id"}}
                """);
        String started = send("/api/data-sources/" + JsonPath.<String>read(source, "$.id") + "/ingest", token, "");
        String jobId = JsonPath.read(started, "$.jobId");

        String status = "RUNNING";
        for (int attempt = 0; attempt < 600 && status.equals("RUNNING"); attempt++) {
            Thread.sleep(100);
            String job = mvc.perform(get("/api/jobs/" + jobId).header("Authorization", token))
                    .andReturn().getResponse().getContentAsString();
            status = JsonPath.read(job, "$.status");
        }
        assertEquals("COMPLETED", status);
        return token;
    }

    private String send(String url, String token, String body) throws Exception {
        var request = post(url).contentType(MediaType.APPLICATION_JSON).content(body);
        if (token != null) {
            request.header("Authorization", token);
        }
        return mvc.perform(request).andReturn().getResponse().getContentAsString();
    }
}