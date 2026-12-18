# Socket Service

## 1. Overview

`socket-service` provides real-time chat, notification, typing, and user-presence updates over Socket.IO. It is configured with MongoDB for chat-service data and Redis for presence tracking, consumes Kafka events, and integrates with the configured profile and identity services.

## 2. Configuration / Environment Variables

| Variable | Default / Example | Purpose |
|---|---|---|
| `MONGO_URI_CHAT_SERVICE` | Configured fallback (credentials omitted) | MongoDB connection URI for chat-service data. |
| `REDIS_HOST` | Required | Redis host for presence and session tracking. |
| `REDIS_PORT` | Required | Redis port. |
| `REDIS_USERNAME` | `default` | Redis username. |
| `REDIS_PASSWORD` | Required; not documented here | Redis password. |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9094` | Kafka broker addresses. |
| `PROFILE_SERVICE_URL` | `http://localhost:8081/profile` | Profile service URL. |
| `IDENTITY_SERVICE_URL` | `http://localhost:8080/identity` | Identity service URL used for token introspection. |
| `JWT_SERVICE_KEY` | Required; not documented here | JWT service key. |

## 3. API Endpoints / Events

### REST

The service listens on port `8089` with context path `/ws`.

| Method | Path | Description |
|---|---|---|
| `POST` | `/ws/presence/batch` | Accepts a JSON array of user IDs and returns their presence status and last-seen values. |

### Socket.IO events

| Direction | Topic / Event | Payload / Purpose |
|---|---|---|
| Client → server | `join_room` | `{ "conversationId": "..." }`; joins the conversation room. |
| Client → server | `typing_start` | `{ "conversationId": "...", "isTyping": true }`; relays typing status to other clients in the room. |
| Server → client | `user_typing` | `{ "conversationId": "...", "isTyping": true }`; typing update from another client. |
| Server → clients | `user_presence_changed` | Presence object containing `userId`, `status`, and `lastSeen`. |
| Server → client | `chat_message` | Serialized chat event delivered to connected participant sessions; payload includes the `me` flag for the recipient. |
| Server → client | `notification_message` | Serialized notification event delivered to the recipient's connected sessions. |

### Kafka events

| Direction | Topic / Event | Payload / Purpose |
|---|---|---|
| Kafka → service | `chat-topic` | `ChatMessageEvent`; relayed to connected chat participants as `chat_message`. |
| Kafka → service | `notification-created` | `DomainNotificationEvent`; relayed to the user's connected sessions as `notification_message`. |

## 4. Local Run & Test

Run these commands from the repository root:

```bash
./mvnw spring-boot:run -pl socket-service
./mvnw test -pl socket-service -am
```

## 5. Notes

- Socket.IO connections are disconnected if token introspection fails or does not return a user ID. The token can be supplied through the Socket.IO auth token, the `Authorization` header, or the `token` query parameter.
- A client may join a conversation room before asynchronous token introspection completes; the join is deferred until the user is resolved. Room membership is not validated by this service before joining.
- Redis connections are configured with SSL enabled. Kafka JSON deserialization trusts all packages (`spring.json.trusted.packages: "*"`) in the current configuration.
