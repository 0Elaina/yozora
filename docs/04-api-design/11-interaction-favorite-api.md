# 番剧收藏与互动概览接口文档（`yozora-interaction`）

通用错误码与统一响应结构参见 [00-error-codes.md](00-error-codes.md)。对外浏览器端接口（`/api/v1/**`）所有雪花 ID 字段均序列化为 `String`；`/api/v1/favorites/**` 须携带普通用户 `Authorization: Bearer <accessToken>`，`/api/v1/interactions/animes/{animeId}` 公开免登录并兼容普通用户登录态。

### 互动领域错误码（`InteractionApiCode`）

| HTTP 状态码 | 错误码 | 默认提示文案 |
| :--- | :--- | :--- |
| `400` | `FAVORITE_ANIME_UNAVAILABLE` | 该番剧未上架或已下架，暂不可收藏 |

---

## PUT /api/v1/favorites/{animeId}

普通用户幂等收藏指定已上架番剧（事务外校验番剧存在且上架，本地事务内按实际新增行数原子递增收藏人数）。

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
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` / `FAVORITE_ANIME_UNAVAILABLE` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `ANIME_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## DELETE /api/v1/favorites/{animeId}

普通用户幂等取消收藏指定番剧（不校验番剧当前状态，确保已下架或已删除番剧可随时取消，本地事务内按实际删除行数原子递减收藏人数）。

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

## GET /api/v1/favorites

普通用户按收藏时间倒序分页查询「我的收藏」列表，批量回填番剧基础摘要并标注是否仍处于上架可用状态（已下架或已删除番剧保留条目并标记 `available: false`）。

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
        "releaseYear": 2023,
        "releaseSeason": "AUTUMN",
        "totalEpisodes": 28,
        "publishedEpisodeCount": 28,
        "broadcastStatus": "FINISHED",
        "available": true,
        "favoritedAt": "2026-12-19T06:30:00Z"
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

## GET /api/v1/interactions/animes/{animeId}

查询番剧详情页互动概览（公开免登录，不跨服务校验番剧存在性；返回收藏人数、可见弹幕总数、有效评分人数与均分、可见主楼评论总数，仅当携带普通用户登录态时同步返回 `favorited`、`lastWatched` 与 `myReview`，游客或管理员访问时均为 `null`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `animeId` | `long` | `path` | ✅ | 番剧主键 ID，须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "animeId": "1928374655123457001",
    "favoriteCount": 128,
    "danmakuCount": 356,
    "ratingCount": 42,
    "averageScore": 9.3,
    "commentCount": 18,
    "favorited": true,
    "lastWatched": {
      "episodeId": "1928374655123458001",
      "progressSeconds": 845,
      "durationSeconds": 1440,
      "completed": false,
      "watchedAt": "2026-12-19T08:10:00Z"
    },
    "myReview": {
      "id": "1928374655123463001",
      "animeId": "1928374655123457001",
      "score": 9,
      "content": "节奏温柔治愈，作画和配乐都很顶",
      "likeCount": 12,
      "status": "NORMAL",
      "createdAt": "2026-12-20T06:00:00Z",
      "updatedAt": "2026-12-20T06:00:00Z"
    }
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /internal/v1/stats/animes/batch-query

内部跨服务接口（不经网关暴露），按番剧 ID 列表批量查询 `anime_stats` 互动统计快照（尚未产生统计行的番剧自动省略）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `animeIds` | `long[]` | `body` | ✅ | 番剧主键 ID 列表，非空，单次最多 `200` 条，元素须为正数 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": [
    {
      "animeId": 1928374655123457001,
      "favoriteCount": 128,
      "danmakuCount": 356,
      "ratingCount": 42,
      "ratingSum": 391,
      "commentCount": 18
    }
  ]
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
