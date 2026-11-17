# Identity Service API Documentation

## Overview
Identity Service quản lý xác thực, phân quyền và thông tin người dùng trong hệ thống.

## Entities

### User
Entity chính lưu trữ thông tin người dùng.

**Fields:**
- `id` (String): UUID, primary key
- `username` (String): Tên đăng nhập, unique
- `email` (String): Email, unique
- `password` (String): Mật khẩu đã mã hóa
- `emailVerified` (boolean): Trạng thái xác thực email
- `status` (UserStatus): Trạng thái tài khoản (ACTIVE, INACTIVE, BANNED)
- `statusUpdatedAt` (Instant): Thời gian cập nhật trạng thái
- `roles` (Set<Role>): Danh sách vai trò
- `isFirstLogin` (boolean): Đăng nhập lần đầu
- `createdAt` (Instant): Thời gian tạo
- `updatedAt` (Instant): Thời gian cập nhật

### Role
Entity quản lý vai trò người dùng.

**Fields:**
- `name` (String): Tên vai trò, primary key
- `description` (String): Mô tả vai trò
- `permissions` (Set<Permission>): Danh sách quyền hạn

### Permission
Entity quản lý quyền hạn.

**Fields:**
- `name` (String): Tên quyền, primary key
- `description` (String): Mô tả quyền

### InvalidatedToken
Entity lưu trữ token đã bị vô hiệu hóa.

**Fields:**
- `id` (String): ID token, primary key
- `expiryTime` (Date): Thời gian hết hạn

### VerificationToken
Entity lưu trữ token xác thực email.

**Fields:**
- `token` (String): Token xác thực, primary key
- `userId` (String): ID người dùng
- `verified` (boolean): Đã xác thực
- `expiryTime` (Date): Thời gian hết hạn
- `createdAt` (Instant): Thời gian tạo

## Entity Relationships

```
User (N) ─── (N) Role
Role (N) ─── (N) Permission
User (1) ─── (N) VerificationToken
InvalidatedToken (standalone)
```

- **User ↔ Role**: Many-to-Many relationship
- **Role ↔ Permission**: Many-to-Many relationship
- **User → VerificationToken**: One-to-Many relationship
- **InvalidatedToken**: Standalone entity for token blacklist

## API Endpoints

### Authentication Controller (`/auth`)

| Method | Path | Mô tả | Đăng nhập | Trạng thái |
|--------|------|-------|-----------|------------|
| POST | `/auth/registration` | Đăng ký người dùng mới | Không | Hoàn chỉnh |
| POST | `/auth/token` | Đăng nhập và lấy token | Không | Hoàn chỉnh |
| POST | `/auth/introspect` | Kiểm tra tính hợp lệ của token | Không | Hoàn chỉnh |
| POST | `/auth/logout` | Đăng xuất | Không | Hoàn chỉnh |
| POST | `/auth/refresh` | Làm mới access token | Không | Hoàn chỉnh |
| POST | `/auth/outbound/authentication` | Xác thực qua OAuth (Google) | Không | Hoàn chỉnh |
| GET | `/auth/verify` | Xác thực email qua token | Không | Hoàn chỉnh |
| GET | `/auth/check-auth` | Kiểm tra trạng thái xác thực | Có | Hoàn chỉnh |
| POST | `/auth/resend-verification` | Gửi lại email xác thực | Không | Hoàn chỉnh |

### User Controller (`/users`)

| Method | Path | Mô tả | Đăng nhập | Trạng thái |
|--------|------|-------|-----------|------------|
| POST | `/users` | Lấy danh sách người dùng | Có | Hoàn chỉnh |
| GET | `/users/{userId}` | Lấy thông tin người dùng theo ID | Có | Hoàn chỉnh |
| PUT | `/users/{userId}` | Cập nhật thông tin người dùng | Có | Hoàn chỉnh |
| DELETE | `/users/{userId}` | Xóa người dùng | Có | Hoàn chỉnh |
| GET | `/users/myInfo` | Lấy thông tin người dùng hiện tại | Có | Hoàn chỉnh |
| PUT | `/users/me/complete-onboarding` | Đánh dấu hoàn thành onboarding | Có | Hoàn chỉnh |

### Admin User Controller (`/internal/admin/users`)

| Method | Path | Mô tả | Đăng nhập | Trạng thái |
|--------|------|-------|-----------|------------|
| GET | `/internal/admin/users` | Lấy danh sách người dùng (phân trang) | Có (Admin) | Hoàn chỉnh |
| GET | `/internal/admin/users/stats` | Lấy thống kê người dùng | Có (Admin) | Hoàn chỉnh |
| GET | `/internal/admin/users/{userId}` | Lấy thông tin người dùng (admin view) | Có (Admin) | Hoàn chỉnh |
| PATCH | `/internal/admin/users/{userId}/status` | Cập nhật trạng thái người dùng | Có (Admin) | Hoàn chỉnh |

### Role Controller (`/roles`)

| Method | Path | Mô tả | Đăng nhập | Trạng thái |
|--------|------|-------|-----------|------------|
| POST | `/roles` | Tạo vai trò mới | Có | Hoàn chỉnh |
| GET | `/roles` | Lấy danh sách vai trò | Có | Hoàn chỉnh |
| DELETE | `/roles/{role}` | Xóa vai trò | Có | Hoàn chỉnh |

### Permission Controller (`/permissions`)

| Method | Path | Mô tả | Đăng nhập | Trạng thái |
|--------|------|-------|-----------|------------|
| POST | `/permissions` | Tạo quyền mới | Có | Hoàn chỉnh |
| GET | `/permissions` | Lấy danh sách quyền | Có | Hoàn chỉnh |
| DELETE | `/permissions/{permission}` | Xóa quyền | Có | Hoàn chỉnh |

## Security Configuration

### Public Endpoints (Không cần đăng nhập)
- **POST**: `/auth/registration`, `/auth/token`, `/auth/introspect`, `/auth/logout`, `/auth/refresh`, `/auth/outbound/authentication`, `/auth/resend-verification`
- **GET**: `/auth/verify`
- **Swagger**: `/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html`
- **Actuator**: `/actuator/**`, `/identity/actuator/**`

### Protected Endpoints (Cần đăng nhập)
- Tất cả các endpoint khác đều yêu cầu JWT token hợp lệ

## Authentication Flow
1. User đăng ký qua `/auth/registration`
2. Email xác thực được gửi
3. User xác thực email qua `/auth/verify`
4. User đăng nhập qua `/auth/token` để nhận JWT (một token duy nhất, HS512)
5. JWT được sử dụng cho các protected endpoints
6. Khi cần gia hạn, gọi `/auth/refresh` với chính token đó (trong thời hạn refresh) để nhận token mới
7. Đăng xuất qua `/auth/logout` để vô hiệu hóa token
