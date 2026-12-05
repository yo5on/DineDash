package com.dinedash.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dinedash.TestAuth;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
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
class TicketApiTests {

    @Autowired
    MockMvc mvc;

    @Autowired
    TestAuth auth;

    String admin;
    String billing;
    String student;
    String cookA;    // counter staff at counter A
    String cookB;    // counter staff at counter B
    long counterA;
    long counterB;
    long dosa;       // counter A
    long tea;        // counter B

    @BeforeEach
    void setUp() throws Exception {
        String n = Long.toString(System.nanoTime());
        admin = auth.admin();
        counterA = auth.createCounter(admin, "Tiffin " + n);
        counterB = auth.createCounter(admin, "Drinks " + n);
        dosa = auth.createItem(admin, counterA, "Plain Dosa", "40.00");
        tea = auth.createItem(admin, counterB, "Masala Tea", "15.00");
        billing = auth.staff(admin, "pos-" + n + "@canteen.in", "BILLING_STAFF");
        student = auth.student("ticket-" + n + "@college.edu");
        cookA = auth.counterStaff(admin, "cook-a-" + n + "@canteen.in", counterA);
        cookB = auth.counterStaff(admin, "cook-b-" + n + "@canteen.in", counterB);
    }

    /** Student orders 2 dosa + 1 tea; billing records payment. Returns the paid order JSON. */
    String paidOrder() throws Exception {
        String created = mvc.perform(post("/api/orders").header("Authorization", student).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"menuItemId\":" + dosa + ",\"quantity\":2},{\"menuItemId\":" + tea + ",\"quantity\":1}]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return mvc.perform(post("/api/orders/" + TestAuth.id(created) + "/payment").header("Authorization", billing)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"method\":\"UPI\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    long ticketAt(String order, long counterId) {
        List<Number> ids = JsonPath.read(order, "$.tickets[?(@.counterId == " + counterId + ")].id");
        return ids.getFirst().longValue();
    }

    ResultActions advance(String token, long ticketId, String status) throws Exception {
        return mvc.perform(post("/api/tickets/" + ticketId + "/status").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"" + status + "\"}"));
    }

    ResultActions orderStatus(long orderId, String expected) throws Exception {
        return mvc.perform(get("/api/orders/" + orderId).header("Authorization", student))
                .andExpect(jsonPath("$.status").value(expected));
    }

    @Test
    void eachCounterSeesOnlyItsPartOfThePaidOrder() throws Exception {
        String order = paidOrder();
        String token = JsonPath.read(order, "$.token");

        mvc.perform(get("/api/counters/" + counterA + "/tickets").header("Authorization", cookA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].token").value(token))
                .andExpect(jsonPath("$[0].status").value("QUEUED"))
                .andExpect(jsonPath("$[0].items.length()").value(1))
                .andExpect(jsonPath("$[0].items[0].name").value("Plain Dosa"))
                .andExpect(jsonPath("$[0].items[0].quantity").value(2));

        mvc.perform(get("/api/counters/" + counterB + "/tickets").header("Authorization", cookB))
                .andExpect(jsonPath("$[0].items[0].name").value("Masala Tea"));
    }

    @Test
    void orderBecomesReadyOnlyWhenEveryCounterIsReady() throws Exception {
        String order = paidOrder();
        long orderId = TestAuth.id(order);
        long ticketA = ticketAt(order, counterA);
        long ticketB = ticketAt(order, counterB);

        advance(cookA, ticketA, "PREPARING").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PREPARING"));
        orderStatus(orderId, "PREPARING");

        advance(cookA, ticketA, "READY").andExpect(status().isOk());
        orderStatus(orderId, "PREPARING")
                .andExpect(jsonPath("$.tickets[?(@.counterId == " + counterA + ")].status").value("READY"));

        advance(cookB, ticketB, "PREPARING").andExpect(status().isOk());
        advance(cookB, ticketB, "READY").andExpect(status().isOk());
        orderStatus(orderId, "READY");

        // READY tickets stay on the counter screen until collected
        mvc.perform(get("/api/counters/" + counterA + "/tickets").header("Authorization", cookA))
                .andExpect(jsonPath("$[0].status").value("READY"));
    }

    @Test
    void ticketsMoveOneStepAtATime() throws Exception {
        long ticketA = ticketAt(paidOrder(), counterA);
        advance(cookA, ticketA, "READY").andExpect(status().isConflict());      // QUEUED cannot jump to READY
        advance(cookA, ticketA, "COLLECTED").andExpect(status().isBadRequest()); // collection is a separate step
        advance(cookA, ticketA, "PREPARING").andExpect(status().isOk());
        advance(cookA, ticketA, "PREPARING").andExpect(status().isConflict());  // double tap
    }

    @Test
    void staffCanOnlyWorkTheirOwnCounter() throws Exception {
        String order = paidOrder();
        long ticketB = ticketAt(order, counterB);

        mvc.perform(get("/api/counters/" + counterB + "/tickets").header("Authorization", cookA)).andExpect(status().isForbidden());
        advance(cookA, ticketB, "PREPARING").andExpect(status().isForbidden());
        advance(student, ticketB, "PREPARING").andExpect(status().isForbidden());
        advance(billing, ticketB, "PREPARING").andExpect(status().isForbidden());
        advance(admin, ticketB, "PREPARING").andExpect(status().isOk());
        advance(cookA, 999999, "PREPARING").andExpect(status().isNotFound());
    }

    @Test
    void unpaidOrdersNeverReachCounters() throws Exception {
        mvc.perform(post("/api/orders").header("Authorization", student).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"menuItemId\":" + dosa + ",\"quantity\":1}]}"))
                .andExpect(status().isCreated());
        String queue = mvc.perform(get("/api/counters/" + counterA + "/tickets").header("Authorization", cookA))
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<Object>>read(queue, "$")).isEmpty();
    }

    ResultActions pickup(String staff, long counterId, String token) throws Exception {
        return mvc.perform(post("/api/counters/" + counterId + "/pickup").header("Authorization", staff)
                .contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"" + token + "\"}"));
    }

    void makeReady(String staff, long ticketId) throws Exception {
        advance(staff, ticketId, "PREPARING").andExpect(status().isOk());
        advance(staff, ticketId, "READY").andExpect(status().isOk());
    }

    @Test
    void studentCollectsAtEachCounterWithTheirToken() throws Exception {
        String order = paidOrder();
        long orderId = TestAuth.id(order);
        String token = JsonPath.read(order, "$.token");
        makeReady(cookA, ticketAt(order, counterA));
        makeReady(cookB, ticketAt(order, counterB));

        pickup(cookA, counterA, " " + token.toLowerCase() + " ")   // typed casually at the counter
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COLLECTED"))
                .andExpect(jsonPath("$.items[0].name").value("Plain Dosa"))
                .andExpect(jsonPath("$.items[0].quantity").value(2));
        orderStatus(orderId, "READY");   // tea still waiting at counter B

        pickup(cookB, counterB, token).andExpect(status().isOk());
        orderStatus(orderId, "COLLECTED");

        pickup(cookA, counterA, token).andExpect(status().isConflict());   // no second hand-over
        String queue = mvc.perform(get("/api/counters/" + counterA + "/tickets").header("Authorization", cookA))
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<Object>>read(queue, "$")).isEmpty();   // collected tickets leave the screen
    }

    @Test
    void earlyCollectionAtOneCounterDoesNotHoldBackTheOrder() throws Exception {
        String order = paidOrder();
        long orderId = TestAuth.id(order);
        String token = JsonPath.read(order, "$.token");
        makeReady(cookB, ticketAt(order, counterB));
        pickup(cookB, counterB, token).andExpect(status().isOk());   // tea collected while dosa still queued
        orderStatus(orderId, "PREPARING");

        makeReady(cookA, ticketAt(order, counterA));
        orderStatus(orderId, "READY");
        pickup(cookA, counterA, token).andExpect(status().isOk());
        orderStatus(orderId, "COLLECTED");
    }

    @Test
    void pickupIsRefusedUnlessTheRightCounterAndReady() throws Exception {
        String order = paidOrder();
        String token = JsonPath.read(order, "$.token");

        pickup(cookA, counterA, token).andExpect(status().isConflict());           // still QUEUED
        pickup(cookA, counterA, "ZZZZZZ").andExpect(status().isNotFound());        // unknown token
        pickup(cookA, counterA, "").andExpect(status().isBadRequest());
        pickup(cookA, counterB, token).andExpect(status().isForbidden());         // not their counter
        pickup(student, counterA, token).andExpect(status().isForbidden());       // students can't self-collect

        long otherCounter = auth.createCounter(admin, "Juice " + System.nanoTime());
        String cookC = auth.counterStaff(admin, "cook-c-" + System.nanoTime() + "@canteen.in", otherCounter);
        pickup(cookC, otherCounter, token).andExpect(status().isNotFound());      // nothing ordered from this counter
    }
}
