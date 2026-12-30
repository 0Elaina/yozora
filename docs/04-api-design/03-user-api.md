# 用户个人中心、管理端治理与内部查询接口文档（`yozora-user`）

通用错误码与统一响应结构参见 [00-error-codes.md](00-error-codes.md)，账号状态类错误码（`ACCOUNT_BANNED` / `ACCOUNT_DISABLED`）参见 [02-auth-api.md](02-auth-api.md)。对外浏览器端接口（`/api/v1/**`）所有雪花 ID 字段均序列化为 `String`，访问受保护接口需在请求头携带 `Authorization: Bearer <accessToken>`；内部跨服务接口（`/internal/v1/**`）不经网关暴露，仅由微服务通过 `yozora-user-api` OpenFeign 调用。

### 用户资料领域新增错误码（`UserApiCode`）

| HTTP 状态码 | 错误码 | 默认提示文案 |
| :--- | :--- | :--- |
| `404` | `USER_NOT_FOUND` | 用户不存在 |
| `400` | `AVATAR_FILE_INVALID` | 头像文件不可用或无权使用 |
| `400` | `INVALID_CURRENT_PASSWORD` | 当前密码不正确 |
| `400` | `PASSWORD_UNCHANGED` | 新密码不能与当前密码相同 |

---

## GET /api/v1/users/me

普通用户查询本人完整个人资料（联查账号基础信息与资料扩展信息）。

**请求参数**

无请求参数（需在请求头携带有效 `Authorization: Bearer <accessToken>`）。

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "id": "1928374655123456001",
    "username": "u_a8k3m9x2p1",
    "email": "fan@yozora.dev",
    "nickname": "夜空旅人",
    "avatarUrl": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456001.png",
    "bio": "每季必追轻百合与原创番",
    "gender": "UNKNOWN",
    "birthday": "2000-01-01",
    "hasPassword": true,
    "createdAt": "2026-12-08T14:00:00Z"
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

## PUT /api/v1/users/me

普通用户全表单覆盖更新个人基础资料（`bio` 传 `null` 或空白字符串、`birthday` 传 `null` 均视为清空）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `nickname` | `string` | `body` | ✅ | 展示昵称，非空，最大 48 字符（自动去除首尾空白） |
| `bio` | `string` | `body` | ❌ | 个人简介，最大 200 字符；传 `null` 或空白字符串视为清空 |
| `gender` | `string` | `body` | ✅ | 性别枚举：`UNKNOWN`=未知，`MALE`=男，`FEMALE`=女，`OTHER`=其他 |
| `birthday` | `string` | `body` | ❌ | 生日（`YYYY-MM-DD`），不能晚于当前日期；传 `null` 视为清空 |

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
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` / `ACCOUNT_BANNED` / `ACCOUNT_DISABLED` |
| `404` | `USER_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/users/me/avatar

普通用户绑定新头像（经 `yozora-file-api` 校验文件可用性、公开图片属性与归属，同事务写入旧头像清理 Outbox；重复绑定同一文件幂等）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `avatarFileId` | `string` | `body` | ✅ | 头像文件主键 ID（雪花 ID 字符串，前端原样透传 `yozora-file` 上传返回的 `fileId`，须为本人上传并确认可用的公开图片） |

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
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` / `AVATAR_FILE_INVALID` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` / `ACCOUNT_BANNED` / `ACCOUNT_DISABLED` |
| `404` | `USER_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |
| `503` | `SERVICE_UNAVAILABLE` |

---

## DELETE /api/v1/users/me/avatar

普通用户移除个人头像并在同一事务内写入旧头像清理 Outbox（幂等）。

**请求参数**

无请求参数（需在请求头携带有效 `Authorization: Bearer <accessToken>`）。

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
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` / `ACCOUNT_BANNED` / `ACCOUNT_DISABLED` |
| `404` | `USER_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /api/v1/users/me/email/code

普通用户向待绑定或待更换的新邮箱发送 6 位一次性验证码（校验当前会话未吊销、新邮箱与当前邮箱不同且未被其他普通用户占用；验证码绑定发起账号 ID 防跨账号核销；网关配置独立低频限流）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `email` | `string` | `body` | ✅ | 新邮箱地址，最大 255 字符（服务端小写归一化） |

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
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` / `EMAIL_UNCHANGED` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` / `ACCOUNT_BANNED` / `ACCOUNT_DISABLED` |
| `404` | `USER_NOT_FOUND` |
| `409` | `EMAIL_ALREADY_EXISTS` |
| `429` | `EMAIL_CODE_TOO_FREQUENT` / `EMAIL_CODE_DAILY_LIMIT` / `TOO_MANY_REQUESTS` |
| `503` | `EMAIL_SEND_FAILED` |

---

## PUT /api/v1/users/me/email

普通用户绑定或更换邮箱（校验当前会话未吊销；已有密码账号须同步校验 `currentPassword`，无密码账号免填；核销绑定发起账号 ID 的新邮箱验证码后在行锁与原邮箱条件下落库，唯一索引冲突返回 `EMAIL_ALREADY_EXISTS`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `email` | `string` | `body` | ✅ | 新邮箱地址，最大 255 字符 |
| `code` | `string` | `body` | ✅ | 6 位数字一次性邮箱验证码（`BIND_EMAIL` 用途） |
| `currentPassword` | `string` | `body` | ❌ | 当前登录密码，最大 128 字符；账号已有密码时必填，无密码账号可留空 |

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
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` / `INVALID_CURRENT_PASSWORD` / `EMAIL_UNCHANGED` / `EMAIL_CODE_INVALID` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` / `ACCOUNT_BANNED` / `ACCOUNT_DISABLED` |
| `404` | `USER_NOT_FOUND` |
| `409` | `EMAIL_ALREADY_EXISTS` |
| `429` | `LOGIN_ATTEMPTS_EXCEEDED` / `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/users/me/password

普通用户修改或首次设置登录密码（校验当前会话未吊销；已有密码账号须校验 `currentPassword`，无密码账号允许留空完成首设），并在同一事务中全量吊销本人全部活跃登录会话，同时清除 C 端刷新令牌 Cookie（前端需清理本地访问令牌并重新登录）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `currentPassword` | `string` | `body` | ❌ | 当前登录密码，最大 128 字符；账号已有密码时必填，无密码账号首次设密可留空 |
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

---

## GET /api/v1/users/me/oauth

普通用户查询本人已绑定的第三方 OAuth 账号列表。

**请求参数**

无请求参数（需在请求头携带有效 `Authorization: Bearer <accessToken>`）。

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": [
    {
      "provider": "GITHUB",
      "providerUsername": "octocat",
      "providerEmail": "octo@example.com",
      "boundAt": "2026-12-30T06:00:00Z"
    }
  ]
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

## POST /api/v1/users/me/oauth/{provider}/authorize

已登录普通用户发起绑定第三方账号授权（校验当前会话未吊销且尚未绑定该平台，state 绑定当前用户与会话 ID）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `provider` | `string` | `path` | ✅ | 平台标识：`github` / `google` |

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
| `400` | `OAUTH_PROVIDER_NOT_SUPPORTED` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` / `ACCOUNT_BANNED` / `ACCOUNT_DISABLED` |
| `409` | `OAUTH_PROVIDER_ALREADY_BOUND` |
| `429` | `TOO_MANY_REQUESTS` |
| `503` | `OAUTH_PROVIDER_DISABLED` |

---

## POST /api/v1/users/me/oauth/complete

已登录普通用户凭回调获得的 `BIND` 一次性票据完成第三方账号绑定（校验当前会话未吊销，且票据归属用户与会话 ID 一致，不要求第三方邮箱与站内邮箱相同）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `ticket` | `string` | `body` | ✅ | 回调跳转携带的 60 秒一次性授权凭证 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "provider": "GITHUB",
    "providerUsername": "octocat",
    "providerEmail": "octo@example.com",
    "boundAt": "2026-12-30T06:00:00Z"
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `OAUTH_TICKET_INVALID` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` / `ACCOUNT_BANNED` / `ACCOUNT_DISABLED` |
| `409` | `OAUTH_ACCOUNT_ALREADY_BOUND` / `OAUTH_PROVIDER_ALREADY_BOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## DELETE /api/v1/users/me/oauth/{provider}

已登录普通用户解绑指定第三方平台（校验当前会话未吊销并执行防锁死护栏，幂等）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `provider` | `string` | `path` | ✅ | 平台标识：`github` / `google` |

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
| `400` | `OAUTH_PROVIDER_NOT_SUPPORTED` / `OAUTH_UNBIND_LAST_LOGIN_METHOD` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` / `ACCOUNT_BANNED` / `ACCOUNT_DISABLED` |
| `429` | `TOO_MANY_REQUESTS` |

---

## GET /api/v1/admin/users

管理员分页检索普通用户列表（固定限定 `AccountType.USER`，按创建时间与 ID 降序排列）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `page` | `long` | `query` | ❌ | 页码，默认 `1`，最小 `1` |
| `size` | `long` | `query` | ❌ | 每页条数，默认 `20`，范围 `1`~`100` |
| `status` | `string` | `query` | ❌ | 账号状态筛选：`ACTIVE`=正常，`BANNED`=封禁，`DISABLED`=停用 |
| `keyword` | `string` | `query` | ❌ | 用户名、昵称或邮箱模糊匹配关键词，最大 100 字符 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "items": [
      {
        "id": "1928374655123456001",
        "username": "u_a8k3m9x2p1",
        "email": "fan@yozora.dev",
        "nickname": "夜空旅人",
        "avatarUrl": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456001.png",
        "status": "ACTIVE",
        "lastLoginAt": "2026-12-09T12:00:00Z",
        "createdAt": "2026-12-08T14:00:00Z"
      }
    ],
    "total": 1,
    "page": 1,
    "size": 20
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `429` | `TOO_MANY_REQUESTS` |

---

## GET /api/v1/users/me/oauth

普通用户查询本人已绑定的第三方 OAuth 账号列表。

**请求参数**

无请求参数（需在请求头携带有效 `Authorization: Bearer <accessToken>`）。

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": [
    {
      "provider": "GITHUB",
      "providerUsername": "octocat",
      "providerEmail": "octo@example.com",
      "boundAt": "2026-12-30T06:00:00Z"
    }
  ]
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

## POST /api/v1/users/me/oauth/{provider}/authorize

已登录普通用户发起绑定第三方账号授权（校验当前会话未吊销且尚未绑定该平台，state 绑定当前用户与会话 ID）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `provider` | `string` | `path` | ✅ | 平台标识：`github` / `google` |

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
| `400` | `OAUTH_PROVIDER_NOT_SUPPORTED` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` / `ACCOUNT_BANNED` / `ACCOUNT_DISABLED` |
| `409` | `OAUTH_PROVIDER_ALREADY_BOUND` |
| `429` | `TOO_MANY_REQUESTS` |
| `503` | `OAUTH_PROVIDER_DISABLED` |

---

## POST /api/v1/users/me/oauth/complete

已登录普通用户凭回调获得的 `BIND` 一次性票据完成第三方账号绑定（校验当前会话未吊销，且票据归属用户与会话 ID 一致，不要求第三方邮箱与站内邮箱相同）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `ticket` | `string` | `body` | ✅ | 回调跳转携带的 60 秒一次性授权凭证 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "provider": "GITHUB",
    "providerUsername": "octocat",
    "providerEmail": "octo@example.com",
    "boundAt": "2026-12-30T06:00:00Z"
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `OAUTH_TICKET_INVALID` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` / `ACCOUNT_BANNED` / `ACCOUNT_DISABLED` |
| `409` | `OAUTH_ACCOUNT_ALREADY_BOUND` / `OAUTH_PROVIDER_ALREADY_BOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## DELETE /api/v1/users/me/oauth/{provider}

已登录普通用户解绑指定第三方平台（校验当前会话未吊销并执行防锁死护栏，幂等）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `provider` | `string` | `path` | ✅ | 平台标识：`github` / `google` |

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
| `400` | `OAUTH_PROVIDER_NOT_SUPPORTED` / `OAUTH_UNBIND_LAST_LOGIN_METHOD` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` / `ACCOUNT_BANNED` / `ACCOUNT_DISABLED` |
| `429` | `TOO_MANY_REQUESTS` |

---

## GET /api/v1/admin/users/{userId}

管理员查看指定普通用户的完整详情（联查账号基础信息与资料扩展信息）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `userId` | `long` | `path` | ✅ | 普通用户主键 ID，须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "id": "1928374655123456001",
    "username": "u_a8k3m9x2p1",
    "email": "fan@yozora.dev",
    "nickname": "夜空旅人",
    "avatarUrl": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456001.png",
    "status": "ACTIVE",
    "bio": "每季必追轻百合与原创番",
    "gender": "UNKNOWN",
    "birthday": "2000-01-01",
    "lastLoginAt": "2026-12-09T12:00:00Z",
    "createdAt": "2026-12-08T14:00:00Z",
    "oauthIdentities": [
      {
        "provider": "GITHUB",
        "providerUsername": "octocat",
        "providerEmail": "octo@example.com",
        "boundAt": "2026-12-30T06:00:00Z"
      }
    ]
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `USER_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/admin/users/{userId}/status

管理员更新单个普通用户状态（仅允许 `ACTIVE` / `BANNED`，幂等；封禁时同事务全量吊销活跃会话）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `userId` | `long` | `path` | ✅ | 普通用户主键 ID，须大于 0 |
| `status` | `string` | `body` | ✅ | 目标状态，仅支持 `ACTIVE`=正常、`BANNED`=封禁 |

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
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `USER_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/admin/users/batch-status

管理员批量封禁或解封普通用户（去重批量 SQL 幂等更新，跳过不存在、已同状态或非普通用户 ID；封禁时同事务批量吊销活跃会话）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `userIds` | `string[]` | `body` | ✅ | 普通用户雪花 ID 字符串列表，非空，单次最多 100 条，每项须为正整数 |
| `status` | `string` | `body` | ✅ | 目标状态，仅支持 `ACTIVE`=正常、`BANNED`=封禁 |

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
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `429` | `TOO_MANY_REQUESTS` |

---

## GET /internal/v1/users/{userId}

内部跨服务接口（不经网关暴露），按账号主键直查用户基础摘要（不限 `accountType`，封禁或停用账号照常返回）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `userId` | `long` | `path` | ✅ | 账号主键 ID，须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "id": 1928374655123456001,
    "accountType": "USER",
    "username": "yozora_fan",
    "nickname": "夜空旅人",
    "avatarUrl": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456001.png",
    "status": "ACTIVE"
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` |
| `404` | `USER_NOT_FOUND` |

---

## POST /internal/v1/users/batch-query

内部跨服务接口（不经网关暴露），按账号 ID 列表去重批量查询基础摘要（不存在的 ID 自动跳过）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `userIds` | `long[]` | `body` | ✅ | 账号主键 ID 列表，非空，单次最多 100 条，元素须为正数 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": [
    {
      "id": 1928374655123456001,
      "accountType": "USER",
      "username": "yozora_fan",
      "nickname": "夜空旅人",
      "avatarUrl": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456001.png",
      "status": "ACTIVE"
    }
  ]
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
