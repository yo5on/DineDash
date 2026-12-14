package com.dinedash.order;

import com.dinedash.menu.FoodCounter;
import com.dinedash.menu.FoodCounterRepository;
import com.dinedash.menu.MenuItem;
import com.dinedash.menu.MenuItemRepository;
import com.dinedash.slot.SlotService;
import com.dinedash.user.Role;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OrderService {

    /** The authenticated user; counterId is set only for counter staff. */
    public record Caller(long userId, Role role, Long counterId) {
        public Caller(long userId, Role role) {
            this(userId, role, null);
        }
    }

    public record Line(long menuItemId, int quantity) {
    }

    static final int MAX_QUANTITY_PER_ITEM = 20;
    private static final Set<Role> STAFF = Set.of(Role.BILLING_STAFF, Role.COUNTER_STAFF, Role.ADMIN);
    // no 0/O/1/I/L so tokens are easy to read out at a counter
    private static final char[] TOKEN_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789".toCharArray();
    private static final int TOKEN_LENGTH = 6;

    private final CustomerOrderRepository orders;
    private final PaymentRepository payments;
    private final MenuItemRepository menuItems;
    private final FoodCounterRepository counters;
    private final CounterTicketRepository tickets;
    private final OrderEventLog events;
    private final SlotService slots;
    private final SecureRandom random = new SecureRandom();

    public OrderService(CustomerOrderRepository orders, PaymentRepository payments, MenuItemRepository menuItems,
                        FoodCounterRepository counters, CounterTicketRepository tickets, OrderEventLog events,
                        SlotService slots,
                        @Value("${dinedash.payments.simulated-enabled:false}") boolean simulatedPayments) {
        this.orders = orders;
        this.payments = payments;
        this.menuItems = menuItems;
        this.counters = counters;
        this.tickets = tickets;
        this.events = events;
        this.slots = slots;
        this.simulatedPayments = simulatedPayments;
    }

    /** Demo payments are only allowed when the server switch is on. */
    private final boolean simulatedPayments;

    /** A SIMULATED payment is only for the student who placed the order, and only when the demo switch is on. */
    private void requireSimulatedSelfPay(Caller caller, CustomerOrder order) {
        if (!simulatedPayments) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Demo payments are switched off on this server");
        }
        if (caller.role() != Role.STUDENT || !Objects.equals(order.getStudentId(), caller.userId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the student who placed this order can use demo payment");
        }
    }

    public OrderResponse create(Caller caller, List<Line> lines) {
        return create(caller, lines, null);
    }

    /**
     * Students place ONLINE orders for themselves; billing staff place WALK_IN orders at the POS.
     * A student may pick a pickup time: one place is then reserved in that slot at every counter in the order
     * (all or nothing), and given back if the order is cancelled before payment.
     */
    @Transactional
    public OrderResponse create(Caller caller, List<Line> lines, OffsetDateTime pickupTime) {
        if (pickupTime != null && caller.role() != Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Pickup times are only for online orders");
        }
        OrderChannel channel = switch (caller.role()) {
            case STUDENT -> OrderChannel.ONLINE;
            case BILLING_STAFF -> OrderChannel.WALK_IN;
            default -> throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only students and billing staff can place orders");
        };

        Map<Long, Integer> quantities = new LinkedHashMap<>();
        for (Line line : lines) {
            quantities.merge(line.menuItemId(), line.quantity(), Integer::sum);
        }
        quantities.forEach((itemId, qty) -> {
            if (qty > MAX_QUANTITY_PER_ITEM) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "At most " + MAX_QUANTITY_PER_ITEM + " of one item per order (item " + itemId + ")");
            }
        });

        Map<Long, MenuItem> found = byId(menuItems.findAllById(quantities.keySet()));
        Map<Long, Boolean> counterActive = counters.findAllById(
                        found.values().stream().map(MenuItem::getCounterId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(FoodCounter::getId, FoodCounter::isActive));

        CustomerOrder order = new CustomerOrder(channel, caller.role() == Role.STUDENT ? caller.userId() : null, pickupTime);
        quantities.forEach((itemId, qty) -> {
            MenuItem item = found.get(itemId);
            if (item == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown menu item " + itemId);
            }
            if (!item.isAvailable() || !counterActive.getOrDefault(item.getCounterId(), false)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, item.getName() + " is not available right now");
            }
            order.addItem(itemId, qty, item.getPrice());
        });

        if (pickupTime != null) {
            slots.book(counterIdsOf(order, found), pickupTime);
        }
        orders.save(order);
        logEvent(order.getId(), "CREATED", caller.userId());
        return toResponse(order, found);
    }

    @Transactional(readOnly = true)
    public OrderResponse get(Caller caller, long orderId) {
        return toResponse(visibleOrder(caller, orderId));
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> mine(Caller caller) {
        return orders.findByStudentIdOrderByCreatedAtDesc(caller.userId()).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> byStatus(OrderStatus status) {
        return orders.findByStatusOrderByCreatedAt(status).stream().map(this::toResponse).toList();
    }

    /**
     * Records the payment, marks the order PAID and issues its pickup token. The row lock means two
     * staff (or a double click) paying the same order can't both succeed; payment.order_id is UNIQUE as a backstop.
     */
    @Transactional
    public OrderResponse pay(Caller caller, long orderId, PaymentMethod method) {
        CustomerOrder order = orders.findForUpdate(orderId).orElseThrow(OrderService::notFound);
        if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Order is " + order.getStatus() + ", not awaiting payment");
        }
        if (method == PaymentMethod.SIMULATED) {
            requireSimulatedSelfPay(caller, order);
        }
        payments.save(new Payment(order.getId(), order.getTotalAmount(), method, caller.userId()));
        // shortcut: a token collision (~1 in 10^9 per pair) fails the UNIQUE constraint and returns 409; staff retry. Add a retry loop if volumes grow.
        order.markPaid(newToken());
        logEvent(order.getId(), "PAID", caller.userId());
        dispatch(order, caller.userId());
        return toResponse(order);
    }

    /** Splits a paid order into one QUEUED ticket per food counter; same transaction as the payment. */
    private void dispatch(CustomerOrder order, long actorId) {
        for (long counterId : counterIdsOf(order, menuOf(order))) {
            Long slotId = order.getPickupTime() == null ? null : slots.slotIdAt(counterId, order.getPickupTime());
            CounterTicket ticket = tickets.save(new CounterTicket(order.getId(), counterId, slotId));
            events.log(order.getId(), ticket.getId(), "DISPATCHED", actorId);
        }
    }

    private static List<Long> counterIdsOf(CustomerOrder order, Map<Long, MenuItem> menu) {
        return order.getItems().stream().map(i -> menu.get(i.getMenuItemId()).getCounterId()).distinct().sorted().toList();
    }

    private Map<Long, MenuItem> menuOf(CustomerOrder order) {
        return byId(menuItems.findAllById(order.getItems().stream().map(OrderItem::getMenuItemId).toList()));
    }

    /** Only unpaid orders can be cancelled; students may cancel only their own. */
    @Transactional
    public OrderResponse cancel(Caller caller, long orderId) {
        CustomerOrder order = orders.findForUpdate(orderId).orElseThrow(OrderService::notFound);
        checkVisible(caller, order);
        if (caller.role() == Role.COUNTER_STAFF) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Counter staff cannot cancel orders");
        }
        if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only unpaid orders can be cancelled");
        }
        order.cancel();
        if (order.getPickupTime() != null) {
            slots.release(counterIdsOf(order, menuOf(order)), order.getPickupTime());
        }
        logEvent(order.getId(), "CANCELLED", caller.userId());
        return toResponse(order);
    }

    private CustomerOrder visibleOrder(Caller caller, long orderId) {
        CustomerOrder order = orders.findById(orderId).orElseThrow(OrderService::notFound);
        checkVisible(caller, order);
        return order;
    }

    /** Students see only their own orders; others' orders look like 404 so ids can't be probed. */
    private static void checkVisible(Caller caller, CustomerOrder order) {
        boolean own = caller.role() == Role.STUDENT && Long.valueOf(caller.userId()).equals(order.getStudentId());
        if (!own && !STAFF.contains(caller.role())) {
            throw notFound();
        }
    }

    private String newToken() {
        char[] token = new char[TOKEN_LENGTH];
        for (int i = 0; i < token.length; i++) {
            token[i] = TOKEN_ALPHABET[random.nextInt(TOKEN_ALPHABET.length)];
        }
        return new String(token);
    }

    private void logEvent(long orderId, String type, long actorId) {
        events.log(orderId, null, type, actorId);
    }

    private OrderResponse toResponse(CustomerOrder order) {
        return toResponse(order, byId(menuItems.findAllById(
                order.getItems().stream().map(OrderItem::getMenuItemId).toList())));
    }

    private OrderResponse toResponse(CustomerOrder order, Map<Long, MenuItem> menu) {
        List<OrderResponse.Line> lines = order.getItems().stream().map(i -> {
            MenuItem m = menu.get(i.getMenuItemId());
            return new OrderResponse.Line(i.getMenuItemId(), m.getName(), m.getCounterId(), i.getQuantity(), i.getUnitPrice());
        }).toList();
        List<OrderResponse.Ticket> orderTickets = tickets.findByOrderIdOrderByCounterId(order.getId()).stream()
                .map(t -> new OrderResponse.Ticket(t.getId(), t.getCounterId(), t.getStatus())).toList();
        return new OrderResponse(order.getId(), order.getChannel(), order.getStatus(), order.getTotalAmount(),
                order.getToken(), order.getStudentId(), order.getPickupTime(), order.getCreatedAt(), order.getPaidAt(),
                lines, orderTickets);
    }

    private static Map<Long, MenuItem> byId(List<MenuItem> items) {
        return items.stream().collect(Collectors.toMap(MenuItem::getId, Function.identity()));
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found");
    }
}
