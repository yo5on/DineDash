package com.dinedash.slot;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dinedash.TestAuth;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestAuth.class)
class SlotApiTests {

    @Autowired
    MockMvc mvc;

    @Autowired
    TestAuth auth;

    static final OffsetDateTime NOON_TOMORROW =
            OffsetDateTime.now(ZoneOffset.UTC).plusDays(1).truncatedTo(ChronoUnit.DAYS).plusHours(12);

    ResultActions generate(String token, long counterId, OffsetDateTime from, OffsetDateTime to, int minutes, int capacity)
            throws Exception {
        return mvc.perform(post("/api/admin/counters/" + counterId + "/slots").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"startsAt\":\"" + from + "\",\"endsAt\":\"" + to + "\",\"slotMinutes\":" + minutes
                        + ",\"capacity\":" + capacity + "}"));
    }

    @Test
    void adminGeneratesSlotsAndStudentsSeeRemainingPlaces() throws Exception {
        String admin = auth.admin();
        long counter = auth.createCounter(admin, "Slots " + System.nanoTime());

        generate(admin, counter, NOON_TOMORROW, NOON_TOMORROW.plusHours(1), 15, 20)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[3].remaining").value(20));

        String student = auth.student("slots-" + System.nanoTime() + "@college.edu");
        mvc.perform(get("/api/counters/" + counter + "/slots").header("Authorization", student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].capacity").value(20))
                .andExpect(jsonPath("$[0].booked").value(0));
    }

    @Test
    void pastSlotsAreHiddenAndOverlapsRejected() throws Exception {
        String admin = auth.admin();
        long counter = auth.createCounter(admin, "Slots past " + System.nanoTime());
        OffsetDateTime anHourAgo = OffsetDateTime.now(ZoneOffset.UTC).minusHours(1).truncatedTo(ChronoUnit.MINUTES);
        generate(admin, counter, anHourAgo, anHourAgo.plusMinutes(30), 15, 5).andExpect(status().isCreated());
        mvc.perform(get("/api/counters/" + counter + "/slots").header("Authorization", admin))
                .andExpect(jsonPath("$.length()").value(0));

        generate(admin, counter, NOON_TOMORROW, NOON_TOMORROW.plusMinutes(30), 15, 5).andExpect(status().isCreated());
        generate(admin, counter, NOON_TOMORROW, NOON_TOMORROW.plusMinutes(15), 15, 5).andExpect(status().isConflict());
    }

    @Test
    void invalidRequestsAreRejected() throws Exception {
        String admin = auth.admin();
        long counter = auth.createCounter(admin, "Slots bad " + System.nanoTime());
        generate(admin, counter, NOON_TOMORROW, NOON_TOMORROW.minusHours(1), 15, 5).andExpect(status().isBadRequest());
        generate(admin, counter, NOON_TOMORROW, NOON_TOMORROW.plusMinutes(10), 15, 5).andExpect(status().isBadRequest());
        generate(admin, counter, NOON_TOMORROW, NOON_TOMORROW.plusHours(1), 15, 0).andExpect(status().isBadRequest());
        generate(admin, counter, NOON_TOMORROW, NOON_TOMORROW.plusDays(2), 5, 5).andExpect(status().isBadRequest());
        generate(admin, 999999, NOON_TOMORROW, NOON_TOMORROW.plusHours(1), 15, 5).andExpect(status().isNotFound());

        String student = auth.student("slots-hack-" + System.nanoTime() + "@college.edu");
        generate(student, counter, NOON_TOMORROW, NOON_TOMORROW.plusHours(1), 15, 5).andExpect(status().isForbidden());
    }
}
