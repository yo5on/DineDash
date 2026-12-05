package com.dinedash.order;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Append-only order_event log; feeds waiting-time and peak-hour analytics. Joins the caller's transaction. */
@Component
class OrderEventLog {

    private final JdbcTemplate jdbc;

    OrderEventLog(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    void log(long orderId, Long ticketId, String type, long actorId) {
        jdbc.update("INSERT INTO order_event (order_id, ticket_id, event_type, actor_id) VALUES (?, ?, ?, ?)",
                orderId, ticketId, type, actorId);
    }
}
