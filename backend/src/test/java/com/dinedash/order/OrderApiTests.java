package com.dinedash.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dinedash.TestAuth;
import com.jayway.jsonpath.JsonPath;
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
class OrderApiTests {

    @Autowired
    MockMvc mvc;

    @Autowired
    TestAuth auth;

    String admin;
    long counterA;
    long counterB;
    long dosa;   // 45.00 at counter A
    long tea;    // 12.50 at counter B
    long soldOut;

    @BeforeEach
    void menu() throws Exception {
        admin = auth.admin();
        String suffix = Long.toString(System.nanoTime());
        counterA = auth.createCounter(admin, "South Indian " + suffix);
        counterB = auth.createCounter(admin, "Beverages " + suffix);
        dosa = auth.createItem(admin, counterA, "Masala Dosa", "45.00");
        tea = auth.createItem(admin, counterB, "Tea", "12.50");
        soldOut = auth.createItem(admin, counterB, "Cold Coffee", "40.00");
        mvc.perform(put("/api/admin/menu-items/" + soldOut).header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"counterId\":" + counterB + ",\"name\":\"Cold Coffee\",\"price\":40.00,\"available\":false}"))
                .andExpect(status().isOk());
    }

    ResultActions order(String token, String items) throws Exception {
        return mvc.perform(post("/api/orders").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"items\":[" + items + "]}"));
    }

    ResultActions pay(String token, long orderId) throws Exception {
        return mvc.perform(post("/api/orders/" + orderId + "/payment").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"method\":\"CASH\"}"));
    }

    String item(long id, int qty) {
        return "{\"menuItemId\":" + id + ",\"quantity\":" + qty + "}";
    }

    @Test
    void studentOrdersOnlineAcrossCountersWithServerSideTotal() throws Exception {
        String student = auth.student("order-online@college.edu");
        String body = order(student, item(dosa, 1) + "," + item(tea, 2) + "," + item(dosa, 1))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.channel").value("ONLINE"))
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.totalAmount").value(115.00))   // 2 x 45 + 2 x 12.50
                .andExpect(jsonPath("$.items.length()").value(2))     // duplicate dosa lines merged
                .andExpect(jsonPath("$.token").doesNotExist())
                .andReturn().getResponse().getContentAsString();

        mvc.perform(get("/api/orders/mine").header("Authorization", student))
                .andExpect(jsonPath("$[0].id").value(TestAuth.id(body)));
    }

    @Test
    void demoPaymentIsRefusedWhileTheServerSwitchIsOff() throws Exception {
        String student = auth.student("demo-off-" + System.nanoTime() + "@college.edu");
        String billing = auth.staff(admin, "demo-billing-" + System.nanoTime() + "@canteen.in", "BILLING_STAFF");
        long orderId = TestAuth.id(order(student, item(tea, 1))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        mvc.perform(post("/api/orders/" + orderId + "/demo-pay").header("Authorization", student))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/orders/" + orderId + "/payment").header("Authorization", billing)
                .contentType(MediaType.APPLICATION_JSON).content("{\"method\":\"SIMULATED\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void billingStaffTakesWalkInOrderAndPaymentIssuesToken() throws Exception {
        String billing = auth.staff(admin, "billing-" + System.nanoTime() + "@canteen.in", "BILLING_STAFF");
        long orderId = TestAuth.id(order(billing, item(tea, 3))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.channel").value("WALK_IN"))
                .andExpect(jsonPath("$.studentId").doesNotExist())
                .andReturn().getResponse().getContentAsString());

        String paid = pay(billing, orderId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.paidAt").exists())
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<String>read(paid, "$.token")).matches("[A-HJ-KM-NP-Z2-9]{6}");

        pay(billing, orderId).andExpect(status().isConflict());
        mvc.perform(post("/api/orders/" + orderId + "/cancel").header("Authorization", billing))
                .andExpect(status().isConflict());
    }

    @Test
    void paymentDispatchesOneQueuedTicketPerCounter() throws Exception {
        String billing = auth.staff(admin, "dispatch-" + System.nanoTime() + "@canteen.in", "BILLING_STAFF");
        long orderId = TestAuth.id(order(billing, item(dosa, 1) + "," + item(tea, 2))
                .andExpect(jsonPath("$.tickets.length()").value(0))   // nothing reaches counters before payment
                .andReturn().getResponse().getContentAsString());

        String paid = pay(billing, orderId)
                .andExpect(jsonPath("$.tickets.length()").value(2))
                .andExpect(jsonPath("$.tickets[0].status").value("QUEUED"))
                .andExpect(jsonPath("$.tickets[1].status").value("QUEUED"))
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<java.util.List<Integer>>read(paid, "$.tickets[*].counterId"))
                .containsExactlyInAnyOrder((int) counterA, (int) counterB);
    }

    @Test
    void studentsCannotPayOrSeeOthersOrders() throws Exception {
        String asha = auth.student("order-asha@college.edu");
        String ravi = auth.student("order-ravi@college.edu");
        long orderId = TestAuth.id(order(asha, item(dosa, 1)).andReturn().getResponse().getContentAsString());

        pay(asha, orderId).andExpect(status().isForbidden());
        mvc.perform(get("/api/orders/" + orderId).header("Authorization", ravi)).andExpect(status().isNotFound());
        mvc.perform(post("/api/orders/" + orderId + "/cancel").header("Authorization", ravi)).andExpect(status().isNotFound());

        mvc.perform(post("/api/orders/" + orderId + "/cancel").header("Authorization", asha))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        pay(admin, orderId).andExpect(status().isConflict());
    }

    @Test
    void pendingQueueIsStaffOnly() throws Exception {
        String student = auth.student("order-queue@college.edu");
        long orderId = TestAuth.id(order(student, item(dosa, 1)).andReturn().getResponse().getContentAsString());
        mvc.perform(get("/api/orders").header("Authorization", student)).andExpect(status().isForbidden());
        String queue = mvc.perform(get("/api/orders?status=PENDING_PAYMENT").header("Authorization", admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<java.util.List<Integer>>read(queue, "$[*].id")).contains((int) orderId);
    }

    @Test
    void invalidOrdersAreRejected() throws Exception {
        String student = auth.student("order-invalid@college.edu");
        order(student, "").andExpect(status().isBadRequest());
        order(student, item(dosa, 0)).andExpect(status().isBadRequest());
        order(student, item(dosa, 15) + "," + item(dosa, 15)).andExpect(status().isBadRequest());
        order(student, item(999999, 1)).andExpect(status().isBadRequest());
        order(student, item(soldOut, 1)).andExpect(status().isConflict());
        order(admin, item(dosa, 1)).andExpect(status().isForbidden());
    }

    @Test
    void priceChangesDoNotAlterExistingOrders() throws Exception {
        String student = auth.student("order-price@college.edu");
        long orderId = TestAuth.id(order(student, item(dosa, 2)).andReturn().getResponse().getContentAsString());
        mvc.perform(put("/api/admin/menu-items/" + dosa).header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"counterId\":" + counterA + ",\"name\":\"Masala Dosa\",\"price\":60.00}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/orders/" + orderId).header("Authorization", student))
                .andExpect(jsonPath("$.totalAmount").value(90.00))
                .andExpect(jsonPath("$.items[0].unitPrice").value(45.00));
    }
}
