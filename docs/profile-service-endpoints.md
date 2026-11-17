# Profile Service API Documentation

## Overview
Profile Service quản lý thông tin profile người dùng, bao gồm thông tin cá nhân, avatar, cover và các tính năng liên quan đến profile.

## Entities

### UserProfile
Entity chính lưu trữ thông tin profile người dùng (Neo4j Node).

**Fields:**
- `id` (String): UUID, primary key
- `userId` (String): ID người dùng từ Identity Service
- `username` (String): Tên người dùng
- `firstName` (String): Tên
- `lastName` (String): Họ
- `avatarUrl` (String): URL ảnh đại diện
- `coverUrl` (String): URL ảnh bìa
- `bio` (String): Tiểu sử
- `currentCity` (String): Thành phố hiện tại
- `hometown` (String): Quê quán
- `country` (String): Quốc gia
- `preferredTheme` (String): Chủ đề giao diện ưa thích
- `birthday` (LocalDate): Ngày sinh
- `createdAt` (Instant): Thời gian tạo
- `updatedAt` (Instant): Thời gian cập nhật

## Entity Relationships

```
UserProfile (standalone Neo4j node)
```

- **UserProfile**: Neo4j node entity, không có quan hệ trực tiếp với các entity khác trong service này. Quan hệ với User entity được thực hiện qua `userId` field.

## API Endpoints

### User Profile Controller (`/users`)

| Method | Path | Mô tả | Đăng nhập | Trạng thái |
|--------|------|-------|-----------|------------|
| GET | `/users/my-profile` | Lấy profile của người dùng hiện tại | Có | Hoàn chỉnh |
| PUT | `/users/my-profile` | Cập nhật profile của người dùng hiện tại | Có | Hoàn chỉnh |
| PUT | `/users/avatar` | Cập nhật avatar | Có | Hoàn chỉnh |
| GET | `/users/popular` | Lấy danh sách profile phổ biến | Có | Hoàn chỉnh |
| GET | `/users/{username}` | Lấy profile theo username | Có | Hoàn chỉnh |
| PUT | `/users/onboarding` | Hoàn thành onboarding profile | Có | Hoàn chỉnh |
| GET | `/users/users` | Lấy tất cả profiles | Có | Hoàn chỉnh |
| POST | `/users/search` | Tìm kiếm người dùng | Có | Hoàn chỉnh |

### Internal User Profile Controller (`/internal`)

| Method | Path | Mô tả | Đăng nhập | Trạng thái |
|--------|------|-------|-----------|------------|
| POST | `/internal/users` | Tạo profile mới (internal use) | Không (internal) | Hoàn chỉnh |
| GET | `/internal/users/{userId}` | Lấy profile theo userId (internal use) | Không (internal) | Hoàn chỉnh |
| POST | `/internal/users/profiles` | Lấy nhiều profiles theo danh sách userIds (internal use) | Không (internal) | Hoàn chỉnh |

## Security Configuration

### Public Endpoints (Không cần đăng nhập)
- **Internal**: `/internal/users`, `/internal/users/**`
- **Relation**: `/relation/**` (hệ thống kết bạn; `/relation/followers/{userId}` trả về danh sách bạn bè)
- **Actuator**: `/actuator/**`, `/profile/actuator/**`
- **Swagger**: `/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html`

### Protected Endpoints (Cần đăng nhập)
- Tất cả các endpoint `/users/**` (trừ internal endpoints) đều yêu cầu JWT token hợp lệ

## Profile Flow
1. User được tạo trong Identity Service
2. Profile được tạo tự động qua internal endpoint `/internal/users`
3. User hoàn thành onboarding qua `/users/onboarding`
4. User có thể cập nhật profile qua `/users/my-profile`
5. User có thể cập nhật avatar qua `/users/avatar`
6. Các service khác có thể lấy profile thông qua internal endpoints

## Technology Stack
- **Database**: Neo4j (Graph Database)
- **Cache**: Redis
- **Authentication**: JWT (via CustomerJwtDecoder)
- **File Storage**: Integration với File Service cho avatar/cover
