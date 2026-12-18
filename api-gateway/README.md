# API Gateway

## 1. Overview

The API Gateway routes HTTP and Socket.IO traffic to the configured identity, profile, notification, post, file, chat, relation, feed, socket, and admin services. This module has no database configuration; it integrates with the identity service for JWT verification and token introspection.

## 2. Configuration / Environment Variables

| Variable | Default / Example | Purpose |
|---|---|---|
| `server.port` | `8888` | Port used by the gateway. |
| `app.api-prefix` | `/api/v1` | Prefix used by the service routes and aggregated API documentation. |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000` | Allowed CORS origin list. |
| `IDENTITY_SERVICE_URL` | `http://localhost:8080/identity` | Base URL used by the gateway's identity-service client. |
| `JWT_JWK_SET_URI` | `http://localhost:8080/identity/.well-known/jwks.json` | JWK Set URL used to verify JWTs. |
| `app.security.jwt.issuer` | `ntt.com` | Expected JWT issuer; configured as a Spring property with this fallback. |

## 3. API Endpoints / Events

The gateway routes requests matching these paths. Except where noted, the route configuration does not restrict HTTP methods. The `/api/v1` prefix is configurable through `app.api-prefix`; service routes strip the first two path segments before forwarding.

| Method | Path | Description |
|---|---|---|
| Any | `/api/v1/identity/**` | Proxies to the identity service at `http://localhost:8080`. |
| Any | `/api/v1/profile/**` | Proxies to the profile service at `http://localhost:8081`. |
| Any | `/api/v1/notification/**` | Proxies to the notification service at `http://localhost:8082`. |
| Any | `/api/v1/post/**` | Proxies to the post service at `http://localhost:8083`. |
| Any | `/api/v1/file/**` | Proxies to the file service at `http://localhost:8084`. |
| Any | `/api/v1/chat/**` | Proxies to the chat service at `http://localhost:8085`. |
| Any | `/api/v1/relation/**` | Proxies to the relation service at `http://localhost:8086`. |
| Any | `/api/v1/feed/**` | Proxies to the feed service at `http://localhost:8087`. |
| Any | `/api/v1/ws/**` | Proxies to the socket service API at `http://localhost:8089`. |
| Any | `/api/v1/admin/**` | Proxies to the admin service at `http://localhost:8090`. |
| WebSocket | `/socket.io/**` | Proxies Socket.IO traffic to the configured socket-service WebSocket route. |
| GET | `/swagger-ui.html` | Aggregated Swagger UI entry point. |

## 4. Local Run & Test

Run these commands from the repository root:

```bash
./mvnw spring-boot:run -pl api-gateway
./mvnw test -pl api-gateway -am
```

## 5. Notes

- Requests outside the configured public endpoint patterns require a bearer JWT; admin requests may also authenticate using the `ADMIN_TOKEN` cookie. The gateway removes incoming `X-User-Id`, sets `X-Trace-Id`, and adds the verified JWT subject as `X-User-Id`.
- Admin state-changing requests authenticated with the cookie are subject to CSRF protection.
- JWT verification uses RS256 and checks token timestamps and the configured issuer.
- The identity-service client sends token introspection requests to `/auth/introspect`.
