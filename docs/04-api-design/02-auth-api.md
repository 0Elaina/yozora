# 认证与会话接口文档（`yozora-user`）

通用错误码与统一响应结构参见 [00-error-codes.md](00-error-codes.md)。对外浏览器端接口（`/api/v1/**`）所有雪花 ID 字段均序列化为 `String`；访问受保护接口需在请求头携带 `Authorization: Bearer <accessToken>`。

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

普通用户注册并同步初始化资料行与首个登录会话，直接返回双令牌登录态。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `username` | `string` | `body` | ✅ | 登录用户名，长度 3~40，仅支持字母、数字、下划线与连字符 |
| `password` | `string` | `body` | ✅ | 登录密码，长度 8~64，仅支持可见 ASCII 字符（不含空格与中文） |
| `nickname` | `string` | `body` | ❌ | 展示昵称，最大 48 字符，缺省取 `username` |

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

普通用户凭用户名与密码登录（内置按端+用户名+IP 维度的连续失败防爆破锁定）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `username` | `string` | `body` | ✅ | 登录用户名，最大 64 字符 |
| `password` | `string` | `body` | ✅ | 登录密码，最大 128 字符 |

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

普通用户凭刷新令牌换发全新访问令牌与刷新令牌（原子 CAS 轮转 `refresh_jti`，检测旧令牌重放时强制吊销会话）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `refreshToken` | `string` | `body` | ✅ | 当前有效的 C 端刷新令牌（JWT） |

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
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /api/v1/auth/logout

普通用户凭刷新令牌吊销对应登录会话（幂等，免校验访问令牌）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `refreshToken` | `string` | `body` | ✅ | 待退出的 C 端刷新令牌（JWT） |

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
| `401` | `REFRESH_TOKEN_INVALID` |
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

普通用户吊销本人指定的登录会话（幂等，非本人会话返回 `SESSION_NOT_FOUND`）。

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

管理员凭用户名与密码登录管理端（严格校验 `ADMIN` 账号类型与防爆破锁定）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `username` | `string` | `body` | ✅ | 管理员用户名，最大 64 字符 |
| `password` | `string` | `body` | ✅ | 管理员密码，最大 128 字符 |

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

管理员凭 B 端刷新令牌轮转续期（原子 CAS 更新 `refresh_jti`，并回查最新管理员状态与角色）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `refreshToken` | `string` | `body` | ✅ | 当前有效的 B 端刷新令牌（JWT） |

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
| `401` | `REFRESH_TOKEN_INVALID` |
| `403` | `ACCOUNT_BANNED` / `ACCOUNT_DISABLED` |
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /api/v1/admin/auth/logout

管理员凭 B 端刷新令牌吊销对应登录会话（幂等，免校验访问令牌）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `refreshToken` | `string` | `body` | ✅ | 待退出的 B 端刷新令牌（JWT） |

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
| `401` | `REFRESH_TOKEN_INVALID` |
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

管理员修改本人登录密码，并在同一事务中全量吊销本人全部活跃登录会话（前端需清理本地令牌并重新登录）。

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
