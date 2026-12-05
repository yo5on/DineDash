package com.dinedash.order;

import com.dinedash.order.TicketService.TicketResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@PreAuthorize("hasAnyRole('COUNTER_STAFF', 'ADMIN')")
public class TicketController {

    public record StatusRequest(@NotNull TicketStatus status) {
    }

    private final TicketService tickets;

    public TicketController(TicketService tickets) {
        this.tickets = tickets;
    }

    @GetMapping("/api/counters/{counterId}/tickets")
    public List<TicketResponse> queue(@AuthenticationPrincipal Jwt jwt, @PathVariable long counterId) {
        return tickets.queue(OrderController.caller(jwt), counterId);
    }

    @PostMapping("/api/tickets/{id}/status")
    public TicketResponse advance(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
                                  @Valid @RequestBody StatusRequest request) {
        return tickets.advance(OrderController.caller(jwt), id, request.status());
    }
}
