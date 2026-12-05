package com.dinedash.slot;

import com.dinedash.menu.FoodCounterRepository;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SlotService {

    public record SlotResponse(Long id, Long counterId, OffsetDateTime startsAt, OffsetDateTime endsAt,
                               int capacity, int booked, int remaining) {
        static SlotResponse of(PickupSlot s) {
            return new SlotResponse(s.getId(), s.getCounterId(), s.getStartsAt(), s.getEndsAt(),
                    s.getCapacity(), s.getBooked(), s.getCapacity() - s.getBooked());
        }
    }

    static final int MAX_SLOTS_PER_REQUEST = 96;

    private final PickupSlotRepository slots;
    private final FoodCounterRepository counters;
    private final JdbcTemplate jdbc;

    public SlotService(PickupSlotRepository slots, FoodCounterRepository counters, JdbcTemplate jdbc) {
        this.slots = slots;
        this.counters = counters;
        this.jdbc = jdbc;
    }

    /** Creates back-to-back slots from startsAt to endsAt. A slot that already exists makes the whole request fail (409). */
    @Transactional
    public List<SlotResponse> generate(long counterId, OffsetDateTime startsAt, OffsetDateTime endsAt,
                                       int slotMinutes, int capacity) {
        if (!counters.existsById(counterId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Counter not found");
        }
        if (!endsAt.isAfter(startsAt)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "endsAt must be after startsAt");
        }
        Duration length = Duration.ofMinutes(slotMinutes);
        List<PickupSlot> created = new ArrayList<>();
        for (OffsetDateTime t = startsAt; !t.plus(length).isAfter(endsAt); t = t.plus(length)) {
            if (created.size() == MAX_SLOTS_PER_REQUEST) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "At most " + MAX_SLOTS_PER_REQUEST + " slots per request");
            }
            created.add(new PickupSlot(counterId, t, t.plus(length), capacity));
        }
        if (created.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Range is shorter than one slot");
        }
        return slots.saveAllAndFlush(created).stream().map(SlotResponse::of).toList();
    }

    @Transactional(readOnly = true)
    public List<SlotResponse> upcoming(long counterId) {
        return slots.findByCounterIdAndStartsAtAfterOrderByStartsAt(counterId, OffsetDateTime.now())
                .stream().map(SlotResponse::of).toList();
    }

    /**
     * Reserves one place in the slot starting at {@code startsAt} at every given counter, or none (caller's transaction).
     * Each reservation is a single conditional UPDATE, so the database row lock decides who gets the last place;
     * counters are booked in ascending id order so two multi-counter bookings can't deadlock.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void book(Collection<Long> counterIds, OffsetDateTime startsAt) {
        if (!startsAt.isAfter(OffsetDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Pickup time must be in the future");
        }
        counterIds.stream().distinct().sorted().forEach(counterId -> {
            int updated = jdbc.update("""
                    UPDATE pickup_slot SET booked = booked + 1
                    WHERE counter_id = ? AND starts_at = ? AND booked < capacity
                    """, counterId, startsAt);
            if (updated == 0) {
                boolean exists = slots.findByCounterIdAndStartsAt(counterId, startsAt).isPresent();
                // the exception rolls back places already reserved at other counters in this order
                throw exists
                        ? new ResponseStatusException(HttpStatus.CONFLICT, "Pickup slot is full at counter " + counterId)
                        : new ResponseStatusException(HttpStatus.BAD_REQUEST, "No pickup slot at that time for counter " + counterId);
            }
        });
    }

    /** Gives back places reserved by {@link #book}, e.g. when an unpaid order is cancelled. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void release(Collection<Long> counterIds, OffsetDateTime startsAt) {
        counterIds.stream().distinct().sorted().forEach(counterId -> jdbc.update(
                "UPDATE pickup_slot SET booked = booked - 1 WHERE counter_id = ? AND starts_at = ? AND booked > 0",
                counterId, startsAt));
    }

    public Long slotIdAt(long counterId, OffsetDateTime startsAt) {
        return slots.findByCounterIdAndStartsAt(counterId, startsAt).map(PickupSlot::getId).orElse(null);
    }
}
