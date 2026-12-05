package com.dinedash.slot;

import com.dinedash.slot.SlotService.SlotResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SlotController {

    public record GenerateRequest(
            @NotNull OffsetDateTime startsAt,
            @NotNull OffsetDateTime endsAt,
            @Min(5) @Max(120) int slotMinutes,
            @Min(1) @Max(500) int capacity) {
    }

    private final SlotService slots;

    public SlotController(SlotService slots) {
        this.slots = slots;
    }

    /** Upcoming slots with remaining places; any logged-in user (students pick a pickup time from these). */
    @GetMapping("/api/counters/{counterId}/slots")
    public List<SlotResponse> upcoming(@PathVariable long counterId) {
        return slots.upcoming(counterId);
    }

    /** Admin-only (SecurityConfig: /api/admin/**). */
    @PostMapping("/api/admin/counters/{counterId}/slots")
    @ResponseStatus(HttpStatus.CREATED)
    public List<SlotResponse> generate(@PathVariable long counterId, @Valid @RequestBody GenerateRequest request) {
        return slots.generate(counterId, request.startsAt(), request.endsAt(), request.slotMinutes(), request.capacity());
    }
}
