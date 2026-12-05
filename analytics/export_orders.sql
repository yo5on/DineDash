-- Export real DineDash data into the same CSV shape as generate_sample_data.py.
-- Run each query in psql with \copy, for example:
--   \copy (<query>) TO 'analytics/data/orders.csv' CSV HEADER

-- orders.csv
SELECT o.id AS order_id, o.channel, o.status, o.total_amount, COALESCE(o.token, '') AS token,
       o.created_at, p.paid_at, COALESCE(p.method, '') AS payment_method,
       (SELECT MAX(e.created_at) FROM order_event e
         WHERE e.order_id = o.id AND e.event_type = 'ORDER_COLLECTED') AS collected_at
FROM customer_order o
LEFT JOIN payment p ON p.order_id = o.id
ORDER BY o.id;

-- order_items.csv
SELECT oi.order_id, oi.menu_item_id, m.name AS item_name, m.counter_id, c.name AS counter_name,
       oi.quantity, oi.unit_price
FROM order_item oi
JOIN menu_item m ON m.id = oi.menu_item_id
JOIN food_counter c ON c.id = m.counter_id
ORDER BY oi.order_id;

-- tickets.csv (ready/collected times come from the event log)
SELECT t.id AS ticket_id, t.order_id, t.counter_id, c.name AS counter_name, t.created_at AS queued_at,
       (SELECT MIN(e.created_at) FROM order_event e WHERE e.ticket_id = t.id AND e.event_type = 'TICKET_READY') AS ready_at,
       (SELECT MIN(e.created_at) FROM order_event e WHERE e.ticket_id = t.id AND e.event_type = 'TICKET_COLLECTED') AS collected_at
FROM counter_ticket t
JOIN food_counter c ON c.id = t.counter_id
ORDER BY t.id;
