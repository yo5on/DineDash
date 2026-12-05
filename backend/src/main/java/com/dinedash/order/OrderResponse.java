package com.dinedash.order;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public record OrderResponse(Long id, OrderChannel channel, OrderStatus status, BigDecimal totalAmount,
                            String token, Long studentId, OffsetDateTime pickupTime, OffsetDateTime createdAt,
                            OffsetDateTime paidAt,
                            List<Line> items, List<Ticket> tickets) {

    public record Ticket(Long id, Long counterId, TicketStatus status) {
    }

    public record Line(Long menuItemId, String name, Long counterId, int quantity, BigDecimal unitPrice) {
    }
}
