# DineDash – Class Diagrams

Generated from `backend/src/main/java/com/dinedash`. Entities reference each other by id (`Long counterId`, `Long orderId`) rather than JPA associations, except `CustomerOrder` → `OrderItem`, which is a cascading `@OneToMany`. Getters, request/response records and Spring config are left out.

## 1. Domain model

```mermaid
classDiagram
    direction LR

    class FoodCounter {
        -Long id
        -String name
        -boolean active
    }
    class MenuItem {
        -Long id
        -Long counterId
        -String name
        -BigDecimal price
        -boolean available
        -String imageUrl
    }
    class AppUser {
        -Long id
        -String fullName
        -String email
        -String passwordHash
        -Role role
        -Long counterId
        -OffsetDateTime createdAt
    }
    class PickupSlot {
        -Long id
        -Long counterId
        -OffsetDateTime startsAt
        -OffsetDateTime endsAt
        -int capacity
        -int booked
    }
    class CustomerOrder {
        -Long id
        -Long studentId
        -OrderChannel channel
        -OrderStatus status
        -BigDecimal totalAmount
        -String token
        -OffsetDateTime createdAt
        -OffsetDateTime paidAt
        -OffsetDateTime pickupTime
        -List~OrderItem~ items
    }
    class OrderItem {
        -Long id
        -CustomerOrder order
        -Long menuItemId
        -int quantity
        -BigDecimal unitPrice
    }
    class Payment {
        -Long id
        -Long orderId
        -BigDecimal amount
        -PaymentMethod method
        -Long recordedBy
        -OffsetDateTime paidAt
    }
    class CounterTicket {
        -Long id
        -Long orderId
        -Long counterId
        -Long pickupSlotId
        -TicketStatus status
        -OffsetDateTime createdAt
        -OffsetDateTime updatedAt
    }

    class Role {
        <<enumeration>>
        STUDENT
        BILLING_STAFF
        COUNTER_STAFF
        ADMIN
    }
    class OrderChannel {
        <<enumeration>>
        ONLINE
        WALK_IN
    }
    class OrderStatus {
        <<enumeration>>
        PENDING_PAYMENT
        PAID
        PREPARING
        READY
        COLLECTED
        CANCELLED
    }
    class TicketStatus {
        <<enumeration>>
        QUEUED
        PREPARING
        READY
        COLLECTED
        CANCELLED
    }
    class PaymentMethod {
        <<enumeration>>
        CASH
        UPI
        CARD
    }

    CustomerOrder "1" *-- "1..*" OrderItem : items
    OrderItem "*" --> "1" MenuItem : menuItemId
    MenuItem "*" --> "1" FoodCounter : counterId
    PickupSlot "*" --> "1" FoodCounter : counterId
    AppUser "*" --> "0..1" FoodCounter : counterId
    CustomerOrder "*" --> "0..1" AppUser : studentId
    Payment "0..1" --> "1" CustomerOrder : orderId
    CounterTicket "1..*" --> "1" CustomerOrder : orderId
    CounterTicket "*" --> "1" FoodCounter : counterId
    CounterTicket "*" --> "0..1" PickupSlot : pickupSlotId

    AppUser ..> Role
    CustomerOrder ..> OrderChannel
    CustomerOrder ..> OrderStatus
    CounterTicket ..> TicketStatus
    Payment ..> PaymentMethod
```

## 2. Controllers, services and repositories

```mermaid
classDiagram
    direction TB

    class AuthController {
        +register(RegisterRequest) UserResponse
        +login(LoginRequest) TokenResponse
        +me(Jwt) UserResponse
    }
    class AdminUserController {
        +create(CreateUserRequest) UserResponse
        +list() List~UserResponse~
    }
    class MenuController {
        +counters() List~CounterResponse~
        +menu() List~MenuItemResponse~
    }
    class AdminMenuController {
        +createCounter(CounterRequest) CounterResponse
        +updateCounter(id, CounterRequest) CounterResponse
        +listItems() List~AdminMenuItemResponse~
        +createItem(MenuItemRequest) AdminMenuItemResponse
        +updateItem(id, MenuItemRequest) AdminMenuItemResponse
    }
    class OrderController {
        +create(Jwt, CreateOrderRequest) OrderResponse
        +mine(Jwt) List~OrderResponse~
        +byStatus(OrderStatus) List~OrderResponse~
        +get(Jwt, id) OrderResponse
        +pay(Jwt, id, PaymentRequest) OrderResponse
        +cancel(Jwt, id) OrderResponse
    }
    class TicketController {
        +queue(Jwt, counterId) List~TicketResponse~
        +advance(Jwt, id, StatusRequest) TicketResponse
        +pickup(Jwt, counterId, PickupRequest) TicketResponse
    }
    class SlotController {
        +upcoming(counterId) List~SlotResponse~
        +generate(counterId, GenerateRequest) List~SlotResponse~
    }

    class UserService {
        +create(fullName, email, rawPassword, Role, counterId) AppUser
        +authenticate(email, rawPassword) AppUser
        +get(id) AppUser
    }
    class TokenService {
        +issue(AppUser) String
    }
    class OrderService {
        +create(Caller, List~Line~, pickupTime) OrderResponse
        +get(Caller, orderId) OrderResponse
        +mine(Caller) List~OrderResponse~
        +byStatus(OrderStatus) List~OrderResponse~
        +pay(Caller, orderId, PaymentMethod) OrderResponse
        +cancel(Caller, orderId) OrderResponse
        -dispatch(CustomerOrder, actorId)
        -newToken() String
    }
    class TicketService {
        +queue(Caller, counterId) List~TicketResponse~
        +advance(Caller, ticketId, TicketStatus) TicketResponse
        +collect(Caller, counterId, token) TicketResponse
        -rollUp(CustomerOrder, actorId)
    }
    class SlotService {
        +generate(counterId, startsAt, endsAt, ...) List~SlotResponse~
        +upcoming(counterId) List~SlotResponse~
        +slotIdAt(counterId, startsAt) Long
    }
    class OrderEventLog {
        ~log(orderId, ticketId, type, actorId)
    }
    class AdminBootstrap {
        +run(ApplicationArguments)
    }

    class AppUserRepository
    <<interface>> AppUserRepository
    class FoodCounterRepository
    <<interface>> FoodCounterRepository
    class MenuItemRepository
    <<interface>> MenuItemRepository
    class PickupSlotRepository
    <<interface>> PickupSlotRepository
    class CustomerOrderRepository
    <<interface>> CustomerOrderRepository
    class PaymentRepository
    <<interface>> PaymentRepository
    class CounterTicketRepository
    <<interface>> CounterTicketRepository
    class CounterTicketLocks
    <<interface>> CounterTicketLocks

    AuthController --> UserService
    AuthController --> TokenService
    AdminUserController --> UserService
    AdminUserController --> AppUserRepository
    AdminBootstrap --> UserService
    AdminBootstrap --> AppUserRepository
    MenuController --> FoodCounterRepository
    MenuController --> MenuItemRepository
    AdminMenuController --> FoodCounterRepository
    AdminMenuController --> MenuItemRepository
    OrderController --> OrderService
    TicketController --> TicketService
    SlotController --> SlotService

    UserService --> AppUserRepository
    OrderService --> CustomerOrderRepository
    OrderService --> PaymentRepository
    OrderService --> MenuItemRepository
    OrderService --> FoodCounterRepository
    OrderService --> CounterTicketRepository
    OrderService --> OrderEventLog
    OrderService --> SlotService
    TicketService --> CounterTicketRepository
    TicketService --> CounterTicketLocks
    TicketService --> CustomerOrderRepository
    TicketService --> MenuItemRepository
    TicketService --> OrderEventLog
    SlotService --> PickupSlotRepository
    SlotService --> FoodCounterRepository
```

## Concurrency notes

- `CustomerOrderRepository.findForUpdate` and `CounterTicketLocks.findForUpdate` take row locks (`SELECT … FOR UPDATE`), so double-pay and double-advance requests are serialised.
- `SlotService` books capacity with a conditional `UPDATE` through `JdbcTemplate`. The `booked <= capacity` CHECK in the database is the last line of defence.
- `OrderEventLog` writes inside the caller's transaction, so an event is only logged when the state change commits.
