# 番剧搜索与索引运维接口文档（`yozora-search`）

通用错误码与统一响应结构参见 [00-error-codes.md](00-error-codes.md)。对外浏览器端接口（`/api/v1/**`）所有雪花 ID 字段均序列化为 `String`；`/api/v1/search/**` 公开免登录，`/api/v1/admin/search/**` 须携带管理员 `Authorization: Bearer <accessToken>`。

### 搜索领域错误码（`SearchApiCode`）

| HTTP 状态码 | 错误码 | 默认提示文案 |
| :--- | :--- | :--- |
| `409` | `SEARCH_REINDEX_IN_PROGRESS` | 番剧索引全量重建任务正在执行中，请勿重复触发 |
| `503` | `SEARCH_ENGINE_UNAVAILABLE` | 搜索引擎暂不可用，请稍后重试 |

---

## GET /api/v1/search/animes

C 端番剧全文检索、多维筛选与排序分页接口（仅返回已上架且未逻辑删除番剧，多标签按 `AND` 交集匹配；`keyword` 可空，非空时按标题、原名、别名、制作公司、标签、分类与简介加权匹配并返回 HTML 安全转义高亮片段）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `page` | `long` | `query` | ❌ | 页码，默认 `1`，最小 `1`（受限于 `10000` 检索窗口） |
| `size` | `long` | `query` | ❌ | 每页条数，默认 `20`，范围 `1`~`100` |
| `keyword` | `string` | `query` | ❌ | 搜索关键词，最大 `100` 字符；为空时按筛选条件浏览 |
| `categoryId` | `long` | `query` | ❌ | 所属主分类 ID，须大于 0 |
| `tagIds` | `long[]` | `query` | ❌ | 标签 ID 筛选列表（按 `AND` 交集匹配），最多 `10` 项，每项须大于 0 |
| `year` | `integer` | `query` | ❌ | 首播年份，范围 `1900`~`2100` |
| `season` | `string` | `query` | ❌ | 放送季度：`WINTER`=冬季，`SPRING`=春季，`SUMMER`=夏季，`AUTUMN`=秋季 |
| `region` | `string` | `query` | ❌ | 制作国家或地区：`JAPAN`=日本，`CHINA`=中国，`WESTERN`=欧美，`OTHER`=其他 |
| `broadcastStatus` | `string` | `query` | ❌ | 连载状态：`UPCOMING`=即将开播，`AIRING`=连载中，`FINISHED`=已完结 |
| `sort` | `string` | `query` | ❌ | 排序方式：`RELEVANCE`=相关度（有关键词时默认，无关键词自动降级为 `HOT`），`HOT`=综合热度（无关键词时默认），`SCORE`=评分（达最低人数门槛优先按均分倒序），`LATEST`=首播时间倒序，`NEWEST`=上架创建时间倒序 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "items": [
      {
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
        "highlights": {
          "title": "葬送的<mark>芙莉莲</mark>"
        }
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
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `429` | `TOO_MANY_REQUESTS` |
| `503` | `SEARCH_ENGINE_UNAVAILABLE` |

---

## GET /api/v1/search/animes/suggestions

C 端搜索框番剧标题、原名与别名联想接口，返回轻量番剧摘要卡片以便下拉框直接展示或跳转详情页。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `keyword` | `string` | `query` | ✅ | 联想关键词，非空，最大 `60` 字符 |
| `limit` | `integer` | `query` | ❌ | 返回条数上限，默认 `8`，范围 `1`~`20` |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": [
    {
      "id": "1928374655123457001",
      "title": "葬送的芙莉莲",
      "originalTitle": "葬送のフリーレン",
      "coverUrl": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456002.webp",
      "releaseYear": 2023,
      "categoryName": "TV动画",
      "averageScore": 9.3
    }
  ]
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `429` | `TOO_MANY_REQUESTS` |
| `503` | `SEARCH_ENGINE_UNAVAILABLE` |

---

## POST /api/v1/admin/search/animes/reindex

管理员异步触发番剧 ES 零停机全量重建（使用 Redis 互斥锁防并发重入，建新物理索引全量灌数、向新索引补刷窗口期并发变更、刷新并原子切换别名，确认切换成功后再回收旧物理索引）。

**请求参数**

无请求参数。

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "taskId": "044be179235744ce81425b1da8dafffc",
    "status": "RUNNING",
    "startedAt": "2026-12-21T05:30:00Z"
  }
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `202` | `SUCCESS` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `409` | `SEARCH_REINDEX_IN_PROGRESS` |
| `429` | `TOO_MANY_REQUESTS` |

---

## GET /api/v1/admin/search/animes/status

管理员查询当前番剧 ES 别名指向的物理索引、文档总数以及最近一次全量重建任务状态与进度。

**请求参数**

无请求参数。

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "alias": "yozora_animes",
    "activeIndices": [
      "yozora_animes_20261221053000123"
    ],
    "documentCount": 256,
    "lastReindex": {
      "taskId": "044be179235744ce81425b1da8dafffc",
      "status": "SUCCEEDED",
      "targetIndex": "yozora_animes_20261221053000123",
      "indexedCount": 256,
      "windowReplayedCount": 2,
      "startedAt": "2026-12-21T05:30:00Z",
      "finishedAt": "2026-12-21T05:30:04Z"
    }
  }
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `429` | `TOO_MANY_REQUESTS` |
| `503` | `SEARCH_ENGINE_UNAVAILABLE` |

---

## POST /api/v1/admin/search/animes/sync

管理员按番剧 ID 列表手动触发批量同步（已上架番剧从上游反查权威元数据与互动统计并 Upsert 至 ES，未上架或已删除番剧从 ES 删除）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `animeIds` | `string[]` | `body` | ✅ | 番剧雪花 ID 字符串列表，非空，单次最多 `100` 条，每项须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "requestedCount": 2,
    "upsertedCount": 1,
    "deletedCount": 1
  }
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `429` | `TOO_MANY_REQUESTS` |
| `503` | `SEARCH_ENGINE_UNAVAILABLE` |
