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
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
class PaymentConcurrencyTests {

    @Autowired
    OrderService orders;

    @Autowired
    FoodCounterRepository counters;

    @Autowired
    MenuItemRepository menuItems;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void simultaneousPaymentsOnOneOrderSucceedExactlyOnce() throws Exception {
        long staffId = jdbc.queryForObject("SELECT id FROM app_user WHERE email = 'admin@dinedash.test'", Long.class);
        FoodCounter counter = counters.save(new FoodCounter("Concurrency " + System.nanoTime()));
        MenuItem item = menuItems.save(new MenuItem(counter.getId(), "Idli", new BigDecimal("30.00")));
        long orderId = orders.create(new Caller(staffId, Role.BILLING_STAFF), List.of(new Line(item.getId(), 2))).id();

        int threads = 8;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            results.add(pool.submit(() -> {
                start.await();
                try {
                    orders.pay(new Caller(staffId, Role.BILLING_STAFF), orderId, PaymentMethod.CASH);
                    return true;
                } catch (ResponseStatusException e) {
                    return false;
                }
            }));
        }
        start.countDown();
        int successes = 0;
        for (Future<Boolean> f : results) {
            successes += f.get(30, TimeUnit.SECONDS) ? 1 : 0;
        }
        pool.shutdown();

        assertThat(successes).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM payment WHERE order_id = ?", Integer.class, orderId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM order_event WHERE order_id = ? AND event_type = 'PAID'",
                Integer.class, orderId)).isEqualTo(1);
    }
}
