package com.dinedash.slot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dinedash.TestAuth;
import com.jayway.jsonpath.JsonPath;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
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
class SlotBookingTests {

    static final OffsetDateTime NOON = SlotApiTests.NOON_TOMORROW;

    @Autowired
    MockMvc mvc;

    @Autowired
    TestAuth auth;

    String admin;
    long counterA;
    long counterB;
    long noSlotCounter;
    long dosa;   // counter A
    long tea;    // counter B
    long juice;  // counter without slots

    @BeforeEach
    void setUp() throws Exception {
        String n = Long.toString(System.nanoTime());
        admin = auth.admin();
        counterA = auth.createCounter(admin, "Slot tiffin " + n);
        counterB = auth.createCounter(admin, "Slot drinks " + n);
        noSlotCounter = auth.createCounter(admin, "Slot juice " + n);
        dosa = auth.createItem(admin, counterA, "Dosa", "40.00");
        tea = auth.createItem(admin, counterB, "Tea", "15.00");
        juice = auth.createItem(admin, noSlotCounter, "Juice", "30.00");
        for (long counter : new long[] {counterA, counterB}) {   // 12:00 and 12:15 tomorrow, 2 orders each
            mvc.perform(post("/api/admin/counters/" + counter + "/slots").header("Authorization", admin)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"startsAt\":\"" + NOON + "\",\"endsAt\":\"" + NOON.plusMinutes(30)
                                    + "\",\"slotMinutes\":15,\"capacity\":2}"))
                    .andExpect(status().isCreated());
        }
    }

    String student() throws Exception {
        return auth.student("slot-" + System.nanoTime() + "@college.edu");
    }

    ResultActions order(String token, OffsetDateTime pickupTime, long... itemIds) throws Exception {
        StringBuilder items = new StringBuilder();
        for (long id : itemIds) {
            items.append(items.isEmpty() ? "" : ",").append("{\"menuItemId\":").append(id).append(",\"quantity\":1}");
        }
        String pickup = pickupTime == null ? "" : ",\"pickupTime\":\"" + pickupTime + "\"";
        return mvc.perform(post("/api/orders").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"items\":[" + items + "]" + pickup + "}"));
    }

    /** Remaining places in the first (12:00) slot of a counter. */
    int remainingAtNoon(long counterId) throws Exception {
        String body = mvc.perform(get("/api/counters/" + counterId + "/slots").header("Authorization", admin))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$[0].remaining");
    }

    @Test
    void onlineOrderReservesAPlaceAtEveryCounterInIt() throws Exception {
        order(student(), NOON, dosa, tea)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.pickupTime").exists());
        assertThat(remainingAtNoon(counterA)).isEqualTo(1);
        assertThat(remainingAtNoon(counterB)).isEqualTo(1);
    }

    @Test
    void fullSlotIsRefused() throws Exception {
        order(student(), NOON, dosa).andExpect(status().isCreated());
        order(student(), NOON, dosa).andExpect(status().isCreated());
        order(student(), NOON, dosa).andExpect(status().isConflict());
        assertThat(remainingAtNoon(counterA)).isZero();
        order(student(), NOON.plusMinutes(15), dosa).andExpect(status().isCreated());   // next slot still open
    }

    @Test
    void bookingIsAllOrNothingAcrossCounters() throws Exception {
        order(student(), NOON, dosa, juice).andExpect(status().isBadRequest());   // juice counter has no slots
        assertThat(remainingAtNoon(counterA)).isEqualTo(2);                       // dosa place was rolled back

        order(student(), NOON, tea).andExpect(status().isCreated());
        order(student(), NOON, tea).andExpect(status().isCreated());              // drinks now full
        order(student(), NOON, dosa, tea).andExpect(status().isConflict());
        assertThat(remainingAtNoon(counterA)).isEqualTo(2);
    }

    @Test
    void cancellingGivesThePlaceBack() throws Exception {
        String student = student();
        long orderId = TestAuth.id(order(student, NOON, dosa).andReturn().getResponse().getContentAsString());
        assertThat(remainingAtNoon(counterA)).isEqualTo(1);
        mvc.perform(post("/api/orders/" + orderId + "/cancel").header("Authorization", student)).andExpect(status().isOk());
        assertThat(remainingAtNoon(counterA)).isEqualTo(2);
    }

    @Test
    void paidTicketsCarryThePickupTimeToTheCounter() throws Exception {
        long orderId = TestAuth.id(order(student(), NOON, dosa).andReturn().getResponse().getContentAsString());
        String billing = auth.staff(admin, "slot-pos-" + System.nanoTime() + "@canteen.in", "BILLING_STAFF");
        mvc.perform(post("/api/orders/" + orderId + "/payment").header("Authorization", billing)
                .contentType(MediaType.APPLICATION_JSON).content("{\"method\":\"UPI\"}")).andExpect(status().isOk());
        String cook = auth.counterStaff(admin, "slot-cook-" + System.nanoTime() + "@canteen.in", counterA);
        mvc.perform(get("/api/counters/" + counterA + "/tickets").header("Authorization", cook))
                .andExpect(jsonPath("$[0].orderId").value(orderId))
                .andExpect(jsonPath("$[0].pickupTime").exists());
        assertThat(remainingAtNoon(counterA)).isEqualTo(1);   // paying keeps the reservation
    }

    @Test
    void invalidPickupTimesAreRejected() throws Exception {
        order(student(), NOON.plusMinutes(7), dosa).andExpect(status().isBadRequest());      // not a slot start
        order(student(), OffsetDateTime.now().minusHours(1), dosa).andExpect(status().isBadRequest());
        String billing = auth.staff(admin, "slot-pos2-" + System.nanoTime() + "@canteen.in", "BILLING_STAFF");
        order(billing, NOON, dosa).andExpect(status().isBadRequest());                       // walk-ins are immediate
        order(student(), null, dosa).andExpect(status().isCreated());                        // pickup time is optional
        assertThat(remainingAtNoon(counterA)).isEqualTo(2);
    }
}
