-- Dev-only login accounts. NOT a Flyway migration: never run against production.
-- Apply after the backend has migrated the schema:
--   psql "postgresql://dinedash:dinedash@localhost:5432/dinedash" -f database/seed/dev_users.sql
--
-- Logins (type the username in the login form's email field):
--   yoson   / 12345678 (ADMIN)
--   raphael / 12345678 (ADMIN)
-- Admins can create STUDENT / BILLING_STAFF / COUNTER_STAFF accounts from the Admin page.

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- {bcrypt} prefix: Spring's DelegatingPasswordEncoder picks the encoder from it.
-- shortcut: usernames stored in the email column, which login doesn't validate; real users still register with an email.
INSERT INTO app_user (full_name, email, password_hash, role)
VALUES ('Yoson',   'yoson',   '{bcrypt}' || crypt('12345678', gen_salt('bf', 10)), 'ADMIN'),
       ('Raphael', 'raphael', '{bcrypt}' || crypt('12345678', gen_salt('bf', 10)), 'ADMIN')
ON CONFLICT (email) DO NOTHING;
