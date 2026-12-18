# Notification Service

## 1. Overview

The Notification Service stores user notifications in MongoDB and uses Redis to cache post and profile data. It consumes and publishes Kafka events, calls the post and profile services and the Brevo email API through Feign clients, and provides a SockJS/STOMP endpoint.

## 2. Configuration / Environment Variables

| Variable | Default / Example | Purpose |
|---|---|---|
| `REDIS_HOST` | Required in the local configuration; `redis` in Docker | Redis host |
| `REDIS_PORT` | Required in the local configuration; `6379` in Docker | Redis port |
| `REDIS_USERNAME` | `default` | Redis username |
| `REDIS_PASSWORD` | Required by the local configuration | Redis password |
| `MONGO_URI_NOTIFICATION_SERVICE` | YAML default is redacted; Docker config uses `my-mongo` | MongoDB connection URI |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9094`; `kafka:9092` in Docker | Kafka bootstrap servers |
| `EMAIL_SERVICE_URL` | `https://api.brevo.com` | Brevo API base URL |
| `BREVO_API_KEY` | Required; no default | Brevo API credential |
| `NOTIFICATION_SENDER_NAME` | YAML-defined default | Sender display name |
| `NOTIFICATION_SENDER_EMAIL` | YAML-defined default | Sender email address |
| `WELCOME_TEMPLATE_ID` | `2` | Brevo welcome-email template identifier |
| `POST_SERVICE_URL` | `http://localhost:8083/post`; `http://post-service:8080/post` in Docker | Post service base URL |
| `PROFILE_SERVICE_URL` | `http://localhost:8081/profile`; `http://profile-service:8080/profile` in Docker | Profile service base URL |
| `JWT_SERVICE_KEY` | Required; no default | `jwt.serviceKey` configuration |

## 3. API Endpoints / Events

REST paths include the configured `/notification` context path.

### REST

| Method | Path | Description |
|---|---|---|
| `GET` | `/notification/notifications?page=1&size=10` | Get the current user's notifications, paginated (page defaults to `1`, size to `10`). |
| `GET` | `/notification/unread-count` | Get the current user's unread notification count. |
| `POST` | `/notification/mark-as-read` | Mark the current user's unread notifications as read. |
| `POST` | `/notification/email/send` | Send an email using the configured provider. |

### Kafka

| Direction | Topic / Event | Payload / Purpose |
|---|---|---|
| Inbound | `notification-delivery` | `NotificationEvent`; sends the requested templated email to its recipient. |
| Inbound | `post-liked` | `DomainNotificationEvent`; creates a like notification. |
| Inbound | `post-commented` | `DomainNotificationEvent`; creates a comment notification. |
| Outbound | `notification-created` | Publishes the domain event when a new like or comment notification is saved; duplicate notifications are not published. |

### WebSocket

| Direction | Topic / Event | Payload / Purpose |
|---|---|---|
| Connection | `/notification/ws` (SockJS/STOMP) | Configured STOMP connection endpoint. Broker destinations use `/topic`; application destinations use `/app`. |

## 4. Local Run & Test

Run these commands from the repository root:

```bash
./mvnw spring-boot:run -pl notification-service
./mvnw test -pl notification-service -am
```

## 5. Notes

- Notification endpoints require authentication; `/notification/email/send` is configured as a public endpoint.
- Notifications are deduplicated by post, recipient user, actor, and notification type.
- Post cache entries expire after 30 minutes; user-profile cache entries expire after 6 hours.
