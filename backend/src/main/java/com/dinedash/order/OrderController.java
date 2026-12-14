package com.dinedash.order;

import com.dinedash.order.OrderService.Caller;
import com.dinedash.order.OrderService.Line;
import com.dinedash.user.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    public record ItemRequest(@NotNull Long menuItemId, @Min(1) @Max(OrderService.MAX_QUANTITY_PER_ITEM) int quantity) {
    }

    /** pickupTime: optional, students only; must equal a slot's startsAt from GET /api/counters/{id}/slots. */
    public record CreateOrderRequest(@NotEmpty @Size(max = 30) List<@Valid @NotNull ItemRequest> items,
                                     OffsetDateTime pickupTime) {
    }

    public record PaymentRequest(@NotNull PaymentMethod method) {
    }

    private final OrderService orders;

    public OrderController(OrderService orders) {
        this.orders = orders;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('STUDENT', 'BILLING_STAFF')")
    public OrderResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateOrderRequest request) {
        return orders.create(caller(jwt), request.items().stream().map(i -> new Line(i.menuItemId(), i.quantity())).toList(),
                request.pickupTime());
    }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('STUDENT')")
    public List<OrderResponse> mine(@AuthenticationPrincipal Jwt jwt) {
        return orders.mine(caller(jwt));
    }

    /** Staff queue view, e.g. ?status=PENDING_PAYMENT for the billing POS. */
    @GetMapping
    @PreAuthorize("hasAnyRole('BILLING_STAFF', 'COUNTER_STAFF', 'ADMIN')")
    public List<OrderResponse> byStatus(@RequestParam(defaultValue = "PENDING_PAYMENT") OrderStatus status) {
        return orders.byStatus(status);
    }

    @GetMapping("/{id}")
    public OrderResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return orders.get(caller(jwt), id);
    }

    @PostMapping("/{id}/payment")
    @PreAuthorize("hasAnyRole('BILLING_STAFF', 'ADMIN')")
    public OrderResponse pay(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody PaymentRequest request) {
        return orders.pay(caller(jwt), id, request.method());
    }

    /** Demo only: the student pays their own order in the app. Refused unless dinedash.payments.simulated-enabled is true. */
    @PostMapping("/{id}/demo-pay")
    @PreAuthorize("hasRole('STUDENT')")
    public OrderResponse demoPay(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return orders.pay(caller(jwt), id, PaymentMethod.SIMULATED);
    }

    @PostMapping("/{id}/cancel")
    public OrderResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return orders.cancel(caller(jwt), id);
    }

    static Caller caller(Jwt jwt) {
        Number counterId = jwt.getClaim("counterId");
        return new Caller(Long.parseLong(jwt.getSubject()), Role.valueOf(jwt.getClaimAsString("role")),
                counterId == null ? null : counterId.longValue());
    }
}
