# Profile Service

## 1. Overview

The Profile Service manages user profile data stored in Neo4j and maintains a Redis profile cache. It integrates with Kafka for profile-related events and with the file and identity services through Feign clients.

## 2. Configuration / Environment Variables

| Variable | Default / Example | Purpose |
|---|---|---|
| `NEO4J_URI` | `bolt://localhost:7687` (Docker: `bolt://my-neo4j:7687`) | Neo4j connection URI. |
| `NEO4J_USERNAME` | `neo4j` | Neo4j authentication username. |
| `NEO4J_PASSWORD` | Set through the environment; the configured default is intentionally omitted. | Neo4j authentication password. |
| `NEO4J_DATABASE` | `neo4j` (Docker profile) | Neo4j database name. |
| `REDIS_HOST` | `localhost` (Docker: `redis`) | Redis host. |
| `REDIS_PORT` | `6379` | Redis port. |
| `REDIS_USERNAME` | `default` | Redis username. |
| `REDIS_PASSWORD` | Empty | Redis password. |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9094` (Docker: `kafka:9092`) | Kafka bootstrap servers. |
| `FILE_SERVICE_URL` | `http://localhost:8084/file` (Docker: `http://file-service:8080/file`) | Base URL for the file service. |
| `IDENTITY_SERVICE_URL` | `http://localhost:8080/identity` (Docker: `http://identity-service:8080/identity`) | Base URL for the identity service. |
| `JWT_SIGNER_KEY` | Empty | JWT signer key used by the service's JWT configuration. |

## 3. API Endpoints / Events

The default application configuration listens on port `8081` with context path `/profile`; paths below include that context path.

### REST endpoints

| Method | Path | Description |
|---|---|---|
| `GET` | `/profile/users/my-profile` | Get the authenticated user's profile. |
| `PUT` | `/profile/users/my-profile` | Update the authenticated user's profile. |
| `PUT` | `/profile/users/avatar` | Upload and update the authenticated user's avatar. |
| `PUT` | `/profile/users/coverAvatar` | Upload and update the authenticated user's cover image. |
| `GET` | `/profile/users/popular` | Get popular profiles. |
| `GET` | `/profile/users/{username}` | Get a profile by username. |
| `PUT` | `/profile/users/onboarding` | Complete profile onboarding. |
| `GET` | `/profile/users/users` | List all profiles (admin role required). |
| `GET` | `/profile/users/search?keyword={keyword}` | Search profiles. |
| `POST` | `/profile/internal/users` | Create a profile for internal use. |
| `GET` | `/profile/internal/users/{userId}` | Get an internal profile by user ID. |
| `POST` | `/profile/internal/users/profiles` | Get internal profiles for a list of user IDs. |
| `GET` | `/profile/internal/users/username/{username}` | Get an internal profile by username. |

### Kafka events

| Direction | Topic / Event | Payload / Purpose |
|---|---|---|
| Consumes | `user-creation` — `UserCreationEvent` | Uses the event's `userId` and `username` to create or populate a profile username. |
| Publishes | `user-profile-updated-topic` — `UserProfileUpdatedEvent` | Publishes profile changes with user ID, username, first and last names, and avatar URL. |
| Publishes | `user-avatar-updated-topic` — `UserAvatarUpdatedEvent` | Publishes avatar changes with user ID, name, avatar URL, and update timestamp. |

## 4. Local Run & Test

Run these commands from the repository root:

```bash
./mvnw spring-boot:run -pl profile-service
./mvnw test -pl profile-service -am
```

## 5. Notes

- Profile search is limited to 20 results and excludes the authenticated user. Popular profiles are selected from the user's current city when available, otherwise from the most recently created profiles; the authenticated user is excluded.
- Profile updates, onboarding, and media changes publish profile updates and synchronize the cache after transaction commit; initial profile creation synchronizes the cache during the create operation. Completing onboarding also calls the identity service after commit.
- The onboarding request validates name lengths, phone-number format, theme (`light` or `dark`), and maximum lengths for profile text fields.
