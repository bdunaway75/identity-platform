Activate the embedded local database by setting the environment variable
`SPRING_PROFILES_ACTIVE=local` before starting the application.

For example, in PowerShell:

```powershell
$env:SPRING_PROFILES_ACTIVE = 'local'
```

Start the application using your usual IDE run configuration or Spring Boot command.
HSQLDB runs in memory inside the application. Data resets on each application
restart, and the local seed SQL runs again.

The local profile uses Hibernate to create and update the schema from the existing
entities. It does not use `create-drop` or run the PostgreSQL schema scripts.
After Hibernate updates the schema, Spring runs `src/main/resources/db/local/data.sql`.
It seeds the public `identity-platform` OAuth client with PKCE, the `openid` scope,
`http://localhost:5173/callback`, and the logout URL `http://localhost:5173/app/login`.
It also seeds `FREE`, `BASIC`, and `PRO` tiers with example development limits and
prices. Repeated startups do not duplicate records or overwrite existing values.
A verified local account is also created: `local@example.com` with password
`LocalDev123!`. It has the `FREE` tier and `ROLE_PLATFORM_USER`, so you can log in
without waiting for a verification email. Existing accounts and passwords are
not overwritten by the seed script.

Edit that SQL file if your local client ID, frontend address, or tier defaults
differ. The supplied Stripe price IDs are applied to tiers whose `price_id` is
empty. Prices must belong to the same Stripe account and test/live environment
as your API key. This seed file runs only under
the local profile, not against the normal PostgreSQL configuration.

Unset `SPRING_PROFILES_ACTIVE`, or select another profile, to use the existing
PostgreSQL configuration. Explicit `SPRING_DATASOURCE_*` environment variables
override profile settings; unset those when using the embedded database.

Other application settings and services, including Redis and Stripe, still use
the existing environment configuration.

Local environment user credentials 
-email: local@example.com
-password: LocalDev123!

Admin:
-email: admin@example.com
-password: LocalDev123!

Stripe Testing environment card detail

-Number: 4242 4242 4242 4242
-Expiry: 12/30
-CVC: 123
-Name: anything
-ZIP: 12345
