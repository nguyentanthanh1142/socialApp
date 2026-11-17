# Social App System Architecture

## Overview

This document describes the architecture of the social-app microservices system, including services, ports, databases, communication patterns, Kafka topics, and request flows.

---

## 1. Services, Ports, and Infrastructure

### Application Services

| Service | Host Port | Container Port | Database/Cache/Queue | Purpose |
|---------|-----------|----------------|---------------------|---------|
| **nginx-frontend** | 3000 | 80 | None | React frontend serving |
| **api-gateway** | 8888 | 8080 | None | API Gateway for routing |
| **identity-service** | 8080 | 8080 | MySQL, Kafka | Authentication & user management |
| **post-service** | 8083 | 8080 | MongoDB, Kafka | Post creation & management |
| **profile-service** | 8081 | 8080 | Neo4j, Kafka | User profiles & social graph |
| **file-service** | 8084 | 8080 | MongoDB, Kafka | File upload & management (Cloudinary) |
| **chat-service** | 8085 | 8080 | MongoDB, Redis | Chat messages & conversations |
| **socket-service** | 8999 | 8999 | MongoDB, Redis, Kafka | Real-time WebSocket (Socket.IO) |
| **admin-service** | 8090 | 8080 | MongoDB | Admin panel & user management |
| **relation-service** | 8086 | 8080 | MongoDB, Kafka | Friend requests, friendships, blocking, suggestions |
| **feed-service** | 8087 | 8080 | Redis, Kafka | Feed aggregation & caching |

### Infrastructure Services

| Service | Host Port | Container Port | Purpose |
|---------|-----------|----------------|---------|
| **MySQL** | 3306 | 3306 | Relational database for identity-service |
| **MongoDB** | 27017 | 27017 | Document database for multiple services |
| **Neo4j** | 7474, 7687 | 7474, 7687 | Graph database for profile-service |
| **Redis** | 6379 | 6379 | Cache for chat-service, socket-service, feed-service |
| **Kafka** | 9092, 9094 | 9092 | Event streaming platform |
| **Zookeeper** | 2181 | 2181 | Kafka coordination |
| **Kafka UI** | 9000 | 8080 | Kafka management UI |

---

## 2. Service-to-Service Communication

### 2.1 REST/Feign Client Communication

| Caller Service | Target Service | Purpose |
|----------------|----------------|---------|
| **admin-service** | identity-service | User management, stats, status updates |
| **admin-service** | post-service | Post management, stats, deletion |
| **chat-service** | identity-service | Token introspection |
| **chat-service** | profile-service | Get user profiles for chat participants |
| **feed-service** | post-service | Get post details |
| **feed-service** | profile-service | Get user profiles |
| **feed-service** | relation-service | Get friend (ACCEPTED) list for feed fan-out |
| **identity-service** | profile-service | Create user profile on registration |
| **identity-service** | Google OAuth (external) | OAuth token exchange, user info |
| **notification-service** | profile-service | Get user profiles |
| **notification-service** | post-service | Get post details |
| **notification-service** | Email Service (external) | Send email notifications |
| **post-service** | file-service | Upload media files |
| **post-service** | profile-service | Get author profiles |
| **profile-service** | file-service | Upload avatar files |
| **profile-service** | identity-service | Complete onboarding |
| **relation-service** | profile-service | Get user profiles, popular users |
| **socket-service** | identity-service | Token introspection |

### 2.2 Kafka Event Communication

**Producers (Services that produce events):**

| Service | Topics Produced |
|---------|-----------------|
| **identity-service** | `notification-delivery`, `user-creation` |
| **post-service** | `post-created`, `post-updated`, `post-deleted`, `post-liked` |
| **file-service** | `file-uploaded-topic`, `file-deleted-topic` |
| **profile-service** | `user-avatar-updated-topic`, `recovery-fallback-username-topic` |
| **chat-service** | `chat-topic` |
| **notification-service** | `notification-created` |

**Consumers (Services that consume events):**

| Service | Topics Consumed |
|---------|-----------------|
| **feed-service** | `post-created`, `post-updated`, `post-deleted` |
| **notification-service** | `notification-delivery`, `post-liked`, `post-commented` |
| **relation-service** | `user-avatar-updated-topic`, `recovery-fallback-username-topic` |
| **profile-service** | `user-creation` |
| **socket-service** | `chat-topic`, `notification-created` |

### 2.3 WebSocket Communication

| Service | Protocol | Purpose |
|---------|-----------|---------|
| **socket-service** | Socket.IO (ws://localhost:8999) | Real-time chat messages, notifications |
| **Frontend** | Socket.IO Client | Connects to socket-service for live updates |

---

## 3. Kafka Topics

| Topic | Producer | Consumer(s) | Purpose |
|-------|----------|-------------|---------|
| `file-uploaded-topic` | file-service | - | File upload event |
| `file-deleted-topic` | file-service | - | File deletion event |
| `chat-topic` | chat-service | socket-service | Chat message events for real-time delivery |
| `post-created` | post-service | feed-service | New post created - triggers feed update |
| `post-updated` | post-service | feed-service | Post updated - triggers feed cache update |
| `post-deleted` | post-service | feed-service | Post deleted - triggers feed cleanup |
| `post-liked` | post-service | notification-service | Post liked - triggers notification |
| `post-commented` | - | notification-service | Post commented - triggers notification |
| `notification-delivery` | identity-service | notification-service | Email notification delivery |
| `user-avatar-updated-topic` | profile-service | relation-service | Avatar updated - sync to conversations |
| `notification-created` | notification-service | socket-service | Notification created - real-time push |
| `user-creation` | identity-service | profile-service | New user created - trigger profile creation |
| `recovery-fallback-username-topic` | profile-service | relation-service | Username recovery - fix fallback usernames |

---

## 4. API Gateway Request Flow

### 4.1 Gateway Configuration

**Gateway Port:** 8888 (host), 8080 (container)

**API Prefix:** `/api/v1`

### 4.2 Route Definitions

| Route Pattern | Target Service | Target URL | Strip Prefix |
|---------------|----------------|------------|--------------|
| `/api/v1/identity/**` | identity-service | http://identity-service:8080/identity | 2 |
| `/api/v1/profile/**` | profile-service | http://profile-service:8080/profile | 2 |
| `/api/v1/notification/**` | notification-service | http://notification-service:8080/notification | 2 |
| `/api/v1/post/**` | post-service | http://post-service:8080/post | 2 |
| `/api/v1/file/**` | file-service | http://file-service:8080/file | 2 |
| `/api/v1/chat/**` | chat-service | http://chat-service:8080/chat | 2 |
| `/api/v1/relation/**` | relation-service | http://relation-service:8080/relation | 2 |
| `/api/v1/feed/**` | feed-service | http://feed-service:8087/feed | 2 |
| `/api/v1/admin/**` | admin-service | http://admin-service:8080/admin | 2 |
| `/socket.io/**` | socket-service | ws://socket-service:8999 | 0 (WebSocket) |
| `/api/v1/ws/**` | socket-service | http://socket-service:8089/ws | 2 |

### 4.3 Request Flow Example

**Example: Creating a Post**

1. **Client** → `POST http://localhost:8888/api/v1/post/posts`
2. **API Gateway** receives request at `/api/v1/post/posts`
3. **Gateway** matches route `identity_service` with predicate `Path=/api/v1/post/**`
4. **Gateway** strips prefix (removes `/api/v1/post`)
5. **Gateway** forwards to `http://post-service:8080/post/posts`
6. **Post-service** processes request and returns response
7. **Gateway** returns response to client

**Example: WebSocket Connection**

1. **Client** → Connects to `ws://localhost:8888/socket.io/`
2. **API Gateway** matches route `socket_io_service` with predicate `Path=/socket.io/**`
3. **Gateway** upgrades connection to WebSocket
4. **Gateway** proxies to `ws://socket-service:8999`
5. **Socket-service** handles real-time communication

---

## 5. Architecture Diagram

```mermaid
graph TB
    subgraph "Client Layer"
        FE[Frontend<br/>React App]
    end

    subgraph "API Gateway"
        GW[API Gateway<br/>Port: 8888]
    end

    subgraph "Application Services"
        IS[Identity Service<br/>Port: 8080<br/>MySQL + Kafka]
        PS[Post Service<br/>Port: 8083<br/>MongoDB + Kafka]
        PFS[Profile Service<br/>Port: 8081<br/>Neo4j + Kafka]
        FS[File Service<br/>Port: 8084<br/>MongoDB + Kafka]
        CS[Chat Service<br/>Port: 8085<br/>MongoDB + Redis]
        SS[Socket Service<br/>Port: 8999<br/>MongoDB + Redis + Kafka]
        AS[Admin Service<br/>Port: 8090<br/>MongoDB]
        RS[Relation Service<br/>Port: 8086<br/>MongoDB + Kafka]
        FDS[Feed Service<br/>Port: 8087<br/>Redis + Kafka]
        NS[Notification Service<br/>Port: 8082<br/>Kafka + Email]
    end

    subgraph "Infrastructure"
        MYSQL[(MySQL<br/>Port: 3306)]
        MONGO[(MongoDB<br/>Port: 27017)]
        NEO4J[(Neo4j<br/>Port: 7474/7687)]
        REDIS[(Redis<br/>Port: 6379)]
        KAFKA[Kafka<br/>Port: 9092]
        ZK[Zookeeper<br/>Port: 2181]
        CLOUD[Cloudinary<br/>External]
        EMAIL[Email Service<br/>External]
        GOOGLE[Google OAuth<br/>External]
    end

    %% Client to Gateway
    FE -->|HTTP/REST| GW
    FE -->|WebSocket| SS

    %% Gateway to Services
    GW -->|/api/v1/identity/**| IS
    GW -->|/api/v1/post/**| PS
    GW -->|/api/v1/profile/**| PFS
    GW -->|/api/v1/file/**| FS
    GW -->|/api/v1/chat/**| CS
    GW -->|/api/v1/relation/**| RS
    GW -->|/api/v1/feed/**| FDS
    GW -->|/api/v1/admin/**| AS
    GW -->|/api/v1/notification/**| NS

    %% Service to Database connections
    IS --> MYSQL
    PS --> MONGO
    FS --> MONGO
    CS --> MONGO
    SS --> MONGO
    AS --> MONGO
    RS --> MONGO
    PFS --> NEO4J
    CS --> REDIS
    SS --> REDIS
    FDS --> REDIS

    %% Kafka connections
    IS --> KAFKA
    PS --> KAFKA
    FS --> KAFKA
    PFS --> KAFKA
    CS --> KAFKA
    SS --> KAFKA
    NS --> KAFKA
    RS --> KAFKA
    FDS --> KAFKA

    KAFKA --> ZK

    %% Feign/REST connections
    AS -.->|Feign| IS
    AS -.->|Feign| PS
    CS -.->|Feign| IS
    CS -.->|Feign| PFS
    FDS -.->|Feign| PS
    FDS -.->|Feign| PFS
    FDS -.->|Feign| RS
    IS -.->|Feign| PFS
    IS -.->|Feign| GOOGLE
    NS -.->|Feign| PFS
    NS -.->|Feign| PS
    NS -.->|Feign| EMAIL
    PS -.->|Feign| FS
    PS -.->|Feign| PFS
    PFS -.->|Feign| FS
    PFS -.->|Feign| IS
    RS -.->|Feign| PFS
    SS -.->|Feign| IS

    %% External services
    FS --> CLOUD
    NS --> EMAIL

    %% Kafka Topic Flows (simplified)
    PS -.->|post-created| FDS
    PS -.->|post-liked| NS
    CS -.->|chat-topic| SS
    NS -.->|notification-created| SS
    IS -.->|user-creation| PFS
    PFS -.->|user-avatar-updated| RS

    style GW fill:#e1f5ff
    style KAFKA fill:#fff4e1
    style SS fill:#ffe1e1
    style FE fill:#e1ffe1
```

---

## 6. Technology Stack

### Backend Framework
- **Spring Boot** 3.4.5
- **Spring Cloud** 2024.0.2
- **Java** 21

### Communication
- **Spring Cloud Gateway** - API Gateway
- **OpenFeign** - Declarative REST client
- **Spring Kafka** - Event streaming
- **Socket.IO** - WebSocket real-time communication

### Databases
- **MySQL** 8.0 - Relational database
- **MongoDB** 7.0 - Document database
- **Neo4j** 5.20-community - Graph database
- **Redis** 7.2-alpine - In-memory cache

### Message Broker
- **Kafka** 7.5.0 - Event streaming platform
- **Zookeeper** 7.5.0 - Kafka coordination

### External Services
- **Cloudinary** - File storage
- **SendGrid/Email Service** - Email notifications
- **Google OAuth** - Authentication

### Frontend
- **React** - UI framework
- **Socket.IO Client** - Real-time communication

### Documentation
- **SpringDoc OpenAPI** 2.8.5 - API documentation (Swagger)

---

## 7. Key Design Patterns

### 1. API Gateway Pattern
- Single entry point for all client requests
- Routing based on path predicates
- CORS configuration
- Request/response transformation

### 2. Event-Driven Architecture
- Asynchronous communication via Kafka
- Decoupled services
- Event sourcing for critical operations

### 3. CQRS (Command Query Responsibility Segregation)
- Separate read/write models in feed-service
- Redis caching for fast reads
- MongoDB for persistence

### 4. Microservices Pattern
- Each service has its own database
- Independent deployment
- Service-specific business logic

### 5. Real-time Communication
- Socket.IO for WebSocket connections
- Kafka for event propagation
- Redis for session management

---

## 8. Security

- **JWT Authentication** - Token-based authentication
- **OAuth 2.0** - Google OAuth integration
- **Service-to-Service Authentication** - Feign interceptors for token propagation
- **Role-Based Access Control** - @PreAuthorize annotations

---

## 9. Deployment

### Local Development
```bash
docker compose --profile infra --profile app up -d
```

### Production
```bash
docker compose -f docker-compose.prod.yml up -d
```

### Profiles
- **infra** - Infrastructure services (MySQL, MongoDB, Neo4j, Redis, Kafka)
- **app** - Application services

---

## 10. Monitoring & Observability

- **Spring Boot Actuator** - Health checks
- **Health Endpoints** - `/actuator/health` for each service
- **Kafka UI** - Topic management and monitoring at `http://localhost:9000`
- **Swagger/OpenAPI** - API documentation at `/swagger-ui.html`

---

## 11. Notes

- All Spring services listen on port 8080 inside containers (except socket-service on 8999)
- Health checks are configured for all services
- Services use Docker networks: `app-network` and `kafka-net`
- Kafka topics are initialized via `init-topics.sh` script
- Feed-service is not in the main pom.xml modules list but is configured in gateway
- Notification-service is commented out in pom.xml but has Kafka listeners
