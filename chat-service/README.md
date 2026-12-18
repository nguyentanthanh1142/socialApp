# Chat Service

## 1. Overview

The chat service manages direct conversations and messages, persisting them in MongoDB. It retrieves profile data through the profile service using OpenFeign and publishes new-message events to Kafka.

## 2. Configuration / Environment Variables

| Variable | Default / Example | Purpose |
|---|---|---|
| `MONGO_URI_CHAT_SERVICE` | Set explicitly; the configured fallback is masked in `application.yaml`. | MongoDB connection URI for chat data. |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9094` | Kafka bootstrap servers. |
| `PROFILE_SERVICE_URL` | `http://localhost:8081/profile` | Base URL for the profile service. |
| `IDENTITY_SERVICE_URL` | `http://localhost:8080/identity` | Base URL for the identity service. |
| `JWT_SERVICE_KEY` | Required; no default is configured. | Service key used for JWT validation. |

## 3. API Endpoints / Events

All REST paths use the `/chat` context path.

| Method | Path | Description |
|---|---|---|
| `POST` | `/chat/messages/create` | Create a message in an existing conversation, or create/find a direct conversation using `recipientId`. |
| `GET` | `/chat/messages/get?conversationId={id}` | Retrieve messages for a conversation the current user participates in. |
| `POST` | `/chat/conversations/create` | Create or retrieve a direct conversation for the supplied participant. |
| `GET` | `/chat/conversations/my-conversations` | List conversations for the current user. |
| `POST` | `/chat/conversations/create-or-get` | Create or retrieve a direct conversation for the supplied participant. |

| Direction | Topic / Event | Payload / Purpose |
|---|---|---|
| Publish | Kafka topic `chat-topic` | `ChatMessageEvent` containing the conversation ID, participant IDs, and message payload. |

## 4. Local Run & Test

Run these commands from the repository root:

```bash
./mvnw spring-boot:run -pl chat-service
./mvnw test -pl chat-service -am
```

## 5. Notes

- Conversation creation currently uses the first `participantIds` entry; the request requires a non-empty list.
- Message requests require a non-blank `message`.
- The `/conversations/create` and `/conversations/create-or-get` endpoints both delegate to the same create-or-get behavior.
- Messages are returned in descending `createdDate` order.
