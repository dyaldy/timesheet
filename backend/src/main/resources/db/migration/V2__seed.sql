-- V2: fictional seed data so the app and the acceptance tests have something to
-- log in with (PRD section 9). Fictional data only.
--
-- All three accounts share the local-development password: Password123!
--
-- The password_hash values below are real BCrypt hashes, generated with Spring
-- Security's own BCrypt implementation (spring-security-crypto 7.1.2, the version
-- Spring Boot 4.1.2 manages), strength 10, $2a$ format. Each was checked with
-- BCrypt.checkpw before being written here. To regenerate, see the README
-- "Seed accounts" section.
--
-- No timesheets are seeded on purpose: acceptance test AT-05 starts from an empty
-- report and expects totals of 0, 120, 90, 60 minutes, so the shared seed must not
-- pre-create entries. Tests create their own rows through the API.

INSERT INTO users (name, email, password_hash, role, status) VALUES
    ('Admin Demo',    'admin@example.com', '$2a$10$/NC9iXTXPdE4EzI2vPM0O.aqPCjt3PtN/q3fSMEu.GrxxmYduR7n2', 'ADMIN', 'ACTIVE'),
    ('Budi Santoso',  'budi@example.com',  '$2a$10$aR5PuKfHELTDhIiXH23/0eMezl/cnmZBYJNVu5f2nlZ6nNlyoTg5S', 'USER',  'ACTIVE'),
    -- Inactive on purpose: used by acceptance test AT-01 to prove a deactivated
    -- account cannot log in (FR-AUTH-01).
    ('Siti Rahayu',   'siti@example.com',  '$2a$10$oIQRPmtw4yv2Lzpu4B3S4eGYNtR5vBJZhtHNJVyPX/c/uP7fCatpy', 'USER',  'INACTIVE');

-- Two active projects plus one inactive. The inactive one exists so the
-- "timesheets may only reference active projects" rule (FR-TIME-01) can be tested
-- with a project that is real but unusable.
INSERT INTO projects (name, status) VALUES
    ('Apollo Redesign',  'ACTIVE'),
    ('Internal Tools',   'ACTIVE'),
    ('Legacy Migration', 'INACTIVE');
