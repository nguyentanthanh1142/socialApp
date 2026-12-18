# Post Service

## 1. Overview

The Post Service manages posts, comments, and likes, storing post and comment data in MongoDB and using Redis for post-like state. It publishes post and like events to Kafka and uses Feign clients to integrate with the Profile and File services.

## 2. Configuration / Environment Variables

| Variable | Default / Example | Purpose |
|---|---|---|
| `JWT_JWK_SET_URI` | `http://localhost:8080/identity/.well-known/jwks.json` | JWKS endpoint used to validate resource-server JWTs. |
| `JWT_SERVICE_KEY` | Required; no default | Service JWT key. |
| `MONGO_URI_POST_SERVICE` | `localhost:27017/post-service?authSource=admin` (`application.yaml`); `my-mongo:27017/post-service?authSource=admin` (`application-docker.yaml`); credentials redacted | MongoDB connection URI. |
| `REDIS_HOST` | `localhost` (`application.yaml`); `redis` (`application-docker.yaml`) | Redis host. |
| `REDIS_PORT` | No default in `application.yaml`; `6379` in `application-docker.yaml` | Redis port. |
| `REDIS_USERNAME` | `default` in `application.yaml` | Redis username. |
| `REDIS_PASSWORD` | Required in `application.yaml`; no default | Redis password. |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9094` (`application.yaml`); `kafka:9092` (`application-docker.yaml`) | Kafka bootstrap servers. |
| `PROFILE_SERVICE_URL` | `http://localhost:8081/profile` (`application.yaml`); `http://profile-service:8080/profile` (`application-docker.yaml`) | Base URL for the Profile service Feign client. |
| `FILE_SERVICE_URL` | `http://localhost:8084/file` (`application.yaml`); `http://file-service:8080/file` (`application-docker.yaml`) | Base URL for the File service Feign client. |

## 3. API Endpoints / Events

The application context path is `/post`.

### REST endpoints

| Method | Path | Description |
|---|---|---|
| `POST` | `/post` | Create a post; accepts multipart form data. |
| `GET` | `/post/my-posts` | Get the current user's posts (`page` defaults to `1`, `size` to `10`). |
| `POST` | `/post/{postId}/like` | Toggle the current user's like on a post and return its like count. |
| `GET` | `/post/{postId}` | Get a post by ID. |
| `PUT` | `/post/{postId}` | Update a post; accepts multipart form data. |
| `DELETE` | `/post/{postId}` | Delete the current user's post. |
| `GET` | `/post/{username}/posts` | Get a user's posts using an optional `checkpoint` and `size` (defaults to `10`). |
| `GET` | `/post/comments/posts/{postId}` | Get top-level comments for a post (`page` defaults to `0`, `size` to `10`). |
| `GET` | `/post/comments/post/{postId}` | Alias for the top-level comments endpoint. |
| `GET` | `/post/comments/{commentId}/replies` | Get replies to a comment (`page` defaults to `0`, `size` to `10`). |
| `POST` | `/post/comments` | Create a comment; accepts form data. |
| `PUT` | `/post/comments/{commentId}` | Update a comment. |
| `DELETE` | `/post/comments/{commentId}` | Delete a comment. |
| `POST` | `/post/comments/{commentId}/like` | Toggle a like on a comment. |
| `GET` | `/post/internal/admin/posts` | List posts for administration; `includeDeleted` defaults to `true`. |
| `GET` | `/post/internal/admin/posts/stats` | Get total, active, and deleted post counts. |
| `DELETE` | `/post/internal/admin/posts/{postId}` | Soft-delete a post; requires the `ADMIN` role. |

### Kafka events

| Direction | Topic / Event | Payload / Purpose |
|---|---|---|
| Outbound | `post-created` | `PostCreatedEvent` published when a post is created. |
| Outbound | `post-updated` | `PostUpdatedEvent` published when a post is updated or a comment changes the post's comment count. |
| Outbound | `post-deleted` | `PostDeletedEvent` published when a post is deleted. |
| Outbound | `post-liked` | `DomainNotificationEvent` published when a post is liked. |

## 4. Local Run & Test

Run these commands from the repository root:

```bash
./mvnw spring-boot:run -pl post-service
./mvnw test -pl post-service -am
```

## 5. Notes

- The service uses MongoDB for post/comment persistence; Redis holds post likes and the service synchronizes tracked likes to MongoDB every five minutes.
- The default application configuration listens on port `8083`; `application-docker.yaml` specifies port `8080`. Both use the `/post` context path.
- Post multipart requests are limited to `50MB` per file and `200MB` per request. Comment video uploads are additionally limited to `25MB`.
- Admin post listing, statistics, and soft deletion are protected by the `ADMIN` role.
