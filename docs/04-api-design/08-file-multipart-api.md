# 文件分片上传接口文档（`yozora-file`）

通用错误码与统一响应结构参见 [00-error-codes.md](00-error-codes.md)，通用文件错误码参见 [01-file-api.md](01-file-api.md)。所有接口均须携带管理员 `Authorization: Bearer <accessToken>`，雪花 ID 字段均序列化为 `String`。

### 分片上传错误码（`FileApiCode`）

| HTTP 状态码 | 错误码 | 默认提示文案 |
| :--- | :--- | :--- |
| `404` | `FILE_UPLOAD_SESSION_NOT_FOUND` | 分片上传会话不存在 |
| `400` | `FILE_PART_INVALID` | 分片参数不合法 |
| `409` | `FILE_PART_INCOMPLETE` | 分片未完整上传或校验不匹配 |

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

管理员中止本人发起的分片上传会话，回收对象存储未合并分片并物理删除进行中的会话记录。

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
