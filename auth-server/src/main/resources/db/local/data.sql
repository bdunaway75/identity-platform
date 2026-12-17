-- Local development only. Existing records are preserved on subsequent startups.
-- These client settings match the frontend's default local configuration.
INSERT INTO auth.registered_client
    (registered_client_id, client_id, client_id_issued_at, client_name, client_settings, token_settings)
SELECT UUID(), 'identity-platform', CURRENT_TIMESTAMP, 'Local frontend',
       '{"settings.client.require-proof-key":true,"settings.client.require-authorization-consent":false}', '{}'
FROM (VALUES (0))
WHERE NOT EXISTS (SELECT 1 FROM auth.registered_client WHERE client_id = 'identity-platform');

INSERT INTO auth.registered_client_auth_method (id, registered_client_id, client_auth_method)
SELECT UUID(), client.registered_client_id, 'none'
FROM auth.registered_client client
WHERE client.client_id = 'identity-platform'
  AND NOT EXISTS (SELECT 1 FROM auth.registered_client_auth_method existing
                  WHERE existing.registered_client_id = client.registered_client_id AND existing.client_auth_method = 'none');

INSERT INTO auth.registered_client_grant_type (id, registered_client_id, authorization_grant_type)
SELECT UUID(), client.registered_client_id, 'authorization_code'
FROM auth.registered_client client
WHERE client.client_id = 'identity-platform'
  AND NOT EXISTS (SELECT 1 FROM auth.registered_client_grant_type existing
                  WHERE existing.registered_client_id = client.registered_client_id AND existing.authorization_grant_type = 'authorization_code');

INSERT INTO auth.registered_client_redirect_uri (id, registered_client_id, redirect_uri)
SELECT UUID(), client.registered_client_id, 'http://localhost:5173/callback'
FROM auth.registered_client client
WHERE client.client_id = 'identity-platform'
  AND NOT EXISTS (SELECT 1 FROM auth.registered_client_redirect_uri existing
                  WHERE existing.registered_client_id = client.registered_client_id AND existing.redirect_uri = 'http://localhost:5173/callback');

INSERT INTO auth.registered_client_post_logout_redirect_uri (id, registered_client_id, post_logout_redirect_uri)
SELECT UUID(), client.registered_client_id, 'http://localhost:5173/app/login'
FROM auth.registered_client client
WHERE client.client_id = 'identity-platform'
  AND NOT EXISTS (SELECT 1 FROM auth.registered_client_post_logout_redirect_uri existing
                  WHERE existing.registered_client_id = client.registered_client_id AND existing.post_logout_redirect_uri = 'http://localhost:5173/app/login');

INSERT INTO auth.scopes (id, scope)
SELECT UUID(), 'openid'
FROM (VALUES (0))
WHERE NOT EXISTS (SELECT 1 FROM auth.scopes WHERE scope = 'openid');

INSERT INTO auth.registered_client_scopes (registered_client_id, scope_id)
SELECT client.registered_client_id, scope.id
FROM auth.registered_client client CROSS JOIN auth.scopes scope
WHERE client.client_id = 'identity-platform' AND scope.scope = 'openid'
  AND NOT EXISTS (SELECT 1 FROM auth.registered_client_scopes existing
                  WHERE existing.registered_client_id = client.registered_client_id AND existing.scope_id = scope.id);

INSERT INTO auth.authorities (authority_id, registered_client_id, authority_name)
SELECT UUID(), client.registered_client_id, 'ROLE_PLATFORM_USER'
FROM auth.registered_client client
WHERE client.client_id = 'identity-platform'
  AND NOT EXISTS (SELECT 1 FROM auth.authorities existing
                  WHERE existing.registered_client_id = client.registered_client_id AND existing.authority_name = 'ROLE_PLATFORM_USER');

-- Verified local account: local@example.com / LocalDev123!
INSERT INTO auth.platform_user
    (id, provider, email, password_hash, is_verified, is_locked, is_expired,
     is_credentials_expired, created_at, updated_at, user_attributes)
SELECT UUID(), 'INTERNAL', 'local@example.com',
       '$argon2id$v=19$m=65536,t=2,p=1$7uRc/StpT+KI7AMnn6xzJA$Mr4PLCpQomDk7YspvIybs6+7nUWlX2TY0sPq3698b44',
       TRUE, FALSE, FALSE, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, '{}'
FROM (VALUES (0))
WHERE NOT EXISTS (SELECT 1 FROM auth.platform_user WHERE LOWER(email) = 'local@example.com');

INSERT INTO auth.platform_user
    (id, provider, email, password_hash, is_verified, is_locked, is_expired,
     is_credentials_expired, created_at, updated_at, user_attributes)
SELECT UUID(), 'INTERNAL', 'bdunaway@menard-inc.com',
       '$argon2id$v=19$m=65536,t=2,p=1$OxpNVFd3Hai1r5OV5plcwg$OpCuULMCRTSpxVVQbpkOE0Hb0BvMcn2xmYoyFC9o6F0',
       TRUE, FALSE, FALSE, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, '{}'
FROM (VALUES (0))
WHERE NOT EXISTS (SELECT 1 FROM auth.platform_user WHERE LOWER(email) = 'bdunaway@menard-inc.com');

-- Local Google fixture. Real Google sign-in requires the matching email and subject.
INSERT INTO auth.platform_user
    (id, provider, provider_user_id, email, password_hash, is_verified, is_locked, is_expired,
     is_credentials_expired, created_at, updated_at, user_attributes)
SELECT UUID(), 'GOOGLE', 'local-google-user', 'google@example.com', NULL,
       TRUE, FALSE, FALSE, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, '{}'
FROM (VALUES (0))
WHERE NOT EXISTS (SELECT 1 FROM auth.platform_user WHERE LOWER(email) = 'google@example.com');

INSERT INTO auth.platform_user_authorities (user_id, authority_id)
SELECT platform_user.id, authority.authority_id
FROM auth.platform_user platform_user
JOIN auth.authorities authority ON authority.authority_name = 'ROLE_PLATFORM_USER'
JOIN auth.registered_client client ON client.registered_client_id = authority.registered_client_id
WHERE LOWER(platform_user.email) IN ('local@example.com', 'google@example.com', 'bdunaway@menard-inc.com') AND client.client_id = 'identity-platform'
  AND NOT EXISTS (SELECT 1 FROM auth.platform_user_authorities existing
                  WHERE existing.user_id = platform_user.id AND existing.authority_id = authority.authority_id);

-- Local administrator: admin@example.com / LocalDev123!
INSERT INTO auth.authorities (authority_id, registered_client_id, authority_name)
SELECT UUID(), client.registered_client_id, 'ROLE_PLATFORM_ADMIN'
FROM auth.registered_client client
WHERE client.client_id = 'identity-platform'
  AND NOT EXISTS (SELECT 1 FROM auth.authorities existing
                  WHERE existing.registered_client_id = client.registered_client_id AND existing.authority_name = 'ROLE_PLATFORM_ADMIN');

INSERT INTO auth.platform_user
    (id, provider, email, password_hash, is_verified, is_locked, is_expired,
     is_credentials_expired, created_at, updated_at, user_attributes)
SELECT UUID(), 'INTERNAL', 'admin@example.com',
       '$argon2id$v=19$m=65536,t=2,p=1$7uRc/StpT+KI7AMnn6xzJA$Mr4PLCpQomDk7YspvIybs6+7nUWlX2TY0sPq3698b44',
       TRUE, FALSE, FALSE, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, '{}'
FROM (VALUES (0))
WHERE NOT EXISTS (SELECT 1 FROM auth.platform_user WHERE LOWER(email) = 'admin@example.com');

INSERT INTO auth.platform_user_authorities (user_id, authority_id)
SELECT platform_user.id, authority.authority_id
FROM auth.platform_user platform_user
JOIN auth.authorities authority ON authority.authority_name IN ('ROLE_PLATFORM_USER', 'ROLE_PLATFORM_ADMIN')
JOIN auth.registered_client client ON client.registered_client_id = authority.registered_client_id
WHERE LOWER(platform_user.email) = 'admin@example.com' AND client.client_id = 'identity-platform'
  AND NOT EXISTS (SELECT 1 FROM auth.platform_user_authorities existing
                  WHERE existing.user_id = platform_user.id AND existing.authority_id = authority.authority_id);
