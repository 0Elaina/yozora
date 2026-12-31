# 认证与会话接口文档（`yozora-user`）

通用错误码与统一响应结构参见 [00-error-codes.md](00-error-codes.md)。对外浏览器端接口（`/api/v1/**`）所有雪花 ID 字段均序列化为 `String`；访问受保护接口需在请求头携带 `Authorization: Bearer <accessToken>`。刷新令牌支持双端隔离传输：C 端显式支持 `COOKIE`（写入 `HttpOnly` Cookie `yozora_rt`，`Path=/api/v1/auth`，响应体省略 `refreshToken`）与 `JSON`（通过 JSON 请求/响应体收发）；管理端强制仅 `COOKIE`（写入 `HttpOnly` Cookie `yozora_admin_rt`，`Path=/api/v1/admin/auth`）。`/refresh` 与 `/logout` 接口均要求 `Content-Type: application/json`。

### 用户与认证领域错误码（`UserApiCode`）

| HTTP 状态码 | 错误码 | 默认提示文案 |
| :--- | :--- | :--- |
| `409` | `USERNAME_ALREADY_EXISTS` | 用户名已被占用 |
| `409` | `EMAIL_ALREADY_EXISTS` | 邮箱已被占用 |
| `404` | `EMAIL_NOT_REGISTERED` | 该邮箱尚未注册 |
| `400` | `EMAIL_CODE_INVALID` | 邮箱验证码错误或已过期 |
| `429` | `EMAIL_CODE_TOO_FREQUENT` | 验证码发送过于频繁，请稍后再试 |
| `429` | `EMAIL_CODE_DAILY_LIMIT` | 今日验证码发送次数已达上限，请明天再试 |
| `503` | `EMAIL_SEND_FAILED` | 验证码邮件发送失败，请稍后重试 |
| `400` | `EMAIL_UNCHANGED` | 新邮箱不能与当前邮箱相同 |
| `401` | `INVALID_CREDENTIALS` | 账号或密码错误 |
| `403` | `ACCOUNT_BANNED` | 账号已被封禁 |
| `403` | `ACCOUNT_DISABLED` | 账号已被停用 |
| `429` | `LOGIN_ATTEMPTS_EXCEEDED` | 登录失败次数过多，请稍后再试 |
| `401` | `REFRESH_TOKEN_INVALID` | 刷新令牌无效或已过期，请重新登录 |
| `404` | `SESSION_NOT_FOUND` | 会话不存在 |
| `400` | `OAUTH_PROVIDER_NOT_SUPPORTED` | 不支持的第三方登录平台 |
| `503` | `OAUTH_PROVIDER_DISABLED` | 该第三方登录平台暂未启用 |
| `400` | `OAUTH_STATE_INVALID` | 第三方授权状态无效或已过期，请重试 |
| `400` | `OAUTH_TICKET_INVALID` | 第三方授权凭证无效或已过期，请重新授权 |
| `502` | `OAUTH_EXCHANGE_FAILED` | 第三方授权服务调用失败，请稍后重试 |
| `400` | `OAUTH_EMAIL_REQUIRED` | 该第三方账号暂不支持直接注册登录，请使用站内邮箱注册或登录后在账号安全页手动绑定 |
| `409` | `OAUTH_ACCOUNT_ALREADY_BOUND` | 该第三方账号已被其他用户绑定 |
| `409` | `OAUTH_PROVIDER_ALREADY_BOUND` | 当前账号已绑定该第三方平台 |
| `400` | `OAUTH_UNBIND_LAST_LOGIN_METHOD` | 无法解绑最后一种登录方式，请先绑定邮箱或设置密码 |

---

## POST /api/v1/auth/email-codes

发送公开场景一次性 6 位邮箱验证码（内置 60 秒冷却、单邮箱 UTC 日上限与网关独立低频 IP 限流；`REGISTER` 要求邮箱未注册并返回明确冲突，`LOGIN`/`RESET_PASSWORD` 采用分层防枚举策略，未注册或非 `ACTIVE` 账号静默受理且不发信）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `email` | `string` | `body` | ✅ | 目标邮箱地址，最大 255 字符（服务端小写归一化） |
| `purpose` | `string` | `body` | ✅ | 验证码用途：`REGISTER`=注册账号，`LOGIN`=登录验证，`RESET_PASSWORD`=重置密码 |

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
| `409` | `EMAIL_ALREADY_EXISTS` |
| `429` | `EMAIL_CODE_TOO_FREQUENT` / `EMAIL_CODE_DAILY_LIMIT` / `TOO_MANY_REQUESTS` |
| `503` | `EMAIL_SEND_FAILED` |

---

## POST /api/v1/auth/register

普通用户凭邮箱验证码注册（关闭纯用户名裸注册，`username` 由服务端自动生成唯一内部标识），同步初始化资料行与首个登录会话，按 `refreshTokenMode` 返回登录态（`COOKIE` 模式通过 `Set-Cookie` 写入 `yozora_rt` 并省略响应体 `refreshToken`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `email` | `string` | `body` | ✅ | 注册邮箱，最大 255 字符（服务端小写归一化） |
| `code` | `string` | `body` | ✅ | 6 位数字一次性邮箱验证码（`REGISTER` 用途） |
| `password` | `string` | `body` | ✅ | 登录密码，长度 8~64，仅支持可见 ASCII 字符（不含空格与中文） |
| `nickname` | `string` | `body` | ❌ | 展示昵称，最大 48 字符，缺省取邮箱前缀 |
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
      "username": "u_a8k3m9x2p1",
      "email": "fan@yozora.dev",
      "nickname": "夜空旅人",
      "avatarUrl": null,
      "role": "USER",
      "hasPassword": true
    }
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` / `EMAIL_CODE_INVALID` |
| `409` | `EMAIL_ALREADY_EXISTS` / `USERNAME_ALREADY_EXISTS` |
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /api/v1/auth/login

普通用户凭账号（邮箱或用户名）与密码登录（内置按端+登录标识+IP 维度的连续失败防爆破锁定，无密码账号统一返回 `INVALID_CREDENTIALS`，按 `refreshTokenMode` 下发刷新令牌）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `identifier` | `string` | `body` | ✅ | 登录账号（支持绑定邮箱或历史/内部用户名），最大 255 字符 |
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
      "username": "u_a8k3m9x2p1",
      "email": "fan@yozora.dev",
      "nickname": "夜空旅人",
      "avatarUrl": null,
      "role": "USER",
      "hasPassword": true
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

## POST /api/v1/auth/login/email-code

普通用户凭已注册邮箱与一次性验证码免密登录（验证码绑定签发时账号 ID，未注册或验证码错误统一返回 `EMAIL_CODE_INVALID`，核销通过后再校验 `ACTIVE` 状态并以邮箱为条件更新登录时间，受防爆破守卫保护，按 `refreshTokenMode` 下发刷新令牌）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `email` | `string` | `body` | ✅ | 已注册邮箱，最大 255 字符 |
| `code` | `string` | `body` | ✅ | 6 位数字一次性邮箱验证码（`LOGIN` 用途） |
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
      "username": "u_a8k3m9x2p1",
      "email": "fan@yozora.dev",
      "nickname": "夜空旅人",
      "avatarUrl": null,
      "role": "USER",
      "hasPassword": true
    }
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` / `EMAIL_CODE_INVALID` |
| `403` | `ACCOUNT_BANNED` / `ACCOUNT_DISABLED` |
| `429` | `LOGIN_ATTEMPTS_EXCEEDED` / `TOO_MANY_REQUESTS` |

---

## POST /api/v1/auth/password/reset

普通用户忘记密码时凭已注册邮箱与一次性验证码重置登录密码（验证码绑定签发时账号 ID，未注册或验证码错误统一返回 `EMAIL_CODE_INVALID`，核销通过后再校验 `ACTIVE` 状态并以邮箱为条件更新密码），并全量吊销活跃登录会话及清除刷新令牌 Cookie。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `email` | `string` | `body` | ✅ | 已注册邮箱，最大 255 字符 |
| `code` | `string` | `body` | ✅ | 6 位数字一次性邮箱验证码（`RESET_PASSWORD` 用途） |
| `newPassword` | `string` | `body` | ✅ | 新密码，长度 8~64，仅支持可见 ASCII 字符（不含空格与中文） |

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
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` / `EMAIL_CODE_INVALID` |
| `403` | `ACCOUNT_BANNED` / `ACCOUNT_DISABLED` |
| `429` | `TOO_MANY_REQUESTS` |

---

## GET /api/v1/auth/oauth/providers

查询当前环境已启用且配齐客户端凭据的第三方 OAuth 2.0 平台列表。

**请求参数**

无请求参数。

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": ["GITHUB", "GOOGLE"]
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /api/v1/auth/oauth/{provider}/authorize

发起公开 OAuth 2.0 登录授权（生成一次性 Redis `state`、PKCE S256 挑战码，并签发或复用当前浏览器有效期内的防 Login CSRF `HttpOnly` Cookie `yozora_oauth_nonce` 后续期，返回第三方授权页跳转地址）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `provider` | `string` | `path` | ✅ | 平台标识（大小写不敏感）：`github` / `google` |
| `redirect` | `string` | `body` | ❌ | 登录完成后的站内相对回跳路径，最大 256 字符（非法或外链自动回退 `/`） |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "authorizeUrl": "https://github.com/login/oauth/authorize?client_id=..."
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `OAUTH_PROVIDER_NOT_SUPPORTED` |
| `429` | `TOO_MANY_REQUESTS` |
| `503` | `OAUTH_PROVIDER_DISABLED` |

---

## GET /api/v1/auth/oauth/{provider}/callback

网关统一承接第三方 OAuth 2.0 重定向回调（原子核销 `state`，出站换取第三方身份并仅采信可信已验证邮箱——其中 Google 仅采信 `@gmail.com`/`@googlemail.com` 或携带 Workspace `hd` 声明的已验证邮箱，将结果写入 60 秒一次性 Redis `ticket` 后 `302 Found` 跳转前端回调页，不在此接口写库）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `provider` | `string` | `path` | ✅ | 平台标识：`github` / `google` |
| `code` | `string` | `query` | ❌ | 第三方下发的临时授权码 |
| `state` | `string` | `query` | ❌ | 原样回传的一次性防 CSRF 状态标识 |
| `error` | `string` | `query` | ❌ | 用户取消或第三方拒绝时的错误编码 |

**响应示例**

```http
HTTP/1.1 302 Found
Location: http://web.localhost:5173/auth/oauth/callback?ticket=<one-time-ticket>&action=LOGIN
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `302` | 失败时通过前端回调页 query 参数 `error` 传递 `OAUTH_STATE_INVALID` / `OAUTH_ACCESS_DENIED` / `OAUTH_EXCHANGE_FAILED` / `OAUTH_PROVIDER_DISABLED` |
| `400` | `OAUTH_PROVIDER_NOT_SUPPORTED` |
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /api/v1/auth/oauth/exchange

使用回调获得的一次性 `ticket` 并核对发起浏览器携带的 `yozora_oauth_nonce` Cookie 完成已绑定账号登录或首次无密码自动注册（未绑定且邮箱已在站内存在时拒绝隐式自动关联，返回 `409 EMAIL_ALREADY_EXISTS` 引导登录后前往账号安全手动绑定；浏览器绑定 Cookie 随短期 TTL 自然到期，由 Redis `state`/`ticket` 保证每次授权单次核销），按 `refreshTokenMode` 下发令牌对并返回站内 `redirectPath`。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `ticket` | `string` | `body` | ✅ | 回调跳转携带的 60 秒一次性授权凭证 |
| `refreshTokenMode` | `string` | `body` | ✅ | 刷新令牌传输模式：`COOKIE` / `JSON` |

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
      "id": "1928374655123456001",
      "accountType": "USER",
      "username": "u_a8k3m9x2p1",
      "email": "fan@yozora.dev",
      "nickname": "夜空旅人",
      "avatarUrl": null,
      "role": "USER",
      "hasPassword": false
    },
    "redirectPath": "/"
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `OAUTH_TICKET_INVALID` / `OAUTH_EMAIL_REQUIRED` |
| `403` | `ACCOUNT_BANNED` / `ACCOUNT_DISABLED` |
| `409` | `EMAIL_ALREADY_EXISTS` / `USERNAME_ALREADY_EXISTS` |
| `429` | `TOO_MANY_REQUESTS` |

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
      "username": "u_a8k3m9x2p1",
      "email": "fan@yozora.dev",
      "nickname": "夜空旅人",
      "avatarUrl": null,
      "role": "USER",
      "hasPassword": true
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
      "email": null,
      "nickname": "超级管理员",
      "avatarUrl": null,
      "role": "SUPER_ADMIN",
      "hasPassword": true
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
      "email": null,
      "nickname": "超级管理员",
      "avatarUrl": null,
      "role": "SUPER_ADMIN",
      "hasPassword": true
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
    "email": null,
    "nickname": "超级管理员",
    "avatarUrl": null,
    "role": "SUPER_ADMIN",
    "hasPassword": true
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
