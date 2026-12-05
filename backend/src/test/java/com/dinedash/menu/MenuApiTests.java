package com.dinedash.menu;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dinedash.TestAuth;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestAuth.class)
class MenuApiTests {

    @Autowired
    MockMvc mvc;

    @Autowired
    TestAuth auth;

    @Test
    void adminBuildsMenuAndStudentsSeeOnlyOrderableItems() throws Exception {
        String admin = auth.admin();
        long counterId = auth.createCounter(admin, "Menu Test Counter");
        long dosaId = auth.createItem(admin, counterId, "Menu Test Dosa", "45.00");
        long vadaId = auth.createItem(admin, counterId, "Menu Test Vada", "20.50");

        mvc.perform(put("/api/admin/menu-items/" + vadaId).header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"counterId\":" + counterId + ",\"name\":\"Menu Test Vada\",\"price\":22.00,\"available\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price").value(22.00))
                .andExpect(jsonPath("$.available").value(false));

        String student = auth.student("menu-student@college.edu");
        String menu = mvc.perform(get("/api/menu").header("Authorization", student))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(JsonPath.<java.util.List<Integer>>read(menu, "$[*].id"))
                .contains((int) dosaId)
                .doesNotContain((int) vadaId);
    }

    @Test
    void menuNeedsLoginAndEditingNeedsAdmin() throws Exception {
        mvc.perform(get("/api/menu")).andExpect(status().isUnauthorized());
        String student = auth.student("menu-intruder@college.edu");
        mvc.perform(post("/api/admin/counters").header("Authorization", student)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Hack\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidItemsAreRejected() throws Exception {
        String admin = auth.admin();
        long counterId = auth.createCounter(admin, "Menu Validation Counter");
        mvc.perform(post("/api/admin/menu-items").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"counterId\":" + counterId + ",\"name\":\"Bad\",\"price\":-5}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/menu-items").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"counterId\":99999,\"name\":\"Ghost\",\"price\":5}"))
                .andExpect(status().isBadRequest());
    }
}
