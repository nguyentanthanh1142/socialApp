# feed-ai-service

## Overview

`feed-ai-service` processes social feed posts for AI-generated topic tagging and toxicity classification, and can expose an optional Gemini chat endpoint. It uses Redis for tag results, distributed rate limiting, cooldown state, retry queues, and dead-letter storage; no SQL or document database is configured in this module. Kafka supplies post lifecycle events, while Gemini is accessed through the Spring AI OpenAI-compatible chat integration.

## Configuration / Environment Variables

| Variable | Default / Example | Purpose |
|---|---|---|
| `GEMINI_KEY` | No default | API key used by the Gemini OpenAI-compatible chat client. |
| `GEMINI_MODEL` | `gemini-3.1-flash-lite` | Gemini model used for chat and post tagging. |
| `REDIS_HOST` | No default | Redis host. |
| `REDIS_PORT` | No default | Redis port. |
| `REDIS_USERNAME` | `default` | Redis username used by Spring Data Redis and Redisson. |
| `REDIS_PASSWORD` | No default | Redis password; when blank, Redisson authentication is not configured. |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9094` | Kafka bootstrap server addresses. |
| `AI_TIMEOUT_SECONDS` | `15` | Maximum seconds to wait for an AI tagging response. |
| `AI_CHAT_ENDPOINT_ENABLED` | `false` | Enables the `/chat` REST endpoint when set to `true`. |
| `AI_RPM` | `10` | Global Gemini requests-per-minute capacity. |
| `app.ai.retry.max-attempts` | `3` | Maximum retry attempts before a task is exhausted. |
| `app.ai.retry.rate-limit-delay` | `45s` | Retry delay after a rate-limit response. |
| `app.ai.retry.transient-delay` | `20s` | Retry delay after a timeout or transient AI failure. |
| `app.ai.retry.visibility-timeout` | `2m` | Time before a claimed retry task is returned to the delay queue. |
| `app.ai.retry.batch-size` | `3` | Maximum retry tasks claimed per scheduled run. |
| `app.ai.retry.task-ttl` | `1d` | Redis TTL for retry task details. |
| `app.ai.retry.poll-interval-ms` | `5000` | Retry worker polling interval in milliseconds. |

The configured HTTP port is `8088`. Redis SSL is enabled in `application.yml`; Kafka consumers use group `feed-ai-service`, start from the earliest offset, and consume string keys and values.

## API Endpoints / Events

### REST Endpoints

| Method | Path | Description |
|---|---|---|
| `POST` | `/chat` | Sends `ChatRequest.message` to Gemini and returns the generated text. This endpoint exists only when `AI_CHAT_ENDPOINT_ENABLED=true`. |

### Kafka Events

| Direction | Topic / Event | Payload / Purpose |
|---|---|---|
| Inbound | `post-created` | JSON `PostEventMessage` (`postId`, `userId`, `content`, `privacy`) to tag a newly created post. |
| Inbound | `post-updated` | JSON `PostEventMessage` (`postId`, `userId`, `content`, `privacy`) to retag an updated post. |
| Inbound | `post-deleted` | JSON `PostEventMessage` (`postId`, optional other fields) to cancel retries and delete cached tags. |
| Outbound | `<source-topic>.DLT` | Failed Kafka records are published to a dead-letter topic named after the source topic. |

## Local Run & Test

```bash
./mvnw spring-boot:run -pl feed-ai-service
./mvnw test -pl feed-ai-service -am
```

## Notes

- Private posts and posts with blank content are stored as fallback tags (`other`, `toxic=false`) instead of being sent to Gemini.
- Post content sent to Gemini is truncated to 1,000 characters, and generated topics are limited to three allowed values.
- Tag results are cached in Redis under `post:ai:<postId>` for 30 days.
- Retry tasks are de-duplicated by `postId`; a new post event cancels pending work for that post.
- Records that fail JSON deserialization or lack `postId` are not retried and are sent to the Kafka dead-letter topic.
