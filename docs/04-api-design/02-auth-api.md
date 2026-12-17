# 认证与会话接口文档（`yozora-user`）

通用错误码与统一响应结构参见 [00-error-codes.md](00-error-codes.md)。对外浏览器端接口（`/api/v1/**`）所有雪花 ID 字段均序列化为 `String`；访问受保护接口需在请求头携带 `Authorization: Bearer <accessToken>`。刷新令牌支持双端隔离传输：C 端显式支持 `COOKIE`（写入 `HttpOnly` Cookie `yozora_rt`，`Path=/api/v1/auth`，响应体省略 `refreshToken`）与 `JSON`（通过 JSON 请求/响应体收发）；管理端强制仅 `COOKIE`（写入 `HttpOnly` Cookie `yozora_admin_rt`，`Path=/api/v1/admin/auth`）。`/refresh` 与 `/logout` 接口均要求 `Content-Type: application/json`。

### 用户与认证领域错误码（`UserApiCode`）

| HTTP 状态码 | 错误码 | 默认提示文案 |
| :--- | :--- | :--- |
| `409` | `USERNAME_ALREADY_EXISTS` | 用户名已被占用 |
| `401` | `INVALID_CREDENTIALS` | 用户名或密码错误 |
| `403` | `ACCOUNT_BANNED` | 账号已被封禁 |
| `403` | `ACCOUNT_DISABLED` | 账号已被停用 |
| `429` | `LOGIN_ATTEMPTS_EXCEEDED` | 登录失败次数过多，请稍后再试 |
| `401` | `REFRESH_TOKEN_INVALID` | 刷新令牌无效或已过期，请重新登录 |
| `404` | `SESSION_NOT_FOUND` | 会话不存在 |

---

## POST /api/v1/auth/register

普通用户注册并同步初始化资料行与首个登录会话，按 `refreshTokenMode` 返回登录态（`COOKIE` 模式通过 `Set-Cookie` 写入 `yozora_rt` 并省略响应体 `refreshToken`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `username` | `string` | `body` | ✅ | 登录用户名，长度 3~40，仅支持字母、数字、下划线与连字符 |
| `password` | `string` | `body` | ✅ | 登录密码，长度 8~64，仅支持可见 ASCII 字符（不含空格与中文） |
| `nickname` | `string` | `body` | ❌ | 展示昵称，最大 48 字符，缺省取 `username` |
| `refreshTokenMode` | `string` | `body` | ✅ | 刷新令牌传输模式：`COOKIE`=写入 `HttpOnly` Cookie 且响应体省略 `refreshToken`，`JSON`=响应体返回 `refreshToken` |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
    "expiresIn": 900,
    "refreshToken": "eyJhbGciOiJIUzI1NiJ9...",
    "refreshExpiresIn": 604800,
    "account": {
      "id": "1928374655123456001",
      "accountType": "USER",
      "username": "yozora_fan",
      "nickname": "夜空旅人",
      "avatarUrl": null,
      "role": "USER"
    }
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `409` | `USERNAME_ALREADY_EXISTS` |
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /api/v1/auth/login

普通用户凭用户名与密码登录（内置按端+用户名+IP 维度的连续失败防爆破锁定，按 `refreshTokenMode` 下发刷新令牌）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `username` | `string` | `body` | ✅ | 登录用户名，最大 64 字符 |
| `password` | `string` | `body` | ✅ | 登录密码，最大 128 字符 |
| `refreshTokenMode` | `string` | `body` | ✅ | 刷新令牌传输模式：`COOKIE`=写入 `HttpOnly` Cookie 且响应体省略 `refreshToken`，`JSON`=响应体返回 `refreshToken` |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
    "expiresIn": 900,
    "refreshToken": "eyJhbGciOiJIUzI1NiJ9...",
    "refreshExpiresIn": 604800,
    "account": {
      "id": "1928374655123456001",
      "accountType": "USER",
      "username": "yozora_fan",
      "nickname": "夜空旅人",
      "avatarUrl": null,
      "role": "USER"
    }
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `401` | `INVALID_CREDENTIALS` |
| `403` | `ACCOUNT_BANNED` / `ACCOUNT_DISABLED` |
| `429` | `LOGIN_ATTEMPTS_EXCEEDED` / `TOO_MANY_REQUESTS` |

---

## POST /api/v1/auth/refresh

普通用户凭刷新令牌对称轮换换发新令牌（要求 `Content-Type: application/json`，内置 Redis 短宽限窗口容忍并发/弱网重试，超时重放强制吊销会话；`COOKIE` 模式校验返回 `401`/`403` 时同步清除 Cookie）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `refreshTokenMode` | `string` | `body` | ✅ | 刷新令牌传输模式：`COOKIE`=从 Cookie `yozora_rt` 读取并回写 Cookie，`JSON`=从请求体读取并由响应体返回 |
| `refreshToken` | `string` | `body` | ❌ | 当前有效的 C 端刷新令牌（JWT），仅 `JSON` 模式必填，`COOKIE` 模式无需传递 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
    "expiresIn": 900,
    "refreshToken": "eyJhbGciOiJIUzI1NiJ9...",
    "refreshExpiresIn": 604800,
    "account": {
      "id": "1928374655123456001",
      "accountType": "USER",
      "username": "yozora_fan",
      "nickname": "夜空旅人",
      "avatarUrl": null,
      "role": "USER"
    }
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `401` | `REFRESH_TOKEN_INVALID` |
| `403` | `ACCOUNT_BANNED` / `ACCOUNT_DISABLED` |
| `415` | `UNSUPPORTED_MEDIA_TYPE` |
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /api/v1/auth/logout

普通用户幂等退出登录并吊销对应会话（要求 `Content-Type: application/json`，免校验访问令牌，令牌缺失或已失效均返回成功；`COOKIE` 模式同步清除 `yozora_rt`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `refreshTokenMode` | `string` | `body` | ✅ | 刷新令牌传输模式：`COOKIE`=从 Cookie `yozora_rt` 读取并清除 Cookie，`JSON`=从请求体读取 |
| `refreshToken` | `string` | `body` | ❌ | 待退出的 C 端刷新令牌（JWT），仅 `JSON` 模式使用 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功"
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `415` | `UNSUPPORTED_MEDIA_TYPE` |
| `429` | `TOO_MANY_REQUESTS` |

---

## GET /api/v1/auth/sessions

普通用户查询本人所有未吊销且未过期的活跃登录会话（按创建时间倒序，标记当前设备）。

**请求参数**

无请求参数（需在请求头携带有效 `Authorization: Bearer <accessToken>`）。

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": [
    {
      "sessionId": "1928374655123456101",
      "userAgent": "Mozilla/5.0 ...",
      "ipAddress": "127.0.0.1",
      "createdAt": "2026-12-08T14:00:00Z",
      "expiresAt": "2026-12-15T14:00:00Z",
      "current": true
    }
  ]
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `429` | `TOO_MANY_REQUESTS` |

---

## DELETE /api/v1/auth/sessions/{sessionId}

普通用户吊销本人指定的登录会话（幂等，非本人会话返回 `SESSION_NOT_FOUND`；若吊销的是当前所在会话则同步清除 `yozora_rt` Cookie）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `sessionId` | `long` | `path` | ✅ | 会话主键 ID，须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功"
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `SESSION_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /api/v1/admin/auth/login

管理员凭用户名与密码登录管理端（严格校验 `ADMIN` 账号类型与防爆破锁定，强制仅允许 `COOKIE` 模式并通过 `Set-Cookie` 写入 `yozora_admin_rt`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `username` | `string` | `body` | ✅ | 管理员用户名，最大 64 字符 |
| `password` | `string` | `body` | ✅ | 管理员密码，最大 128 字符 |
| `refreshTokenMode` | `string` | `body` | ✅ | 刷新令牌传输模式，管理端强制仅允许 `COOKIE`，传其他值返回 `400` |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
    "expiresIn": 900,
    "refreshExpiresIn": 604800,
    "account": {
      "id": "1928374655123456000",
      "accountType": "ADMIN",
      "username": "admin",
      "nickname": "超级管理员",
      "avatarUrl": null,
      "role": "SUPER_ADMIN"
    }
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `401` | `INVALID_CREDENTIALS` |
| `403` | `ACCOUNT_BANNED` / `ACCOUNT_DISABLED` |
| `429` | `LOGIN_ATTEMPTS_EXCEEDED` / `TOO_MANY_REQUESTS` |

---

## POST /api/v1/admin/auth/refresh

管理员凭管理端 `HttpOnly` Cookie 中的刷新令牌轮转续期（要求 `Content-Type: application/json`，内置 Redis 短宽限并发容忍并回写新 Cookie；校验返回 `401`/`403` 时同步清除 Cookie）。

**请求参数**

无请求体参数（需携带 `Content-Type: application/json` 及管理端刷新令牌 Cookie `yozora_admin_rt`）。

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
    "expiresIn": 900,
    "refreshExpiresIn": 604800,
    "account": {
      "id": "1928374655123456000",
      "accountType": "ADMIN",
      "username": "admin",
      "nickname": "超级管理员",
      "avatarUrl": null,
      "role": "SUPER_ADMIN"
    }
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `401` | `REFRESH_TOKEN_INVALID` |
| `403` | `ACCOUNT_BANNED` / `ACCOUNT_DISABLED` |
| `415` | `UNSUPPORTED_MEDIA_TYPE` |
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /api/v1/admin/auth/logout

管理员幂等退出登录并清除 `yozora_admin_rt` Cookie（要求 `Content-Type: application/json`，免校验访问令牌，Cookie 缺失或失效均返回成功）。

**请求参数**

无请求体参数（需携带 `Content-Type: application/json`）。

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功"
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `415` | `UNSUPPORTED_MEDIA_TYPE` |
| `429` | `TOO_MANY_REQUESTS` |

---

## GET /api/v1/admin/auth/me

管理员查询本人最新基础信息摘要（需处于 `ACTIVE` 状态）。

**请求参数**

无请求参数（需在请求头携带有效管理员 `Authorization: Bearer <accessToken>`）。

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "id": "1928374655123456000",
    "accountType": "ADMIN",
    "username": "admin",
    "nickname": "超级管理员",
    "avatarUrl": null,
    "role": "SUPER_ADMIN"
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` / `ACCOUNT_BANNED` / `ACCOUNT_DISABLED` |
| `404` | `USER_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/admin/auth/password

管理员修改本人登录密码，并在同一事务中全量吊销本人全部活跃登录会话，同时清除管理端刷新令牌 Cookie（前端需清理本地访问令牌并重新登录）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `currentPassword` | `string` | `body` | ✅ | 当前登录密码，非空，最大 128 字符 |
| `newPassword` | `string` | `body` | ✅ | 新密码，长度 8~64，仅支持可见 ASCII 字符（不含空格与中文），不可与当前密码相同 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功"
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` / `INVALID_CURRENT_PASSWORD` / `PASSWORD_UNCHANGED` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` / `ACCOUNT_BANNED` / `ACCOUNT_DISABLED` |
| `404` | `USER_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |
