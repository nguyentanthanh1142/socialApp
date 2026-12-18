# Identity Service

## Overview

The Identity Service manages authentication, users, roles, and permissions, persisting identity data in MySQL and using Redis for token and verification state. It integrates with Kafka for notification and user-creation events and uses Feign clients for the profile service and Google OAuth/user-info endpoints.

## Configuration / Environment Variables

| Variable | Default / Example | Purpose |
|---|---|---|
| `DBMS_CONNECTION` | `jdbc:mysql://localhost:3306/identity_db` | MySQL JDBC connection URL. |
| `MYSQL_USERNAME` | `root` | MySQL database username. |
| `MYSQL_PASSWORD` | Set in the environment; do not rely on the bundled fallback. | MySQL database password. |
| `REDIS_HOST` | Required | Redis host. |
| `REDIS_PORT` | Required | Redis port. |
| `REDIS_USERNAME` | `default` | Redis username. |
| `REDIS_PASSWORD` | Required | Redis password. |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9094` | Kafka bootstrap servers. |
| `CLIENT_ID` | Required | OAuth client ID for outbound authentication. |
| `SECRET_KEY` | Required | OAuth client secret for outbound authentication. |
| `AUTH_REDIRECT_URL` | `http://localhost:3000/authenticated` | OAuth redirect URL. |
| `JWT_SIGNER_KEY` | Required | JWT signer key configuration. |
| `PROFILE_SERVICE_URL` | `http://localhost:8081/profile` | Base URL for the profile service Feign client. |
| `VERIFY_EMAIL_URL` | `http://localhost:8888/api/v1/identity/auth/verify` | Verification URL included in email links. |
| `FRONTEND_URL` | `http://localhost:3000` | Frontend URL configuration. |
| `SEEDER_SECRET_KEY` | Set a secret value in the environment. | Secret used by the user-seeding operation. |
| `APP_SECURITY_SEED_USERS_ENABLED` | `false` | Enables or disables security seed-user configuration. |

## API Endpoints / Events

All REST paths below include the configured `/identity` context path.

### REST endpoints

| Method | Path | Description |
|---|---|---|
| `POST` | `/identity/auth/outbound/authentication` | Completes outbound authentication using an authorization code. |
| `POST` | `/identity/auth/token` | Authenticates with credentials and returns authentication data. |
| `POST` | `/identity/auth/introspect` | Introspects a token. |
| `POST` | `/identity/auth/logout` | Logs out and invalidates the supplied token. |
| `POST` | `/identity/auth/refresh` | Refreshes authentication tokens. |
| `GET` | `/identity/auth/verify` | Verifies an email token and redirects to the frontend login page. |
| `GET` | `/identity/auth/check-auth` | Checks the current authentication. |
| `POST` | `/identity/auth/resend-verification` | Resends an email verification message. |
| `POST` | `/identity/auth/registration` | Registers a user. |
| `GET` | `/identity/auth/test-delay` | Returns a delayed response (15 seconds). |
| `POST` | `/identity/auth/seed-users` | Seeds a user; accepts the `X-Seeder-Key` header. |
| `POST` | `/identity/users` | Returns the user list. |
| `GET` | `/identity/users/{userId}` | Gets a user by ID. |
| `PUT` | `/identity/users/{userId}` | Updates a user. |
| `DELETE` | `/identity/users/{userId}` | Deletes a user. |
| `GET` | `/identity/users/myInfo` | Gets the current user's information. |
| `PUT` | `/identity/users/me/complete-onboarding` | Marks onboarding complete for the current user. |
| `GET` | `/identity/internal/admin/users` | Gets a paginated user list (`page` defaults to `1`, `size` to `10`). |
| `GET` | `/identity/internal/admin/users/stats` | Gets user statistics. |
| `GET` | `/identity/internal/admin/users/{userId}` | Gets a user by ID for administration. |
| `PATCH` | `/identity/internal/admin/users/{userId}/status` | Updates a user's status. |
| `POST` | `/identity/roles` | Creates a role. |
| `GET` | `/identity/roles` | Lists roles. |
| `DELETE` | `/identity/roles/{role}` | Deletes a role. |
| `POST` | `/identity/permissions` | Creates a permission. |
| `GET` | `/identity/permissions` | Lists permissions. |
| `DELETE` | `/identity/permissions/{permission}` | Deletes a permission. |
| `GET` | `/identity/.well-known/jwks.json` | Returns the JSON Web Key Set. |

### Kafka events

| Direction | Topic / Event | Payload / Purpose |
|---|---|---|
| Outgoing | `notification-delivery` (`NotificationEvent`) | Sends a welcome-email notification with recipient, subject, template code, and template parameters. |
| Outgoing | `user-creation` (`UserCreationEvent`) | Publishes the created user's ID and username. |

## Local Run & Test

Run these commands from the repository root:

```bash
./mvnw spring-boot:run -pl identity-service
./mvnw test -pl identity-service -am
```

## Notes

- The service listens on port `8080` and uses the `/identity` servlet context path.
