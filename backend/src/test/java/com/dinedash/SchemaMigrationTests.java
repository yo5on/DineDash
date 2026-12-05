package com.dinedash;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class SchemaMigrationTests {

    @Autowired
    JdbcTemplate jdbc;

    long counter() {
        jdbc.update("INSERT INTO food_counter (name) VALUES ('Snacks')");
        return jdbc.queryForObject("SELECT id FROM food_counter WHERE name = 'Snacks'", Long.class);
    }

    @Test
    void allTablesCreated() {
        for (String table : new String[] {"food_counter", "app_user", "menu_item", "pickup_slot",
                "customer_order", "order_item", "payment", "counter_ticket", "order_event"}) {
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class)).isNotNull();
        }
    }

    @Test
    void pickupSlotCannotBeOverbooked() {
        long counterId = counter();
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO pickup_slot (counter_id, starts_at, ends_at, capacity, booked)
                VALUES (?, TIMESTAMP '2026-01-01 12:00:00', TIMESTAMP '2026-01-01 12:15:00', 10, 11)
                """, counterId)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void paidOrderNeedsToken() {
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO customer_order (channel, status, total_amount) VALUES ('WALK_IN', 'PAID', 50)"))
                .isInstanceOf(DataIntegrityViolationException.class);
        jdbc.update("INSERT INTO customer_order (channel, status, total_amount, token) VALUES ('WALK_IN', 'PAID', 50, 'A1B2C3')");
    }

    @Test
    void onlineOrderNeedsStudent() {
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO customer_order (channel, total_amount) VALUES ('ONLINE', 50)"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void ticketIsUniquePerOrderAndCounter() {
        long counterId = counter();
        jdbc.update("INSERT INTO customer_order (channel, total_amount) VALUES ('WALK_IN', 80)");
        long orderId = jdbc.queryForObject("SELECT MAX(id) FROM customer_order", Long.class);
        jdbc.update("INSERT INTO counter_ticket (order_id, counter_id) VALUES (?, ?)", orderId, counterId);
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO counter_ticket (order_id, counter_id) VALUES (?, ?)", orderId, counterId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
