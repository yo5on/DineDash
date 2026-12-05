package com.dinedash.slot;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

/** A pickup window at one counter. booked is only changed by SlotService's atomic SQL updates. */
@Entity
@Table(name = "pickup_slot")
public class PickupSlot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "counter_id", nullable = false)
    private Long counterId;

    @Column(name = "starts_at", nullable = false)
    private OffsetDateTime startsAt;

    @Column(name = "ends_at", nullable = false)
    private OffsetDateTime endsAt;

    @Column(nullable = false)
    private int capacity;

    @Column(nullable = false)
    private int booked;

    protected PickupSlot() {
    }

    public PickupSlot(Long counterId, OffsetDateTime startsAt, OffsetDateTime endsAt, int capacity) {
        this.counterId = counterId;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.capacity = capacity;
    }

    public Long getId() {
        return id;
    }

    public Long getCounterId() {
        return counterId;
    }

    public OffsetDateTime getStartsAt() {
        return startsAt;
    }

    public OffsetDateTime getEndsAt() {
        return endsAt;
    }

    public int getCapacity() {
        return capacity;
    }

    public int getBooked() {
        return booked;
    }
}
