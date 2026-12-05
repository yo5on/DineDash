package com.dinedash.slot;

import static org.assertj.core.api.Assertions.assertThat;

import com.dinedash.menu.FoodCounter;
import com.dinedash.menu.FoodCounterRepository;
import com.dinedash.menu.MenuItem;
import com.dinedash.menu.MenuItemRepository;
import com.dinedash.order.OrderService;
import com.dinedash.order.OrderService.Caller;
import com.dinedash.order.OrderService.Line;
import com.dinedash.user.Role;
import com.dinedash.user.UserService;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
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
class SlotConcurrencyTests {

    @Autowired
    OrderService orders;

    @Autowired
    SlotService slots;

    @Autowired
    UserService users;

    @Autowired
    FoodCounterRepository counters;

    @Autowired
    MenuItemRepository menuItems;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void studentsRacingForTheLastPlacesNeverOverbook() throws Exception {
        int capacity = 3;
        int students = 12;
        OffsetDateTime noon = SlotApiTests.NOON_TOMORROW;
        FoodCounter counter = counters.save(new FoodCounter("Rush " + System.nanoTime()));
        MenuItem item = menuItems.save(new MenuItem(counter.getId(), "Biryani", new BigDecimal("90.00")));
        slots.generate(counter.getId(), noon, noon.plusMinutes(15), 15, capacity);

        List<Caller> callers = new ArrayList<>();
        for (int i = 0; i < students; i++) {
            long id = users.create("Racer", "racer-" + i + "-" + System.nanoTime() + "@college.edu", "secret123",
                    Role.STUDENT, null).getId();
            callers.add(new Caller(id, Role.STUDENT));
        }

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(students);
        List<Future<Boolean>> results = new ArrayList<>();
        for (Caller caller : callers) {
            results.add(pool.submit(() -> {
                start.await();
                try {
                    orders.create(caller, List.of(new Line(item.getId(), 1)), noon);
                    return true;
                } catch (ResponseStatusException full) {
                    return false;   // clean 409 "slot is full", not a database error
                }
            }));
        }
        start.countDown();
        int booked = 0;
        for (Future<Boolean> f : results) {
            booked += f.get(30, TimeUnit.SECONDS) ? 1 : 0;
        }
        pool.shutdown();

        assertThat(booked).isEqualTo(capacity);
        assertThat(jdbc.queryForObject("SELECT booked FROM pickup_slot WHERE counter_id = ?", Integer.class, counter.getId()))
                .isEqualTo(capacity);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM customer_order o JOIN order_item i ON i.order_id = o.id "
                + "WHERE i.menu_item_id = ? AND o.pickup_time IS NOT NULL", Integer.class, item.getId())).isEqualTo(capacity);
    }
}
