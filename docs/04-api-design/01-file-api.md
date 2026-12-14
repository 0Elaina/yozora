# 文件服务接口文档（`yozora-file`）

通用错误码与统一响应结构参见 [00-error-codes.md](00-error-codes.md)。对外浏览器端接口（`/api/v1/**`）所有雪花 ID 字段均序列化为 `String`；内部跨服务接口（`/internal/v1/**`）不经网关暴露，仅由微服务通过 `yozora-file-api` OpenFeign 调用。

### 文件领域错误码（`FileApiCode`）

| HTTP 状态码 | 错误码 | 默认提示文案 |
| :--- | :--- | :--- |
| `404` | `FILE_NOT_FOUND` | 文件不存在 |
| `409` | `FILE_OBJECT_NOT_UPLOADED` | 文件尚未上传至对象存储 |
| `409` | `FILE_UPLOAD_EXPIRED` | 上传凭证已过期，请重新申请 |
| `409` | `FILE_INVALID_STATUS` | 当前文件状态不允许此操作 |
| `413` | `FILE_SIZE_EXCEEDED` | 文件大小超过限制 |
| `415` | `FILE_TYPE_NOT_SUPPORTED` | 不支持的文件类型 |
| `415` | `FILE_CONTENT_INVALID` | 文件内容异常或与声明类型不符 |
| `503` | `FILE_STORAGE_UNAVAILABLE` | 对象存储服务暂不可用 |
| `404` | `FILE_UPLOAD_SESSION_NOT_FOUND` | 分片上传会话不存在 |
| `400` | `FILE_PART_INVALID` | 分片参数不合法 |
| `409` | `FILE_PART_INCOMPLETE` | 分片未完整上传或校验不匹配 |

---

## POST /api/v1/files/uploads/presign

普通用户申请单文件直传预签名凭证（仅允许公开文件，上限由 `user-max-size` 控制；具体业务场景的文件大类约束由上游业务接口校验）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `originalName` | `string` | `body` | ✅ | 原始文件名，最大 255 字符，有扩展名须与 `contentType` 匹配 |
| `contentType` | `string` | `body` | ✅ | 文件 MIME 类型，支持 `image/jpeg`（兼容 `image/jpg`）、`image/png`、`image/webp`、`video/mp4`（兼容 `video/x-m4v`）、`video/x-matroska`（兼容 `application/x-matroska`）、`video/webm`、`video/quicktime` |
| `fileSize` | `long` | `body` | ✅ | 文件字节大小，须大于 0 且不超过用户端上限（默认 5MB） |
| `visibility` | `string` | `body` | ❌ | 访问可见性，默认 `PUBLIC`（`PUBLIC`=公开，`PRIVATE`=私有；普通用户仅允许 `PUBLIC`） |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "fileId": "1928374655123456001",
    "uploadUrl": "http://localhost:9000/yozora-private/staging/images/2026/12/1928374655123456001.png?X-Amz-Algorithm=...",
    "method": "PUT",
    "headers": {
      "Content-Type": "image/png"
    },
    "expiresAt": "2026-12-04T16:15:00Z"
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `413` | `FILE_SIZE_EXCEEDED` |
| `415` | `FILE_TYPE_NOT_SUPPORTED` |
| `503` | `FILE_STORAGE_UNAVAILABLE` |

---

## POST /api/v1/files/uploads/{fileId}/complete

普通用户直传对象存储后调用，服务端核验对象存在性、真实大小与头部魔数并将记录置为 `AVAILABLE`（重复调用幂等）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `fileId` | `long` | `path` | ✅ | 文件主键 ID，须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "id": "1928374655123456001",
    "category": "IMAGE",
    "visibility": "PUBLIC",
    "objectKey": "images/2026/12/1928374655123456001.png",
    "url": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456001.png",
    "originalName": "avatar.png",
    "contentType": "image/png",
    "fileSize": 102400,
    "status": "AVAILABLE",
    "uploaderId": "1001",
    "uploaderType": "USER",
    "boundAt": null,
    "createdAt": "2026-12-04T16:00:00Z"
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `FILE_NOT_FOUND` |
| `409` | `FILE_OBJECT_NOT_UPLOADED` / `FILE_UPLOAD_EXPIRED` / `FILE_INVALID_STATUS` |
| `413` | `FILE_SIZE_EXCEEDED` |
| `415` | `FILE_CONTENT_INVALID` / `FILE_TYPE_NOT_SUPPORTED` |
| `503` | `FILE_STORAGE_UNAVAILABLE` |

---

## GET /api/v1/files/{fileId}

普通用户查询本人上传的未删除文件详情。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `fileId` | `long` | `path` | ✅ | 文件主键 ID，须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "id": "1928374655123456001",
    "category": "IMAGE",
    "visibility": "PUBLIC",
    "objectKey": "images/2026/12/1928374655123456001.png",
    "url": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456001.png",
    "originalName": "avatar.png",
    "contentType": "image/png",
    "fileSize": 102400,
    "status": "AVAILABLE",
    "uploaderId": "1001",
    "uploaderType": "USER",
    "boundAt": null,
    "createdAt": "2026-12-04T16:00:00Z"
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `FILE_NOT_FOUND` |

---

## POST /api/v1/admin/files/uploads/presign

管理员申请单文件直传预签名凭证（支持 `PUBLIC` 与 `PRIVATE` 可见性，上限由 `admin-max-size` 控制）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `originalName` | `string` | `body` | ✅ | 原始文件名，最大 255 字符，有扩展名须与 `contentType` 匹配 |
| `contentType` | `string` | `body` | ✅ | 文件 MIME 类型，支持 `image/jpeg`（兼容 `image/jpg`）、`image/png`、`image/webp`、`video/mp4`（兼容 `video/x-m4v`）、`video/x-matroska`（兼容 `application/x-matroska`）、`video/webm`、`video/quicktime` |
| `fileSize` | `long` | `body` | ✅ | 文件字节大小，须大于 0 且不超过管理端上限（默认 10MB） |
| `visibility` | `string` | `body` | ❌ | 访问可见性，默认 `PUBLIC`（`PUBLIC`=公开，`PRIVATE`=私有） |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "fileId": "1928374655123456002",
    "uploadUrl": "http://localhost:9000/yozora-private/staging/images/2026/12/1928374655123456002.webp?X-Amz-Algorithm=...",
    "method": "PUT",
    "headers": {
      "Content-Type": "image/webp"
    },
    "expiresAt": "2026-12-04T16:15:00Z"
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `413` | `FILE_SIZE_EXCEEDED` |
| `415` | `FILE_TYPE_NOT_SUPPORTED` |
| `503` | `FILE_STORAGE_UNAVAILABLE` |

---

## POST /api/v1/admin/files/uploads/{fileId}/complete

管理员直传对象存储后确认完成并执行元信息与魔数校验（私有文件确认成功后附带短效预签名访问链接）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `fileId` | `long` | `path` | ✅ | 文件主键 ID，须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "id": "1928374655123456002",
    "category": "IMAGE",
    "visibility": "PUBLIC",
    "objectKey": "images/2026/12/1928374655123456002.webp",
    "url": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456002.webp",
    "originalName": "cover.webp",
    "contentType": "image/webp",
    "fileSize": 256000,
    "status": "AVAILABLE",
    "uploaderId": "1",
    "uploaderType": "ADMIN",
    "boundAt": null,
    "createdAt": "2026-12-04T16:00:00Z"
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `FILE_NOT_FOUND` |
| `409` | `FILE_OBJECT_NOT_UPLOADED` / `FILE_UPLOAD_EXPIRED` / `FILE_INVALID_STATUS` |
| `413` | `FILE_SIZE_EXCEEDED` |
| `415` | `FILE_CONTENT_INVALID` / `FILE_TYPE_NOT_SUPPORTED` |
| `503` | `FILE_STORAGE_UNAVAILABLE` |

---

## GET /api/v1/admin/files

管理员分页检索文件资产列表（私有文件在列表页不批量签发临时链接，`url` 返回 `null`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `page` | `long` | `query` | ❌ | 页码，默认 `1`，最小 `1` |
| `size` | `long` | `query` | ❌ | 每页条数，默认 `20`，范围 `1`~`100` |
| `status` | `string` | `query` | ❌ | 状态筛选：`UPLOADING` / `AVAILABLE` / `FAILED` / `EXPIRED` / `DELETED` |
| `category` | `string` | `query` | ❌ | 大类筛选：`IMAGE` / `VIDEO` |
| `visibility` | `string` | `query` | ❌ | 可见性筛选：`PUBLIC` / `PRIVATE` |
| `uploaderId` | `long` | `query` | ❌ | 按上传者账号 ID 筛选 |
| `keyword` | `string` | `query` | ❌ | 按原始文件名模糊匹配，最大 100 字符 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "items": [
      {
        "id": "1928374655123456002",
        "category": "IMAGE",
        "visibility": "PUBLIC",
        "objectKey": "images/2026/12/1928374655123456002.webp",
        "url": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456002.webp",
        "originalName": "cover.webp",
        "contentType": "image/webp",
        "fileSize": 256000,
        "status": "AVAILABLE",
        "uploaderId": "1",
        "uploaderType": "ADMIN",
        "boundAt": "2026-12-04T16:01:00Z",
        "createdAt": "2026-12-04T16:00:00Z"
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
| `400` | `VALIDATION_FAILED` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |

---

## GET /api/v1/admin/files/{fileId}

管理员查看任意文件详情（可用状态的 `PRIVATE` 文件动态签发短效预签名访问链接）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `fileId` | `long` | `path` | ✅ | 文件主键 ID，须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "id": "1928374655123456002",
    "category": "IMAGE",
    "visibility": "PRIVATE",
    "objectKey": "images/2026/12/1928374655123456002.webp",
    "url": "http://localhost:9000/yozora-private/images/2026/12/1928374655123456002.webp?X-Amz-Algorithm=...",
    "originalName": "cover.webp",
    "contentType": "image/webp",
    "fileSize": 256000,
    "status": "AVAILABLE",
    "uploaderId": "1",
    "uploaderType": "ADMIN",
    "boundAt": null,
    "createdAt": "2026-12-04T16:00:00Z"
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `FILE_NOT_FOUND` |
| `503` | `FILE_STORAGE_UNAVAILABLE` |

---

## DELETE /api/v1/admin/files/{fileId}

管理员同步逻辑删除指定文件（幂等），底层对象由定时任务在超过宽限期后批量物理清理。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `fileId` | `long` | `path` | ✅ | 文件主键 ID，须大于 0 |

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
| `404` | `FILE_NOT_FOUND` |

---

## POST /api/v1/admin/files/multipart/init

管理员初始化大文件分片直传会话（固定落私有桶，由服务端统一计算分片大小与总片数）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `originalName` | `string` | `body` | ✅ | 原始文件名，最大 255 字符 |
| `contentType` | `string` | `body` | ❌ | 文件 MIME 类型，最大 128 字符；缺省或为 `application/octet-stream` 时按 `originalName` 扩展名推导白名单类型，否则须与扩展名匹配 |
| `fileSize` | `long` | `body` | ✅ | 文件总字节数，须大于 0 且不超过 `max-file-size`（默认 5GB） |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "sessionId": "1928374655123459001",
    "partSize": 10485760,
    "totalParts": 120,
    "expiresAt": "2026-12-15T12:00:00Z"
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `413` | `FILE_SIZE_EXCEEDED` |
| `415` | `FILE_TYPE_NOT_SUPPORTED` |
| `503` | `FILE_STORAGE_UNAVAILABLE` |

---

## POST /api/v1/admin/files/multipart/{sessionId}/parts/presign

管理员为本人发起的活跃分片会话批量申请分片直传预签名链接（去重按序返回，单次上限由 `max-presign-parts-per-request` 控制）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `sessionId` | `long` | `path` | ✅ | 分片上传会话 ID，须大于 0 |
| `partNumbers` | `integer[]` | `body` | ✅ | 分片编号列表，非空，元素须在 `1`~`totalParts` 范围内，单次最多 `100`（请求体上限 `200`） |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": [
    {
      "partNumber": 1,
      "uploadUrl": "http://localhost:9000/yozora-private/videos/2026/12/a1b2c3d4e5f64789a0b1c2d3e4f50617.mkv?partNumber=1&uploadId=...&X-Amz-Algorithm=...",
      "method": "PUT",
      "expiresAt": "2026-12-14T12:15:00Z"
    }
  ]
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `FILE_PART_INVALID` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `FILE_UPLOAD_SESSION_NOT_FOUND` |
| `409` | `FILE_UPLOAD_EXPIRED` / `FILE_INVALID_STATUS` |
| `503` | `FILE_STORAGE_UNAVAILABLE` |

---

## GET /api/v1/admin/files/multipart/{sessionId}/parts

管理员查询本人发起的活跃分片会话进度及对象存储侧已上传分片列表（用于断点续传合并 ETag）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `sessionId` | `long` | `path` | ✅ | 分片上传会话 ID，须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "sessionId": "1928374655123459001",
    "status": "INITIATED",
    "originalName": "ep01.mkv",
    "contentType": "video/x-matroska",
    "fileSize": 1258291200,
    "partSize": 10485760,
    "totalParts": 120,
    "expiresAt": "2026-12-15T12:00:00Z",
    "uploadedParts": [
      {
        "partNumber": 1,
        "etag": "d41d8cd98f00b204e9800998ecf8427e",
        "size": 10485760
      }
    ]
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `FILE_UPLOAD_SESSION_NOT_FOUND` |
| `409` | `FILE_UPLOAD_EXPIRED` / `FILE_INVALID_STATUS` |
| `503` | `FILE_STORAGE_UNAVAILABLE` |

---

## POST /api/v1/admin/files/multipart/{sessionId}/complete

管理员提交全部分片编号与 ETag 触发合片，校验真实体积与头部魔数通过后落库 `file_objects` 并返回可用资产详情（重复调用幂等）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `sessionId` | `long` | `path` | ✅ | 分片上传会话 ID，须大于 0 |
| `parts` | `object[]` | `body` | ✅ | 已上传分片列表，非空且数量须等于 `totalParts`，分片号须完整覆盖 `1`~`totalParts` 无重复 |
| `parts[].partNumber` | `integer` | `body` | ✅ | 分片编号，须大于 0 |
| `parts[].etag` | `string` | `body` | ✅ | 分片上传返回的 ETag（兼容带双引号与去引号格式），最大 128 字符 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "id": "1928374655123459999",
    "category": "VIDEO",
    "visibility": "PRIVATE",
    "objectKey": "videos/2026/12/a1b2c3d4e5f64789a0b1c2d3e4f50617.mkv",
    "url": "http://localhost:9000/yozora-private/videos/2026/12/a1b2c3d4e5f64789a0b1c2d3e4f50617.mkv?X-Amz-Algorithm=...",
    "originalName": "ep01.mkv",
    "contentType": "video/x-matroska",
    "fileSize": 1258291200,
    "status": "AVAILABLE",
    "uploaderId": "1",
    "uploaderType": "ADMIN",
    "boundAt": null,
    "createdAt": "2026-12-14T12:20:00Z"
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `FILE_PART_INVALID` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `FILE_UPLOAD_SESSION_NOT_FOUND` / `FILE_NOT_FOUND` |
| `409` | `FILE_PART_INCOMPLETE` / `FILE_UPLOAD_EXPIRED` / `FILE_INVALID_STATUS` |
| `413` | `FILE_SIZE_EXCEEDED` |
| `415` | `FILE_CONTENT_INVALID` / `FILE_TYPE_NOT_SUPPORTED` |
| `503` | `FILE_STORAGE_UNAVAILABLE` |

---

## DELETE /api/v1/admin/files/multipart/{sessionId}

管理员中止本人发起的分片上传会话并回收对象存储未合并分片（已中止状态重复调用幂等）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `sessionId` | `long` | `path` | ✅ | 分片上传会话 ID，须大于 0 |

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
| `404` | `FILE_UPLOAD_SESSION_NOT_FOUND` |
| `409` | `FILE_INVALID_STATUS` |
| `503` | `FILE_STORAGE_UNAVAILABLE` |

---

## GET /internal/v1/files/{fileId}

内部跨服务接口（不经网关暴露），供下游服务凭 `fileId` 校验文件状态、可见性、大类与上传者归属。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `fileId` | `long` | `path` | ✅ | 文件主键 ID，须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "id": 1928374655123456001,
    "category": "IMAGE",
    "visibility": "PUBLIC",
    "objectKey": "images/2026/12/1928374655123456001.png",
    "url": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456001.png",
    "originalName": "avatar.png",
    "contentType": "image/png",
    "fileSize": 102400,
    "status": "AVAILABLE",
    "uploaderId": 1001,
    "uploaderType": "USER",
    "createdAt": "2026-12-04T16:00:00Z"
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` |
| `404` | `FILE_NOT_FOUND` |

---

## POST /internal/v1/files/batch-query

内部跨服务接口（不经网关暴露），按文件 ID 列表去重批量查询文件元数据（不存在的 ID 自动跳过）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `fileIds` | `long[]` | `body` | ✅ | 文件主键 ID 列表，非空，单次最多 100 条，元素须为正数 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": [
    {
      "id": 1928374655123456001,
      "category": "IMAGE",
      "visibility": "PUBLIC",
      "objectKey": "images/2026/12/1928374655123456001.png",
      "url": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456001.png",
      "originalName": "avatar.png",
      "contentType": "image/png",
      "fileSize": 102400,
      "status": "AVAILABLE",
      "uploaderId": 1001,
      "uploaderType": "USER",
      "createdAt": "2026-12-04T16:00:00Z"
    }
  ]
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` |

---

## POST /internal/v1/files/batch-claim

内部跨服务接口（不经网关暴露），在行级排他锁保护下按条目批量核验文件存在性、可用状态及调用方前置断言并原子回写 `bound_at`（任意一项不满足整体拒绝，已认领记录幂等放行）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `items` | `object[]` | `body` | ✅ | 待认领文件项列表，非空，单次最多 100 条 |
| `items[].fileId` | `long` | `body` | ✅ | 文件主键 ID，须大于 0 |
| `items[].category` | `string` | `body` | ❌ | 期望文件大类：`IMAGE` / `VIDEO` |
| `items[].visibility` | `string` | `body` | ❌ | 期望访问可见性：`PUBLIC` / `PRIVATE` |
| `items[].uploaderId` | `long` | `body` | ❌ | 期望上传者账号 ID |
| `items[].uploaderType` | `string` | `body` | ❌ | 期望上传者账号类型：`USER` / `ADMIN` |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": [
    {
      "id": 1928374655123456001,
      "category": "IMAGE",
      "visibility": "PUBLIC",
      "objectKey": "images/2026/12/1928374655123456001.png",
      "url": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456001.png",
      "originalName": "avatar.png",
      "contentType": "image/png",
      "fileSize": 102400,
      "status": "AVAILABLE",
      "uploaderId": 1001,
      "uploaderType": "USER",
      "createdAt": "2026-12-04T16:00:00Z"
    }
  ]
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` |
| `404` | `FILE_NOT_FOUND` |
| `409` | `FILE_INVALID_STATUS` |

---

## DELETE /internal/v1/files/{fileId}

内部跨服务接口（不经网关暴露），供下游业务替换或删除关联资源时触发旧文件逻辑删除（幂等）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `fileId` | `long` | `path` | ✅ | 文件主键 ID，须大于 0 |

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
| `404` | `FILE_NOT_FOUND` |

---

## POST /internal/v1/files/batch-delete

内部跨服务接口（不经网关暴露），供下游批量删除业务资源时按文件 ID 列表去重批量触发逻辑删除（跳过不存在或已删除记录，幂等）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `fileIds` | `long[]` | `body` | ✅ | 文件主键 ID 列表，非空，单次最多 200 条，元素须为正数 |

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
