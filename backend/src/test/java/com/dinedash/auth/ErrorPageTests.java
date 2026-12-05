package com.dinedash.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/** Real server, not MockMvc: MockMvc never forwards to /error, which is where the 401 masking happened. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ErrorPageTests {

    @LocalServerPort
    int port;

    HttpResponse<String> register(String json) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/register"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void invalidSignupReturns400Not401() throws Exception {
        HttpResponse<String> response = register("{\"fullName\":\"X\",\"email\":\"not-an-email\",\"password\":\"short\"}");
        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("Password must be 8 to 72 characters");
    }

    @Test
    void duplicateSignupReturns409WithMessage() throws Exception {
        String json = "{\"fullName\":\"Asha\",\"email\":\"errpage@college.edu\",\"password\":\"secret123\"}";
        assertThat(register(json).statusCode()).isEqualTo(201);
        HttpResponse<String> again = register(json);
        assertThat(again.statusCode()).isEqualTo(409);
        assertThat(again.body()).contains("Email is already registered");
    }
}
