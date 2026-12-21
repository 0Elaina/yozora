# 番剧多维度排行榜接口文档（`yozora-search`）

通用错误码与统一响应结构参见 [00-error-codes.md](00-error-codes.md)，搜索领域错误码参见 [16-search-api.md](16-search-api.md)。对外浏览器端接口（`/api/v1/**`）所有雪花 ID 字段均序列化为 `String`；`/api/v1/rankings/**` 公开免登录，`/api/v1/admin/rankings/**` 须携带管理员 `Authorization: Bearer <accessToken>`。

---

## GET /api/v1/rankings/animes

C 端查询多维度番剧排行榜（以 ES `yozora_animes` 为唯一权威数据源，按 `(version, type, categoryId)` 在 Redis 缓存完整 Top N 快照并按请求 `limit` 切片返回；仅包含已上架番剧，封面地址动态解析）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `type` | `string` | `query` | ❌ | 榜单维度，默认 `HOT`：`HOT`=综合热度榜，`AIRING`=连载新番榜（限定 `broadcastStatus=AIRING`），`SCORE`=高分口碑榜（严格限定 `ratingCount >= minRatingCount`），`FAVORITE`=热门收藏榜，`DANMAKU`=热议弹幕榜 |
| `categoryId` | `long` | `query` | ❌ | 可选主分类 ID（用于切分频道榜），须大于 0 |
| `limit` | `integer` | `query` | ❌ | 返回条数，默认 `20`，范围 `1`~`100`（受配置 `max-limit` 上限约束） |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "type": "HOT",
    "categoryId": "1928374655123456001",
    "updatedAt": "2026-12-21T06:00:00Z",
    "items": [
      {
        "rank": 1,
        "id": "1928374655123457001",
        "title": "葬送的芙莉莲",
        "originalTitle": "葬送のフリーレン",
        "coverUrl": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456002.webp",
        "category": {
          "id": "1928374655123456001",
          "code": "tv",
          "name": "TV动画"
        },
        "tags": [
          {
            "id": "1928374655123456101",
            "name": "奇幻"
          }
        ],
        "region": "JAPAN",
        "releaseYear": 2023,
        "releaseSeason": "AUTUMN",
        "broadcastWeekday": "FRIDAY",
        "totalEpisodes": 28,
        "publishedEpisodeCount": 28,
        "broadcastStatus": "FINISHED",
        "favoriteCount": 128,
        "danmakuCount": 356,
        "ratingCount": 42,
        "averageScore": 9.3,
        "commentCount": 18,
        "hotScore": 980.0
      }
    ]
  }
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `429` | `TOO_MANY_REQUESTS` |
| `503` | `SEARCH_ENGINE_UNAVAILABLE` |

---

## DELETE /api/v1/admin/rankings/animes/cache

管理员手动刷新全站番剧排行榜缓存（原子切换全局唯一 Redis 缓存代次标识，实现全维度与全分类榜单 O(1) 逻辑失效并避免版本过期回绕复用旧快照）。

**请求参数**

无请求参数。

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "cacheVersion": "9a7c2d6e5f1b4c3d8e9a0b1c2d3e4f50",
    "evictedAt": "2026-12-21T06:05:00Z"
  }
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `429` | `TOO_MANY_REQUESTS` |
