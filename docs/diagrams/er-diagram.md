# DineDash – ER Diagram

Generated from `database/migrations` (V1–V3). PostgreSQL is the source of truth; status values are the shared contract with the frontend.

```mermaid
erDiagram
    food_counter ||--o{ menu_item : sells
    food_counter ||--o{ pickup_slot : offers
    food_counter ||--o{ counter_ticket : receives
    food_counter |o--o{ app_user : "staffed by (COUNTER_STAFF)"

    app_user |o--o{ customer_order : "places (STUDENT)"
    app_user |o--o{ payment : records
    app_user |o--o{ order_event : "acts in"

    customer_order ||--|{ order_item : contains
    menu_item ||--o{ order_item : "ordered as"
    customer_order ||--o| payment : "paid by"
    customer_order ||--|{ counter_ticket : "split into (once paid)"
    pickup_slot |o--o{ counter_ticket : reserves
    customer_order ||--o{ order_event : logs
    counter_ticket |o--o{ order_event : logs

    food_counter {
        BIGINT id PK
        VARCHAR name UK
        BOOLEAN active
    }
    app_user {
        BIGINT id PK
        VARCHAR full_name
        VARCHAR email UK
        VARCHAR password_hash
        VARCHAR role "STUDENT | BILLING_STAFF | COUNTER_STAFF | ADMIN"
        BIGINT counter_id FK "required when COUNTER_STAFF"
        TIMESTAMPTZ created_at
    }
    menu_item {
        BIGINT id PK
        BIGINT counter_id FK
        VARCHAR name "unique per counter"
        NUMERIC price ">= 0"
        BOOLEAN available
        VARCHAR image_url
    }
    pickup_slot {
        BIGINT id PK
        BIGINT counter_id FK
        TIMESTAMPTZ starts_at "unique per counter"
        TIMESTAMPTZ ends_at "> starts_at"
        INTEGER capacity "> 0"
        INTEGER booked "0..capacity"
    }
    customer_order {
        BIGINT id PK
        BIGINT student_id FK "required when ONLINE"
        VARCHAR channel "ONLINE | WALK_IN"
        VARCHAR status "PENDING_PAYMENT | PAID | PREPARING | READY | COLLECTED | CANCELLED"
        NUMERIC total_amount
        VARCHAR token UK "set once paid"
        TIMESTAMPTZ created_at
        TIMESTAMPTZ paid_at
        TIMESTAMPTZ pickup_time
    }
    order_item {
        BIGINT id PK
        BIGINT order_id FK
        BIGINT menu_item_id FK
        INTEGER quantity "> 0"
        NUMERIC unit_price "price at order time"
    }
    payment {
        BIGINT id PK
        BIGINT order_id FK, UK
        NUMERIC amount
        VARCHAR method "CASH | UPI | CARD"
        BIGINT recorded_by FK
        TIMESTAMPTZ paid_at
    }
    counter_ticket {
        BIGINT id PK
        BIGINT order_id FK "unique with counter_id"
        BIGINT counter_id FK
        BIGINT pickup_slot_id FK
        VARCHAR status "QUEUED | PREPARING | READY | COLLECTED | CANCELLED"
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }
    order_event {
        BIGINT id PK
        BIGINT order_id FK
        BIGINT ticket_id FK
        VARCHAR event_type
        BIGINT actor_id FK
        TIMESTAMPTZ created_at
    }
```

## Key rules enforced by the database

| Rule | Constraint |
|------|-----------|
| No overbooking under concurrent requests | `pickup_slot CHECK (booked >= 0 AND booked <= capacity)` |
| One payment per order | `payment.order_id UNIQUE` |
| One ticket per counter per order | `counter_ticket UNIQUE (order_id, counter_id)` |
| Paid orders always carry a unique token | `customer_order CHECK (status IN ('PENDING_PAYMENT','CANCELLED') OR token IS NOT NULL)`, `token UNIQUE` |
| Online orders belong to a student | `CHECK (channel = 'WALK_IN' OR student_id IS NOT NULL)` |
| Counter staff are tied to a counter | `CHECK (role <> 'COUNTER_STAFF' OR counter_id IS NOT NULL)` |
| Order items and events disappear with their order | `ON DELETE CASCADE` |
