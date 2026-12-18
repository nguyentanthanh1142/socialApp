# Relation Service

## 1. Overview

The Relation Service manages friend requests, relationship states, blocking, contacts, followers, and friend suggestions, storing relation data in MongoDB. It integrates with the Profile Service through OpenFeign and consumes Kafka events to update participant information.

## 2. Configuration / Environment Variables

Defaults below are from `application.yml`; database connection examples omit credentials.

| Variable | Default / Example | Purpose |
|---|---|---|
| `MONGO_URI_RELATION_SERVICE` | MongoDB at `localhost:27017`, database `relation-service` (`authSource=admin`) | MongoDB connection URI. |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9094` | Kafka broker addresses. |
| `PROFILE_SERVICE_URL` | `http://localhost:8081/profile` | Base URL for the Profile Service Feign client. |
| `JWT_JWK_SET_URI` | `http://localhost:8080/identity/.well-known/jwks.json` | URI used to retrieve the JWT signing keys. |
| `JWT_ISSUER` | `ntt.com` | Expected JWT issuer. |
| `JWT_SIGNER_KEY` | Empty | JWT signer key configuration. |

## 3. API Endpoints / Events

REST paths include the `/relation` servlet context path.

| Method | Path | Description |
|---|---|---|
| `POST` | `/relation/pending` | Create a friend request using `participantIds`. |
| `PUT` | `/relation/accept/{relationId}` | Accept a relationship request. |
| `POST` | `/relation/block/{targetUserId}` | Block a user. |
| `POST` | `/relation/unblock/{targetUserId}` | Unblock a user. |
| `POST` | `/relation/unfriend/{targetUserId}` | Remove an accepted friendship. |
| `POST` | `/relation/cancel/{targetUserId}` | Cancel the current user's pending request. |
| `GET` | `/relation/status/{targetUserId}` | Get the current user's relationship status and available actions for a user. |
| `PUT` | `/relation/refuse/{relationId}` | Reject a relationship request. |
| `DELETE` | `/relation/dismiss-suggestion/{targetUserId}` | Dismiss a friend suggestion. |
| `GET` | `/relation/friends-suggestion` | List friend suggestions. |
| `GET` | `/relation/my-friends` | List the current user's accepted friendships. |
| `GET` | `/relation/my-friend-requests` | List incoming pending friend requests. |
| `GET` | `/relation/followers/{userId}` | List accepted relation participant IDs for the specified user. |
| `GET` | `/relation/contact` | Return a page of accepted contacts. |
| `GET` | `/relation/internal/relation?viewerId={viewerId}&targetId={targetId}` | Get relationship status for the supplied viewer and target IDs. |

| Direction | Topic / Event | Payload / Purpose |
|---|---|---|
| Consumed (Kafka) | `user-avatar-updated-topic` | Updates the matching participant's avatar URL in conversation documents. |
| Consumed (Kafka) | `recovery-fallback-username-topic` | Updates the matching participant's username in relation records. |

## 4. Local Run & Test

Run these commands from the repository root:

```bash
./mvnw spring-boot:run -pl relation-service
./mvnw test -pl relation-service -am
```

## 5. Notes

- The default application configuration listens on port `8086` with servlet context path `/relation`. The Docker configuration uses port `8080`.
- Friend suggestions use mutual-friend relationships when available and otherwise request popular profiles from the Profile Service.
