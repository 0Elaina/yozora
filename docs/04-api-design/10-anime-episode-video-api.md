# 番剧分集视频与播放源接口文档（`yozora-anime`）

通用错误码与统一响应结构参见 [00-error-codes.md](00-error-codes.md)，分集元数据接口参见 [07-anime-episode-api.md](07-anime-episode-api.md)。对外浏览器端接口（`/api/v1/**`）所有雪花 ID 字段均序列化为 `String`；C 端播放源接口公开免登录，`/api/v1/admin/**` 须携带管理员 `Authorization: Bearer <accessToken>`。

### 分集视频领域错误码（`AnimeApiCode`）

| HTTP 状态码 | 错误码 | 默认提示文案 |
| :--- | :--- | :--- |
| `404` | `EPISODE_NOT_FOUND` | 分集不存在 |
| `404` | `EPISODE_VIDEO_NOT_FOUND` | 分集视频不存在 |
| `404` | `EPISODE_VIDEO_NOT_READY` | 分集暂未就绪可播视频 |
| `409` | `EPISODE_VIDEO_TRANSCODING` | 该分集已有视频正在转码中 |
| `409` | `EPISODE_VIDEO_STATUS_INVALID` | 当前视频状态不允许此操作 |
| `400` | `EPISODE_VIDEO_FILE_INVALID` | 视频源文件不存在或不可用 |
| `409` | `EPISODE_VIDEO_DELETE_FORBIDDEN` | 当前生效或转码中的视频不可直接删除 |

---

## GET /api/v1/episodes/{episodeId}/play

C 端查询指定已上架分集的公开 HLS 多清晰度播放源（要求分集与所属番剧均为 `PUBLISHED` 且未删除，走按 `episodeId` 分键的 Redis 缓存）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `episodeId` | `long` | `path` | ✅ | 分集主键 ID，须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "episodeId": "1928374655123458001",
    "animeId": "1928374655123457001",
    "durationSeconds": 1440,
    "sourceWidth": 1920,
    "sourceHeight": 1080,
    "masterPlaylistUrl": "http://localhost:9000/yozora-public/hls/2026/12/1928374655123462001/master.m3u8",
    "variants": [
      {
        "label": "1080P",
        "width": 1920,
        "height": 1080,
        "videoBitrateKbps": 5000,
        "audioBitrateKbps": 192,
        "playlistUrl": "http://localhost:9000/yozora-public/hls/2026/12/1928374655123462001/1080p/index.m3u8"
      }
    ]
  }
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `404` | `EPISODE_NOT_FOUND` / `EPISODE_VIDEO_NOT_READY` |
| `429` | `TOO_MANY_REQUESTS` |

---

## GET /api/v1/admin/episodes/videos

管理员分页检索全站未废弃的分集视频转码列表（附带所属番剧与分集摘要信息，支持按状态、番剧或分集筛选并联动重试）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `page` | `long` | `query` | ❌ | 页码，默认 `1`，最小 `1` |
| `size` | `long` | `query` | ❌ | 每页条数，默认 `20`，范围 `1`~`100` |
| `status` | `string` | `query` | ❌ | 状态筛选：`PROCESSING` / `READY` / `FAILED` |
| `animeId` | `long` | `query` | ❌ | 按番剧 ID 筛选，须大于 0 |
| `episodeId` | `long` | `query` | ❌ | 按分集 ID 筛选，须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "items": [
      {
        "id": "1928374655123462001",
        "animeId": "1928374655123457001",
        "animeTitle": "星夜巡航记",
        "episodeId": "1928374655123458001",
        "episodeType": "MAIN",
        "episodeNumber": "1",
        "episodeTitle": "微光启程",
        "sourceFileId": "1928374655123459999",
        "attemptCount": 1,
        "status": "READY",
        "active": true,
        "durationSeconds": 1440,
        "errorMessage": null,
        "finishedAt": "2026-12-18T08:05:12Z",
        "createdAt": "2026-12-18T08:00:00Z",
        "updatedAt": "2026-12-18T08:05:12Z"
      }
    ],
    "total": 1,
    "page": 1,
    "size": 20
  }
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |

---

## GET /api/v1/admin/episodes/{episodeId}/videos

管理员查询指定未删除分集下所有未废弃的视频版本列表（按创建时间与 ID 倒序，含当前生效源、在途/失败记录及冷却期内可回滚版本）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `episodeId` | `long` | `path` | ✅ | 分集主键 ID，须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": [
    {
      "id": "1928374655123462001",
      "episodeId": "1928374655123458001",
      "sourceFileId": "1928374655123459999",
      "attemptCount": 1,
      "status": "READY",
      "active": true,
      "durationSeconds": 1440,
      "sourceWidth": 1920,
      "sourceHeight": 1080,
      "masterPlaylistUrl": "http://localhost:9000/yozora-public/hls/2026/12/1928374655123462001/master.m3u8",
      "variants": [
        {
          "label": "1080P",
          "width": 1920,
          "height": 1080,
          "videoBitrateKbps": 5000,
          "audioBitrateKbps": 192,
          "playlistUrl": "http://localhost:9000/yozora-public/hls/2026/12/1928374655123462001/1080p/index.m3u8"
        }
      ],
      "errorMessage": null,
      "finishedAt": "2026-12-18T08:05:12Z",
      "replacedAt": null,
      "createdAt": "2026-12-18T08:00:00Z",
      "updatedAt": "2026-12-18T08:05:12Z"
    }
  ]
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `EPISODE_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /api/v1/admin/episodes/{episodeId}/videos

管理员为指定分集认领私有原片资产并在同事务内写入 `episode_videos` 与 Outbox 触发异步 HLS 转码（同分集仅允许存在一条在途转码记录，不中断原生效视频播放；单个私有视频原片全局仅允许绑定一条视频版本生命周期，重转统一走重试接口）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `episodeId` | `long` | `path` | ✅ | 分集主键 ID，须大于 0 |
| `sourceFileId` | `long` | `body` | ✅ | 私有视频原片文件主键 ID，须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "videoId": "1928374655123462002"
  }
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` / `EPISODE_VIDEO_FILE_INVALID` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `EPISODE_NOT_FOUND` |
| `409` | `EPISODE_VIDEO_TRANSCODING` |
| `429` | `TOO_MANY_REQUESTS` |
| `503` | `SERVICE_UNAVAILABLE` |

---

## POST /api/v1/admin/episodes/{episodeId}/videos/{videoId}/retry

管理员就地重试指定分集下 `FAILED` 状态的视频版本，校验原片可用后在同事务内递增 `attemptCount`、重置为 `PROCESSING` 并写入 Outbox 重新投递转码请求。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `episodeId` | `long` | `path` | ✅ | 分集主键 ID，须大于 0 |
| `videoId` | `long` | `path` | ✅ | 分集视频版本主键 ID，须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功"
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` / `EPISODE_VIDEO_FILE_INVALID` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `EPISODE_NOT_FOUND` / `EPISODE_VIDEO_NOT_FOUND` |
| `409` | `EPISODE_VIDEO_TRANSCODING` / `EPISODE_VIDEO_STATUS_INVALID` |
| `429` | `TOO_MANY_REQUESTS` |
| `503` | `SERVICE_UNAVAILABLE` |

---

## PUT /api/v1/admin/episodes/{episodeId}/videos/{videoId}/activate

管理员在冷却期内将指定未删除且 `READY` 状态的历史视频版本切为分集当前生效播放源（原生效版本转入冷却期，已上架分集同步清理公开缓存）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `episodeId` | `long` | `path` | ✅ | 分集主键 ID，须大于 0 |
| `videoId` | `long` | `path` | ✅ | 目标分集视频版本主键 ID，须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功"
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `EPISODE_NOT_FOUND` / `EPISODE_VIDEO_NOT_FOUND` |
| `409` | `EPISODE_VIDEO_STATUS_INVALID` |
| `429` | `TOO_MANY_REQUESTS` |

---

## DELETE /api/v1/admin/episodes/{episodeId}/active-video

管理员解绑分集当前生效播放源（清空 `active_video_id` 并将原生效版本转入冷却期，幂等；已上架分集同步清理公开缓存）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `episodeId` | `long` | `path` | ✅ | 分集主键 ID，须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功"
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `EPISODE_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## DELETE /api/v1/admin/episodes/{episodeId}/videos/{videoId}

管理员立即废弃指定非生效、非转码中的历史或失败视频版本，并在同事务内写入 Outbox 通知 `yozora-file` 回收原片与公开桶 HLS 目录。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `episodeId` | `long` | `path` | ✅ | 分集主键 ID，须大于 0 |
| `videoId` | `long` | `path` | ✅ | 分集视频版本主键 ID，须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功"
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `EPISODE_NOT_FOUND` / `EPISODE_VIDEO_NOT_FOUND` |
| `409` | `EPISODE_VIDEO_DELETE_FORBIDDEN` |
| `429` | `TOO_MANY_REQUESTS` |
