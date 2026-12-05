package com.dinedash.order;

import com.dinedash.menu.MenuItem;
import com.dinedash.menu.MenuItemRepository;
import com.dinedash.order.OrderService.Caller;
import com.dinedash.user.Role;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Counter dashboard: each counter's queue and the QUEUED -> PREPARING -> READY flow. */
@Service
public class TicketService {

    public record TicketResponse(Long id, Long orderId, String token, OrderChannel channel, Long counterId,
                                 TicketStatus status, OffsetDateTime pickupTime, OffsetDateTime createdAt,
                                 OffsetDateTime updatedAt,
                                 List<Item> items) {

        public record Item(String name, int quantity) {
        }
    }

    /** Tickets a counter still has to deal with; READY stays visible until collected. */
    private static final List<TicketStatus> OPEN = List.of(TicketStatus.QUEUED, TicketStatus.PREPARING, TicketStatus.READY);

    private final CounterTicketRepository tickets;
    private final CounterTicketLocks ticketLocks;
    private final CustomerOrderRepository orders;
    private final MenuItemRepository menuItems;
    private final OrderEventLog events;

    public TicketService(CounterTicketRepository tickets, CounterTicketLocks ticketLocks, CustomerOrderRepository orders,
                         MenuItemRepository menuItems, OrderEventLog events) {
        this.tickets = tickets;
        this.ticketLocks = ticketLocks;
        this.orders = orders;
        this.menuItems = menuItems;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<TicketResponse> queue(Caller caller, long counterId) {
        checkCounter(caller, counterId);
        return tickets.findByCounterIdAndStatusInOrderByCreatedAt(counterId, OPEN).stream().map(this::toResponse).toList();
    }

    /**
     * Moves a ticket one step forward and rolls the order status up from all its tickets.
     * Locks the order row first (same lock as payment), then the ticket, so concurrent updates on one order serialise.
     */
    @Transactional
    public TicketResponse advance(Caller caller, long ticketId, TicketStatus target) {
        long orderId = ticketLocks.findOrderIdOf(ticketId).orElseThrow(TicketService::notFound);
        CustomerOrder order = orders.findForUpdate(orderId).orElseThrow(TicketService::notFound);
        CounterTicket ticket = ticketLocks.findForUpdate(ticketId).orElseThrow(TicketService::notFound);
        checkCounter(caller, ticket.getCounterId());

        TicketStatus expected = switch (target) {
            case PREPARING -> TicketStatus.QUEUED;
            case READY -> TicketStatus.PREPARING;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Status can only be set to PREPARING or READY here");
        };
        if (ticket.getStatus() != expected) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Ticket is " + ticket.getStatus() + "; only a " + expected + " ticket can become " + target);
        }
        ticket.setStatus(target);
        events.log(orderId, ticketId, "TICKET_" + target, caller.userId());
        rollUp(order, caller.userId());
        return toResponse(ticket, order);
    }

    /**
     * Pickup verification: the student shows their token at a counter; that counter's READY ticket becomes COLLECTED.
     * Each counter hands over its own part; the order is COLLECTED once every counter has.
     */
    @Transactional
    public TicketResponse collect(Caller caller, long counterId, String token) {
        checkCounter(caller, counterId);
        long orderId = orders.findByToken(token.trim().toUpperCase(Locale.ROOT))
                .map(CustomerOrder::getId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No order with this token"));
        CustomerOrder order = orders.findForUpdate(orderId).orElseThrow(TicketService::notFound);
        long ticketId = tickets.findByOrderIdOrderByCounterId(orderId).stream()
                .filter(t -> t.getCounterId() == counterId)
                .map(CounterTicket::getId)
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "This order has nothing to collect at this counter"));
        CounterTicket ticket = ticketLocks.findForUpdate(ticketId).orElseThrow(TicketService::notFound);

        if (ticket.getStatus() != TicketStatus.READY) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, ticket.getStatus() == TicketStatus.COLLECTED
                    ? "Already collected" : "Not ready yet (" + ticket.getStatus() + ")");
        }
        ticket.setStatus(TicketStatus.COLLECTED);
        events.log(orderId, ticketId, "TICKET_COLLECTED", caller.userId());
        rollUp(order, caller.userId());
        return toResponse(ticket, order);
    }

    /** Order status from its tickets: all collected -> COLLECTED, all ready or collected -> READY, else PREPARING. */
    private void rollUp(CustomerOrder order, long actorId) {
        List<TicketStatus> statuses = tickets.findByOrderIdOrderByCounterId(order.getId()).stream()
                .map(CounterTicket::getStatus).toList();
        OrderStatus rolledUp;
        if (statuses.stream().allMatch(s -> s == TicketStatus.COLLECTED)) {
            rolledUp = OrderStatus.COLLECTED;
        } else if (statuses.stream().allMatch(s -> s == TicketStatus.READY || s == TicketStatus.COLLECTED)) {
            rolledUp = OrderStatus.READY;
        } else {
            rolledUp = OrderStatus.PREPARING;
        }
        if (order.getStatus() != rolledUp) {
            order.setStatus(rolledUp);
            events.log(order.getId(), null, "ORDER_" + rolledUp, actorId);
        }
    }

    /** Counter staff work only their own counter; admins can act on any. */
    private static void checkCounter(Caller caller, long counterId) {
        boolean allowed = caller.role() == Role.ADMIN
                || (caller.role() == Role.COUNTER_STAFF && Long.valueOf(counterId).equals(caller.counterId()));
        if (!allowed) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not your counter");
        }
    }

    private TicketResponse toResponse(CounterTicket ticket) {
        return toResponse(ticket, orders.findById(ticket.getOrderId()).orElseThrow());
    }

    private TicketResponse toResponse(CounterTicket ticket, CustomerOrder order) {
        Map<Long, MenuItem> menu = menuItems.findAllById(order.getItems().stream().map(OrderItem::getMenuItemId).toList())
                .stream().collect(Collectors.toMap(MenuItem::getId, Function.identity()));
        List<TicketResponse.Item> items = order.getItems().stream()
                .filter(i -> menu.get(i.getMenuItemId()).getCounterId().equals(ticket.getCounterId()))
                .map(i -> new TicketResponse.Item(menu.get(i.getMenuItemId()).getName(), i.getQuantity()))
                .toList();
        return new TicketResponse(ticket.getId(), order.getId(), order.getToken(), order.getChannel(), ticket.getCounterId(),
                ticket.getStatus(), order.getPickupTime(), ticket.getCreatedAt(), ticket.getUpdatedAt(), items);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found");
    }
}
