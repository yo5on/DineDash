package com.dinedash.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.dinedash.menu.FoodCounter;
import com.dinedash.menu.FoodCounterRepository;
import com.dinedash.menu.MenuItem;
import com.dinedash.menu.MenuItemRepository;
import com.dinedash.order.OrderService.Caller;
import com.dinedash.order.OrderService.Line;
import com.dinedash.user.Role;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class TicketConcurrencyTests {

    @Autowired
    OrderService orders;

    @Autowired
    TicketService tickets;

    @Autowired
    FoodCounterRepository counters;

    @Autowired
    MenuItemRepository menuItems;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void countersFinishingAtTheSameMomentStillMakeTheOrderReady() throws Exception {
        long adminId = jdbc.queryForObject("SELECT id FROM app_user WHERE email = 'admin@dinedash.test'", Long.class);
        Caller admin = new Caller(adminId, Role.ADMIN);
        int counterCount = 6;
        List<Line> lines = new ArrayList<>();
        for (int i = 0; i < counterCount; i++) {
            FoodCounter counter = counters.save(new FoodCounter("Race " + i + " " + System.nanoTime()));
            MenuItem item = menuItems.save(new MenuItem(counter.getId(), "Item " + i, new BigDecimal("10.00")));
            lines.add(new Line(item.getId(), 1));
        }
        long orderId = orders.create(new Caller(adminId, Role.BILLING_STAFF), lines).id();
        List<Long> ticketIds = orders.pay(admin, orderId, PaymentMethod.CASH).tickets().stream()
                .map(OrderResponse.Ticket::id).toList();
        for (long id : ticketIds) {
            tickets.advance(admin, id, TicketStatus.PREPARING);
        }

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(counterCount);
        List<Future<?>> done = new ArrayList<>();
        for (long id : ticketIds) {
            done.add(pool.submit(() -> {
                start.await();
                return tickets.advance(admin, id, TicketStatus.READY);
            }));
        }
        start.countDown();
        for (Future<?> f : done) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertThat(jdbc.queryForObject("SELECT status FROM customer_order WHERE id = ?", String.class, orderId))
                .isEqualTo("READY");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM order_event WHERE order_id = ? AND event_type = 'ORDER_READY'",
                Integer.class, orderId)).isEqualTo(1);
    }
}
