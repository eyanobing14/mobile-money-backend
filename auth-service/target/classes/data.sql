-- Script d'initialisation pour créer un admin par défaut
-- Ce script s'exécute automatiquement au démarrage de l'application

-- Insérer un super_admin par défaut si il n'existe pas
INSERT INTO users (phone, username, email, role, password_hash, pin_hash, is_active, created_at, failed_login_attempts)
SELECT 
    '+25700000000',
    'admin',
    'admin@mobilemoney.com',
    'super_admin',
    '$2a$10$92IXUNpkjO0rOQ5byMi.Ye4oKoEa3Ro9llC/.og/at2.uheWG/igi', -- password: "password"
    NULL,
    true,
    NOW(),
    0
WHERE NOT EXISTS (
    SELECT 1 FROM users WHERE username = 'admin' OR role = 'super_admin'
);

-- Insérer un admin normal pour les tests
INSERT INTO users (phone, username, email, role, password_hash, pin_hash, is_active, created_at, failed_login_attempts)
SELECT 
    '+25700000001',
    'admin_test',
    'admin.test@mobilemoney.com',
    'admin',
    '$2a$10$92IXUNpkjO0rOQ5byMi.Ye4oKoEa3Ro9llC/.og/at2.uheWG/igi', -- password: "password"
    NULL,
    true,
    NOW(),
    0
WHERE NOT EXISTS (
    SELECT 1 FROM users WHERE username = 'admin_test'
);