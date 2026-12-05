package com.dinedash.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class AuthFlowTests {

    @Autowired
    MockMvc mvc;

    void register(String email) throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Asha\",\"email\":\"" + email + "\",\"password\":\"secret123\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("STUDENT"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    String login(String email, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(body, "$.accessToken");
    }

    @Test
    void studentRegistersLogsInAndSeesProfile() throws Exception {
        register("Asha@College.edu");
        String token = login("asha@college.edu", "secret123");
        mvc.perform(get("/api/auth/me").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("asha@college.edu"))
                .andExpect(jsonPath("$.role").value("STUDENT"));
    }

    @Test
    void duplicateEmailIsRejected() throws Exception {
        register("dup@college.edu");
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"X\",\"email\":\"DUP@college.edu\",\"password\":\"secret123\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void shortPasswordAndBadEmailAreRejected() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"X\",\"email\":\"not-an-email\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("Enter a valid email address"),
                        org.hamcrest.Matchers.containsString("Password must be 8 to 72 characters"))));
    }

    @Test
    void builtInValidationMessagesNameTheField() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"\",\"password\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("email must not be blank."));
    }

    @Test
    void wrongPasswordAndUnknownEmailGiveSame401() throws Exception {
        register("bob@college.edu");
        for (String email : new String[] {"bob@college.edu", "nobody@college.edu"}) {
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\",\"password\":\"wrongpass\"}"))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void protectedEndpointsNeedAValidToken() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void studentCannotUseAdminEndpoints() throws Exception {
        register("eve@college.edu");
        String token = login("eve@college.edu", "secret123");
        mvc.perform(get("/api/admin/users").header("Authorization", token)).andExpect(status().isForbidden());
    }

    @Test
    void adminCreatesStaffWithRules() throws Exception {
        String admin = login("admin@dinedash.test", "admin-test-pass");

        mvc.perform(post("/api/admin/users").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Ravi\",\"email\":\"ravi@canteen.in\",\"password\":\"counter123\",\"role\":\"COUNTER_STAFF\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/admin/users").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Ravi\",\"email\":\"ravi@canteen.in\",\"password\":\"counter123\",\"role\":\"COUNTER_STAFF\",\"counterId\":999}"))
                .andExpect(status().isConflict());

        mvc.perform(post("/api/admin/users").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Meena\",\"email\":\"meena@canteen.in\",\"password\":\"billing123\",\"role\":\"BILLING_STAFF\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("BILLING_STAFF"));

        String billing = login("meena@canteen.in", "billing123");
        mvc.perform(get("/api/auth/me").header("Authorization", billing))
                .andExpect(jsonPath("$.role").value("BILLING_STAFF"));
    }
}
