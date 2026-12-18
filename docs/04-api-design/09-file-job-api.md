# 文件异步处理任务接口文档（`yozora-file`）

通用错误码与统一响应结构参见 [00-error-codes.md](00-error-codes.md)，通用文件错误码参见 [01-file-api.md](01-file-api.md)。管理端接口（`/api/v1/admin/**`）须携带管理员 `Authorization: Bearer <accessToken>` 且雪花 ID 序列化为 `String`；内部跨服务接口（`/internal/v1/**`）不经网关暴露，由微服务通过 `FileJobInternalClient` 调用。

### 处理任务错误码（`FileApiCode`）

| HTTP 状态码 | 错误码 | 默认提示文案 |
| :--- | :--- | :--- |
| `404` | `FILE_JOB_NOT_FOUND` | 文件处理任务不存在 |
| `409` | `FILE_JOB_ALREADY_RUNNING` | 该文件已有相同规格的处理任务正在进行 |
| `409` | `FILE_JOB_KEY_CONFLICT` | 幂等键已绑定其他处理任务参数 |
| `409` | `FILE_JOB_INVALID_STATUS` | 当前任务状态不允许此操作 |

---

## GET /api/v1/admin/files/jobs

管理员分页检索未逻辑删除的文件处理任务列表（关联填充源文件原始文件名，不含嵌套结果明细）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `page` | `long` | `query` | ❌ | 页码，默认 `1`，最小 `1` |
| `size` | `long` | `query` | ❌ | 每页条数，默认 `20`，范围 `1`~`100` |
| `status` | `string` | `query` | ❌ | 状态筛选：`PENDING` / `PROCESSING` / `SUCCEEDED` / `FAILED` |
| `jobType` | `string` | `query` | ❌ | 任务类型筛选：`VIDEO_HLS` |
| `sourceFileId` | `long` | `query` | ❌ | 按源文件 ID 筛选，须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "items": [
      {
        "id": "1928374655123461001",
        "jobType": "VIDEO_HLS",
        "sourceFileId": "1928374655123459999",
        "sourceOriginalName": "ep01.mkv",
        "specKey": "hls-abr-v1",
        "status": "SUCCEEDED",
        "attemptCount": 1,
        "errorMessage": null,
        "startedAt": "2026-12-16T12:00:05Z",
        "finishedAt": "2026-12-16T12:02:18Z",
        "createdAt": "2026-12-16T12:00:00Z",
        "updatedAt": "2026-12-16T12:02:18Z"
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

## GET /api/v1/admin/files/jobs/{jobId}

管理员查询指定未逻辑删除文件处理任务的完整详情（成功时返回带公开播放 URL 的多态结果视图）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `jobId` | `long` | `path` | ✅ | 任务主键 ID，须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "id": "1928374655123461001",
    "jobType": "VIDEO_HLS",
    "sourceFileId": "1928374655123459999",
    "sourceOriginalName": "ep01.mkv",
    "specKey": "hls-abr-v1",
    "status": "SUCCEEDED",
    "attemptCount": 1,
    "outputPrefix": "hls/2026/12/1928374655123461001/",
    "result": {
      "type": "VIDEO_HLS",
      "durationSeconds": 1440,
      "sourceWidth": 1920,
      "sourceHeight": 1080,
      "masterPlaylistKey": "hls/2026/12/1928374655123461001/master.m3u8",
      "masterPlaylistUrl": "http://localhost:9000/yozora-public/hls/2026/12/1928374655123461001/master.m3u8",
      "variants": [
        {
          "label": "1080P",
          "width": 1920,
          "height": 1080,
          "videoBitrateKbps": 5000,
          "audioBitrateKbps": 192,
          "playlistKey": "hls/2026/12/1928374655123461001/1080p/index.m3u8",
          "playlistUrl": "http://localhost:9000/yozora-public/hls/2026/12/1928374655123461001/1080p/index.m3u8"
        }
      ]
    },
    "errorMessage": null,
    "startedAt": "2026-12-16T12:00:05Z",
    "finishedAt": "2026-12-16T12:02:18Z",
    "createdAt": "2026-12-16T12:00:00Z",
    "updatedAt": "2026-12-16T12:02:18Z"
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `FILE_JOB_NOT_FOUND` |

---

## POST /api/v1/admin/files/jobs/{jobId}/retry

管理员手动重试失败状态（`FAILED`）且未删除的文件处理任务，核验源文件仍可用后重置为 `PENDING` 并重新投递调度消息。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `jobId` | `long` | `path` | ✅ | 任务主键 ID，须大于 0 |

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
| `404` | `FILE_JOB_NOT_FOUND` |
| `409` | `FILE_INVALID_STATUS` / `FILE_JOB_INVALID_STATUS` / `FILE_JOB_ALREADY_RUNNING` |
| `503` | `SERVICE_UNAVAILABLE` |

---

## POST /internal/v1/files/jobs

内部跨服务接口（不经网关暴露），原子认领源文件并创建异步处理任务后投递调度消息；支持可选幂等键与同规格活跃任务并发防重。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `sourceFileId` | `long` | `body` | ✅ | 源文件主键 ID，须大于 0（`VIDEO_HLS` 须为私有可用视频资产） |
| `jobType` | `string` | `body` | ✅ | 处理任务类型：`VIDEO_HLS`=视频多清晰度 HLS 转码 |
| `key` | `string` | `body` | ❌ | 可选请求幂等键，最大 128 字符（同参幂等返回原任务，异参返回 `409`） |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "id": 1928374655123461001,
    "jobType": "VIDEO_HLS",
    "sourceFileId": 1928374655123459999,
    "specKey": "hls-abr-v1",
    "status": "PENDING",
    "attemptCount": 0,
    "outputPrefix": "hls/2026/12/1928374655123461001/",
    "result": null,
    "errorMessage": null,
    "startedAt": null,
    "finishedAt": null,
    "createdAt": "2026-12-16T12:00:00Z",
    "updatedAt": "2026-12-16T12:00:00Z"
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` |
| `404` | `FILE_NOT_FOUND` |
| `409` | `FILE_INVALID_STATUS` / `FILE_JOB_KEY_CONFLICT` / `FILE_JOB_ALREADY_RUNNING` |
| `503` | `SERVICE_UNAVAILABLE` |

---

## GET /internal/v1/files/jobs/{jobId}

内部跨服务接口（不经网关暴露），查询指定未逻辑删除文件处理任务的状态与强类型多态结果。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `jobId` | `long` | `path` | ✅ | 任务主键 ID，须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "id": 1928374655123461001,
    "jobType": "VIDEO_HLS",
    "sourceFileId": 1928374655123459999,
    "specKey": "hls-abr-v1",
    "status": "SUCCEEDED",
    "attemptCount": 1,
    "outputPrefix": "hls/2026/12/1928374655123461001/",
    "result": {
      "type": "VIDEO_HLS",
      "durationSeconds": 1440,
      "sourceWidth": 1920,
      "sourceHeight": 1080,
      "masterPlaylistKey": "hls/2026/12/1928374655123461001/master.m3u8",
      "variants": [
        {
          "label": "1080P",
          "width": 1920,
          "height": 1080,
          "videoBitrateKbps": 5000,
          "audioBitrateKbps": 192,
          "playlistKey": "hls/2026/12/1928374655123461001/1080p/index.m3u8"
        }
      ]
    },
    "errorMessage": null,
    "startedAt": "2026-12-16T12:00:05Z",
    "finishedAt": "2026-12-16T12:02:18Z",
    "createdAt": "2026-12-16T12:00:00Z",
    "updatedAt": "2026-12-16T12:02:18Z"
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` |
| `404` | `FILE_JOB_NOT_FOUND` |

---

## POST /internal/v1/files/jobs/batch-query

内部跨服务接口（不经网关暴露），按任务 ID 列表去重批量查询未逻辑删除的文件处理任务详情（跳过不存在或已删除记录）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `jobIds` | `long[]` | `body` | ✅ | 任务主键 ID 列表，非空，单次最多 200 条，元素须为正数 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": [
    {
      "id": 1928374655123461001,
      "jobType": "VIDEO_HLS",
      "sourceFileId": 1928374655123459999,
      "specKey": "hls-abr-v1",
      "status": "SUCCEEDED",
      "attemptCount": 1,
      "outputPrefix": "hls/2026/12/1928374655123461001/",
      "result": {
        "type": "VIDEO_HLS",
        "durationSeconds": 1440,
        "sourceWidth": 1920,
        "sourceHeight": 1080,
        "masterPlaylistKey": "hls/2026/12/1928374655123461001/master.m3u8",
        "variants": []
      },
      "errorMessage": null,
      "startedAt": "2026-12-16T12:00:05Z",
      "finishedAt": "2026-12-16T12:02:18Z",
      "createdAt": "2026-12-16T12:00:00Z",
      "updatedAt": "2026-12-16T12:02:18Z"
    }
  ]
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` |

---

## POST /internal/v1/files/jobs/{jobId}/retry

内部跨服务接口（不经网关暴露），供上游业务服务对失败状态（`FAILED`）且未删除的文件处理任务就地发起重试并重新投递调度消息。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `jobId` | `long` | `path` | ✅ | 任务主键 ID，须大于 0 |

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
| `404` | `FILE_JOB_NOT_FOUND` |
| `409` | `FILE_INVALID_STATUS` / `FILE_JOB_INVALID_STATUS` / `FILE_JOB_ALREADY_RUNNING` |
| `503` | `SERVICE_UNAVAILABLE` |

---

## DELETE /internal/v1/files/jobs/{jobId}

内部跨服务接口（不经网关暴露），逻辑删除单个文件处理任务产物（幂等），底层公开桶目录由定时任务在过宽限期后按前缀批量物理清理。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `jobId` | `long` | `path` | ✅ | 任务主键 ID，须大于 0 |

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
| `404` | `FILE_JOB_NOT_FOUND` |

---

## POST /internal/v1/files/jobs/batch-delete

内部跨服务接口（不经网关暴露），供下游批量淘汰业务资源时按任务 ID 列表去重批量触发逻辑删除（跳过不存在或已删除记录，幂等）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `jobIds` | `long[]` | `body` | ✅ | 任务主键 ID 列表，非空，单次最多 200 条，元素须为正数 |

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
