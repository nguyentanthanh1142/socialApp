# Social App – Microservices Social Network

[English](README.md) | Tiếng Việt

Java 21 · Spring Boot 3.4 · Spring Cloud Gateway · Kafka · Redis · MySQL / MongoDB / Neo4j · Docker

Dự án cá nhân: một API Gateway và 10 service Spring Boot (identity, profile, post, relation, chat, socket, file, admin, feed, notification) giao tiếp với nhau bằng OpenFeign và sự kiện Kafka. Dự án được xây để tìm hiểu cách một hệ thống phân tán vận hành thực tế: xác thực, nhắn tin theo sự kiện, caching, chat thời gian thực và triển khai bằng container.

<!-- TODO: add "Live demo" link, demo account and screenshots here -->

## Điểm nổi bật

- **Feed theo sự kiện:** bài viết mới đi qua Kafka vào Redis sorted set của từng người dùng, phân trang kiểu cursor theo score
- **Xác thực tập trung:** JWT và Google OAuth2, API Gateway kiểm tra mỗi request qua `introspect`, hỗ trợ thu hồi token khi đăng xuất
- **Hệ thống bạn bè:** vòng đời lời mời (gửi, chấp nhận, từ chối, hủy), chặn, và gợi ý bạn chung
- **Chat thời gian thực:** chat-service phát sự kiện qua Kafka, socket-service đẩy tới client bằng Socket.IO
- **Giao tiếp giữa service:** OpenFeign cho lời gọi trực tiếp, Kafka cho bất đồng bộ, module `common-web` dùng chung cấu hình chuyển tiếp token và ánh xạ lỗi
- **Triển khai:** Docker Compose với healthcheck và giới hạn bộ nhớ từng container, Caddy làm reverse proxy HTTPS, GitHub Actions cho CI/CD

## Tính năng

- **Xác thực:** đăng nhập bằng tài khoản thường và Google OAuth2, JWT, xác thực email, phân quyền theo role, thu hồi token khi đăng xuất
- **Bài viết:** tạo, sửa, xóa, like, comment, đính kèm media
- **Hồ sơ:** thông tin cá nhân, avatar, ảnh bìa
- **Quan hệ bạn bè:** gửi, chấp nhận, từ chối, hủy lời mời; hủy kết bạn; chặn và bỏ chặn; gợi ý bạn chung
- **Feed:** tổng hợp bài viết của bạn bè, cache bằng Redis (đang hoàn thiện)
- **Chat thời gian thực:** Socket.IO, lưu lịch sử tin nhắn
- **Thông báo:** email (Brevo) và thông báo trong ứng dụng
- **Admin:** quản lý người dùng, bài viết, thống kê
- **File:** upload và quản lý media qua Cloudinary

## Kiến trúc

```mermaid
graph TB
    FE[Frontend<br/>React + Nginx] -->|REST| GW[API Gateway :8888]
    FE -->|Socket.IO| SS

    GW --> IS[identity-service]
    GW --> PFS[profile-service]
    GW --> PS[post-service]
    GW --> RS[relation-service]
    GW --> FDS[feed-service]
    GW --> CS[chat-service]
    GW --> FS[file-service]
    GW --> AS[admin-service]
    GW --> NS[notification-service]

    SS[socket-service]

    IS --- MYSQL[(MySQL)]
    PFS --- NEO4J[(Neo4j)]
    PS --- MONGO[(MongoDB)]
    RS --- MONGO
    CS --- MONGO
    FS --- MONGO
    AS --- MONGO
    SS --- MONGO
    FDS --- REDIS[(Redis)]
    CS --- REDIS
    SS --- REDIS

    IS -.-> KAFKA{{Kafka}}
    PS -.-> KAFKA
    PFS -.-> KAFKA
    CS -.-> KAFKA
    NS -.-> KAFKA
    KAFKA -.-> FDS
    KAFKA -.-> SS
    KAFKA -.-> RS
```

Đường nét đứt là sự kiện Kafka, đường liền là REST hoặc kết nối dữ liệu. Các service còn gọi nhau trực tiếp bằng OpenFeign (ví dụ identity gọi profile khi tạo hồ sơ, feed gọi post và relation).

### Danh sách service

| Service | Port | Lưu trữ | Vai trò |
|---|---|---|---|
| nginx-frontend | 3000 | – | Giao diện React |
| api-gateway | 8888 | – | Định tuyến, xác thực token, CORS |
| identity-service | 8080 | MySQL, Kafka | Người dùng, đăng nhập, JWT, Google OAuth2 |
| profile-service | 8081 | Neo4j, Kafka | Hồ sơ người dùng |
| notification-service | 8082 | Kafka, email | Gửi email và tạo thông báo |
| post-service | 8083 | MongoDB, Kafka | Bài viết, like, comment |
| file-service | 8084 | MongoDB, Kafka | Upload file (Cloudinary) |
| chat-service | 8085 | MongoDB, Redis | Hội thoại và lịch sử tin nhắn |
| relation-service | 8086 | MongoDB, Kafka | Quan hệ bạn bè, chặn, gợi ý bạn chung |
| feed-service | 8087 | Redis, Kafka | Dựng và cache feed |
| admin-service | 8090 | MongoDB | Quản trị |
| socket-service | 8999 | MongoDB, Redis, Kafka | Kết nối Socket.IO thời gian thực |

Thư viện dùng chung:

- **common-lib:** DTO và các lớp dùng chung giữa các service
- **common-web:** cấu hình Feign dùng chung (chuyển tiếp token, ánh xạ lỗi gọi service); hiện mới áp dụng cho identity-service

## Luồng xác thực

Hệ thống dùng một JWT (HS512). API Gateway kiểm tra token của mỗi request bằng cách gọi `introspect` của identity-service, token hợp lệ mới được chuyển tiếp xuống service đích.

```mermaid
sequenceDiagram
    participant C as Client
    participant G as API Gateway
    participant I as Identity Service
    participant S as Downstream Service
    C->>G: POST /api/v1/identity/auth/token
    G->>I: forward (public endpoint)
    I-->>C: JWT
    C->>G: request + Authorization: Bearer token
    G->>I: POST /auth/introspect
    I-->>G: valid / invalid
    G->>S: forward only if valid
    S-->>C: response
```

Đăng nhập Google: frontend chuyển người dùng sang Google, nhận `code`, rồi gọi `POST /auth/outbound/authentication?code=...`. Identity-service đổi `code` lấy thông tin người dùng, tạo tài khoản và hồ sơ nếu là người mới, rồi trả JWT.

## Sự kiện Kafka

| Topic | Producer | Consumer |
|---|---|---|
| `user-creation` | identity | profile |
| `notification-delivery` | identity | notification |
| `post-created`, `post-updated`, `post-deleted` | post | feed |
| `post-liked` | post | notification |
| `chat-topic` | chat | socket |
| `notification-created` | notification | socket |
| `user-avatar-updated-topic` | profile | relation |
| `recovery-fallback-username-topic` | profile | relation |
| `file-uploaded-topic`, `file-deleted-topic` | file | – |

## Công nghệ

- **Backend:** Java 21, Spring Boot 3.4.5, Spring Cloud 2024.0.2 (Gateway, OpenFeign), Spring Security, Spring Data (JPA, MongoDB, Neo4j, Redis), Spring Kafka, MapStruct, Lombok
- **Dữ liệu:** MySQL 8, MongoDB 7, Neo4j 5.20, Redis 7.2
- **Messaging:** Apache Kafka, Zookeeper
- **Frontend:** React, Socket.IO client, Nginx
- **Dịch vụ ngoài:** Google OAuth2, Cloudinary, Brevo
- **DevOps:** Docker, Docker Compose, GitHub Actions, Caddy (HTTPS), Oracle Cloud VM
- **Tài liệu API:** SpringDoc OpenAPI (Swagger UI)

## Chạy dự án

Yêu cầu: JDK 21, Maven 3.9+, Docker Engine 25+, Docker Compose 2.20+, Git.

```bash
git clone https://github.com/nguyentanthanh1142/socialApp.git
cd socialApp
cp .env.example .env     # điền giá trị của bạn
```

Các nhóm biến môi trường (chỉ liệt kê tên, **không** commit giá trị thật):

- **Frontend:** `REACT_APP_API_GATEWAY`, `REACT_APP_CLIENT_ID`, `REACT_APP_AUTH_REDIRECT_URL`, `REACT_APP_SOCKET_URL`
- **Cơ sở dữ liệu:** `MYSQL_PASSWORD`, `MONGO_USERNAME`, `MONGO_PASSWORD`, `NEO4J_PASSWORD`, `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD`
- **Kafka:** `KAFKA_BOOTSTRAP_SERVERS`, `SPRING_KAFKA_BOOTSTRAP_SERVERS`
- **Xác thực:** `CLIENT_ID`, `SECRET_KEY`, `AUTH_REDIRECT_URL`, `JWT_SIGNER_KEY` (tối thiểu 64 byte cho HS512)
- **Thông báo:** `BREVO_APIKEY`
- **Chung:** `VERSION`, `SPRING_PROFILES_ACTIVE`

Chạy bằng Docker Compose:

```bash
# hạ tầng (MySQL, MongoDB, Neo4j, Redis, Kafka)
docker compose --profile infra up -d

# các service ứng dụng
docker compose --profile app up -d

# xem trạng thái và log
docker compose ps
docker compose logs -f identity-service
```

Môi trường production dùng file riêng `docker-compose.prod.yml` (Caddy làm reverse proxy HTTPS, giới hạn bộ nhớ từng container).

Địa chỉ khi chạy local:

- Frontend: http://localhost:3000
- API Gateway: http://localhost:8888
- Swagger UI: http://localhost:8888/swagger-ui.html
- Neo4j Browser: http://localhost:7474

Chạy trực tiếp không dùng Docker:

```bash
mvn clean install
cd identity-service
mvn spring-boot:run
```

## Trạng thái

| Thành phần | Trạng thái |
|---|---|
| api-gateway, identity, profile, post, file, relation, chat, socket, admin, notification | Đã triển khai |
| feed-service | Đang hoàn thiện (tinh chỉnh phân trang và tính nhất quán của cache) |

## Kiểm thử

- identity-service có unit test (JUnit 5, Mockito) và báo cáo độ phủ bằng JaCoCo, khoảng 51% lệnh (tầng service khoảng 60%)
- Sau khi chạy test, báo cáo nằm ở `identity-service/target/site/jacoco/index.html`

## Roadmap

- Mở rộng unit và integration test cho các service còn lại
- Resilience4j (timeout, circuit breaker) cho các Feign client
- Chuyển truy vấn gợi ý bạn chung sang Neo4j
- Xếp hạng feed bằng AI (feed-ai-service)
- Đánh giá chuyển lớp realtime sang Spring WebSocket/STOMP để gom về một cổng và một cơ chế xác thực
- Áp dụng `common-web` cho các service còn lại

## Tài liệu chi tiết

Xem thư mục `docs/`:

- [architecture.md](docs/architecture.md): kiến trúc, giao tiếp giữa service, Kafka
- [flow.md](docs/flow.md): luồng cập nhật feed, chat thời gian thực, cache Redis
- [identity-service-endpoints.md](docs/identity-service-endpoints.md): API của identity-service
- [profile-service-endpoints.md](docs/profile-service-endpoints.md): API của profile-service

## Tác giả

**Nguyễn Tấn Thành**: [github.com/nguyentanthanh1142](https://github.com/nguyentanthanh1142)
