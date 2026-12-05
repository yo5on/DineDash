-- Pickup time chosen for an online order; capacity is reserved in pickup_slot at each counter in the order.
ALTER TABLE customer_order ADD COLUMN pickup_time TIMESTAMP WITH TIME ZONE;
