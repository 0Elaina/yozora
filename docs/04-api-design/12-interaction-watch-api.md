# 观看历史与播放进度接口文档（`yozora-interaction`）

通用错误码与统一响应结构参见 [00-error-codes.md](00-error-codes.md)。对外浏览器端接口（`/api/v1/**`）所有雪花 ID 字段均序列化为 `String`；本文件全部接口均须携带普通用户 `Authorization: Bearer <accessToken>`。

### 互动领域错误码（`InteractionApiCode`）

| HTTP 状态码 | 错误码 | 默认提示文案 |
| :--- | :--- | :--- |
| `400` | `WATCH_EPISODE_UNAVAILABLE` | 该分集暂不可播或已下架 |

---

## PUT /api/v1/watch-progress/{episodeId}

普通用户上报分集播放进度（服务端校验分集与番剧均已上架且具备有效时长，超限时自动钳制，按可配置比例默认 `90%` 粘性更新 `episode_progresses` 并同步刷新 `watch_histories`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `episodeId` | `long` | `path` | ✅ | 分集主键 ID，须大于 0 |
| `progressSeconds` | `integer` | `body` | ✅ | 当前播放进度（秒），最小 `0`，超过分集真实时长时自动钳制 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "episodeId": "1928374655123458001",
    "animeId": "1928374655123457001",
    "progressSeconds": 845,
    "durationSeconds": 1440,
    "completed": false,
    "watchedAt": "2026-12-19T08:10:00Z"
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` / `WATCH_EPISODE_UNAVAILABLE` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `EPISODE_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## GET /api/v1/watch-progress/episodes/{episodeId}

普通用户查询单集断点续播进度（纯本地查询；未观看过该分集时返回 `200` 且省略 `data`）。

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
    "progressSeconds": 845,
    "durationSeconds": 1440,
    "completed": false,
    "watchedAt": "2026-12-19T08:10:00Z"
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

## GET /api/v1/watch-progress/animes/{animeId}

普通用户查询指定番剧下已观看过的全部分集进度与已看完标记（按最近观看时间与分集 ID 倒序返回）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `animeId` | `long` | `path` | ✅ | 番剧主键 ID，须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": [
    {
      "episodeId": "1928374655123458001",
      "animeId": "1928374655123457001",
      "progressSeconds": 1410,
      "durationSeconds": 1440,
      "completed": true,
      "watchedAt": "2026-12-19T08:10:00Z"
    }
  ]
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

## GET /api/v1/watch-histories

普通用户按最近观看时间倒序分页查询番剧维度观看历史，批量回填番剧与分集摘要并标注 `animeAvailable` 与 `episodeAvailable`（已下架或已删除条目保留以便清理）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `page` | `long` | `query` | ❌ | 页码，默认 `1`，最小 `1` |
| `size` | `long` | `query` | ❌ | 每页条数，默认 `20`，范围 `1`~`100` |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "items": [
      {
        "animeId": "1928374655123457001",
        "title": "葬送的芙莉莲",
        "originalTitle": "葬送のフリーレン",
        "coverUrl": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456002.webp",
        "totalEpisodes": 28,
        "publishedEpisodeCount": 28,
        "broadcastStatus": "FINISHED",
        "animeAvailable": true,
        "episodeId": "1928374655123458001",
        "episodeType": "MAIN",
        "episodeNumber": "1",
        "episodeTitle": "冒险的终点",
        "episodeAvailable": true,
        "progressSeconds": 845,
        "durationSeconds": 1440,
        "completed": false,
        "watchedAt": "2026-12-19T08:10:00Z"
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

## DELETE /api/v1/watch-histories/{animeId}

普通用户幂等删除单部番剧的观看历史（仅删除 `watch_histories`，不清除 `episode_progresses` 中的分集进度与已看标记）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `animeId` | `long` | `path` | ✅ | 番剧主键 ID，须大于 0 |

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

## POST /api/v1/watch-histories/batch-delete

普通用户幂等批量删除指定番剧列表的观看历史（仅删除 `watch_histories`，不清除分集进度与已看标记）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `animeIds` | `string[]` | `body` | ✅ | 番剧雪花 ID 字符串列表，非空，单次最多 100 条，每项须为正整数 |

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

## DELETE /api/v1/watch-histories

普通用户一键清空全部观看历史记录（仅清空本人 `watch_histories`，不清除分集进度与已看标记）。

**请求参数**

无请求参数。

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
| `403` | `FORBIDDEN` |
| `429` | `TOO_MANY_REQUESTS` |
