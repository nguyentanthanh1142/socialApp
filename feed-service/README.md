# Feed Service

## 1. Overview

Feed Service builds and serves personalized post feeds, using Redis for feed indexes, post/profile caches, read state, and ranking data; no relational database is configured in this module. It consumes post lifecycle events from Kafka and uses Feign clients to retrieve follower relationships, profiles, and posts from their respective services.

## 2. Configuration / Environment Variables

| Variable | Default / Example | Purpose |
|---|---|---|
| `REDIS_HOST` | Required by the default configuration; `redis` in `application-docker.yml` | Redis host. |
| `REDIS_PORT` | Required by the default configuration; `6379` in `application-docker.yml` | Redis port. |
| `REDIS_USERNAME` | `default` | Redis username. |
| `REDIS_PASSWORD` | Not set by default; empty in `application-docker.yml` | Redis password. |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9094`; `kafka:9092` in `application-docker.yml` | Kafka consumer bootstrap servers. |
| `RELATION_SERVICE_URL` | `http://localhost:8086/relation`; `http://relation-service:8080/relation` in `application-docker.yml` | Base URL for the relation-service Feign client. |
| `PROFILE_SERVICE_URL` | `http://localhost:8081/profile`; `http://profile-service:8080/profile` in `application-docker.yml` | Base URL for the profile-service Feign client. |
| `POST_SERVICE_URL` | `http://localhost:8083/post`; `http://post-service:8080/post` in `application-docker.yml` | Base URL for the post-service Feign client. |
| `JWT_SIGNER_KEY` | Required; no default is configured | JWT signer key used by the service configuration. |

## 3. API Endpoints / Events

The default server port is `8087`; the context path is `/feed`. The Docker configuration sets the port to `8080` and uses the same context path.

### REST endpoints

| Method | Path | Description |
|---|---|---|
| `GET` | `/feed/my-feed` | Returns the current user's feed. Optional query parameters: `checkpoint`, `size` (default `20`), and `sort` (default `recent`; `smart` enables ranking). |
| `POST` | `/feed/read` | Marks the post IDs in the request body (a JSON string array) as read. |
| `POST` | `/feed/checkpoint?lastPostId={id}` | Updates the current user's feed checkpoint using the specified post ID. |

### Kafka events

| Direction | Topic / Event | Payload / Purpose |
|---|---|---|
| Consumed | `post-created` / `PostCreatedEvent` | Post ID, user ID, creation time, files, content, and privacy are used to cache the post and distribute it to feeds. |
| Consumed | `post-updated` / `PostUpdatedEvent` | Updated post details and comment count refresh the cached post and feed distribution. |
| Consumed | `post-deleted` / `PostDeletedEvent` | Post ID and user ID remove the post from Redis feeds and its post cache. |

## 4. Local Run & Test

Run these commands from the repository root. Set required Redis and JWT configuration before starting the service.

```bash
./mvnw spring-boot:run -pl feed-service
./mvnw test -pl feed-service -am
```

## 5. Notes

- Feed entries are stored in Redis sorted sets and capped at 1,000 per user. Post and profile cache entries use 30-minute TTLs when loaded by the cache services; post-event cache writes use a 30-day TTL.
- Read markers expire after seven days. The `smart` feed sort ranks posts using recency, likes, and cached topic interests; other sort values use the feed's chronological ordering.
- The event listeners validate that `userId` and `postId` are present before processing events.
