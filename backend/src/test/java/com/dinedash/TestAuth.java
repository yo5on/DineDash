package com.dinedash;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** Shared HTTP helpers for API tests: logins and menu setup. Emails must be unique per test (shared H2 database). */
@TestComponent
public class TestAuth {

    private final MockMvc mvc;

    public TestAuth(MockMvc mvc) {
        this.mvc = mvc;
    }

    public String login(String email, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(body, "$.accessToken");
    }

    public String admin() throws Exception {
        return login("admin@dinedash.test", "admin-test-pass");
    }

    public String student(String email) throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Student\",\"email\":\"" + email + "\",\"password\":\"secret123\"}"))
                .andExpect(status().isCreated());
        return login(email, "secret123");
    }

    public String staff(String admin, String email, String role) throws Exception {
        mvc.perform(post("/api/admin/users").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Staff\",\"email\":\"" + email + "\",\"password\":\"staff1234\",\"role\":\"" + role + "\"}"))
                .andExpect(status().isCreated());
        return login(email, "staff1234");
    }

    public String counterStaff(String admin, String email, long counterId) throws Exception {
        mvc.perform(post("/api/admin/users").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Cook\",\"email\":\"" + email + "\",\"password\":\"staff1234\","
                                + "\"role\":\"COUNTER_STAFF\",\"counterId\":" + counterId + "}"))
                .andExpect(status().isCreated());
        return login(email, "staff1234");
    }

    public long createCounter(String admin, String name) throws Exception {
        return id(mvc.perform(post("/api/admin/counters").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
    }

    public long createItem(String admin, long counterId, String name, String price) throws Exception {
        return id(mvc.perform(post("/api/admin/menu-items").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"counterId\":" + counterId + ",\"name\":\"" + name + "\",\"price\":" + price + "}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
    }

    public static long id(String json) {
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }
}
