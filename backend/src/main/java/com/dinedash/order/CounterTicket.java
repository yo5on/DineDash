package com.dinedash.order;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

/** The part of an order one food counter has to prepare. One per (order, counter). */
@Entity
@Table(name = "counter_ticket")
public class CounterTicket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "counter_id", nullable = false)
    private Long counterId;

    @Column(name = "pickup_slot_id")
    private Long pickupSlotId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TicketStatus status = TicketStatus.QUEUED;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt = createdAt;

    protected CounterTicket() {
    }

    public CounterTicket(Long orderId, Long counterId, Long pickupSlotId) {
        this.orderId = orderId;
        this.counterId = counterId;
        this.pickupSlotId = pickupSlotId;
    }

    public Long getPickupSlotId() {
        return pickupSlotId;
    }

    void setStatus(TicketStatus status) {
        this.status = status;
        this.updatedAt = OffsetDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Long getOrderId() {
        return orderId;
    }

    public Long getCounterId() {
        return counterId;
    }

    public TicketStatus getStatus() {
        return status;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
