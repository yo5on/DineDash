-- Demo payments: a student can pay their own order in the app with method SIMULATED (no money taken).
-- The server only accepts it when dinedash.payments.simulated-enabled is true.
-- PostgreSQL names the V1 check payment_method_check. IF EXISTS keeps the migration running where the name differs (the H2 test database).
ALTER TABLE payment DROP CONSTRAINT IF EXISTS payment_method_check;
ALTER TABLE payment ADD CONSTRAINT payment_method_check CHECK (method IN ('CASH', 'UPI', 'CARD', 'SIMULATED'));
