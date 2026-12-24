# 番剧目录接口文档（`yozora-anime`）

通用错误码与统一响应结构参见 [00-error-codes.md](00-error-codes.md)。对外浏览器端接口（`/api/v1/**`）所有雪花 ID 字段均序列化为 `String`；`/api/v1/animes/**` 公开免登录，`/api/v1/admin/**` 须携带管理员 `Authorization: Bearer <accessToken>`。

### 番剧目录领域错误码（`AnimeApiCode`）

| HTTP 状态码 | 错误码 | 默认提示文案 |
| :--- | :--- | :--- |
| `404` | `ANIME_NOT_FOUND` | 番剧不存在 |
| `400` | `ANIME_FILE_INVALID` | 封面或头图文件不可用或无权使用 |
| `400` | `ANIME_COVER_REQUIRED` | 番剧上架前必须先设置封面图 |
| `400` | `ANIME_PUBLISH_STATUS_INVALID` | 目标上下架状态不合法 |
| `409` | `ANIME_DELETE_FORBIDDEN` | 已上架番剧不可直接删除，请先下架 |

---

## GET /api/v1/animes

C 端按分类、标签、年份、季度、地区、连载状态与排序方式分页检索已上架番剧（多标签按 `AND` 交集匹配，仅返回启用状态的关联标签）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `page` | `long` | `query` | ❌ | 页码，默认 `1`，最小 `1` |
| `size` | `long` | `query` | ❌ | 每页条数，默认 `20`，范围 `1`~`100` |
| `categoryId` | `long` | `query` | ❌ | 所属主分类 ID，须为正整数 |
| `tagIds` | `long[]` | `query` | ❌ | 标签 ID 筛选列表（按 `AND` 交集匹配），最多 10 项，每项须为正整数 |
| `year` | `integer` | `query` | ❌ | 首播年份，范围 `1900`~`2100` |
| `season` | `string` | `query` | ❌ | 放送季度：`WINTER`=冬季，`SPRING`=春季，`SUMMER`=夏季，`AUTUMN`=秋季 |
| `region` | `string` | `query` | ❌ | 制作国家或地区：`JAPAN`=日本，`CHINA`=中国，`WESTERN`=欧美，`OTHER`=其他 |
| `broadcastStatus` | `string` | `query` | ❌ | 连载状态：`UPCOMING`=即将开播，`AIRING`=连载中，`FINISHED`=已完结 |
| `sort` | `string` | `query` | ❌ | 排序方式，默认 `LATEST`：`LATEST`=首播日期/年份/ID 倒序，`NEWEST`=创建时间/ID 倒序 |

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
        "broadcastStatus": "FINISHED"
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
| `429` | `TOO_MANY_REQUESTS` |

---

## GET /api/v1/animes/calendar

C 端查询已上架且处于连载中的追番放送日历（固定按 `MONDAY` 至 `SUNDAY` 返回 7 组，走 Redis Cache-Aside 缓存）。

**请求参数**

无请求参数。

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": [
    {
      "weekday": "MONDAY",
      "items": []
    },
    {
      "weekday": "FRIDAY",
      "items": [
        {
          "id": "1928374655123457002",
          "title": "示例连载番剧",
          "originalTitle": "Sample Airing Anime",
          "coverUrl": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456003.webp",
          "category": {
            "id": "1928374655123456001",
            "code": "tv",
            "name": "TV动画"
          },
          "tags": [
            {
              "id": "1928374655123456101",
              "name": "日常"
            }
          ],
          "region": "JAPAN",
          "releaseYear": 2026,
          "releaseSeason": "AUTUMN",
          "broadcastWeekday": "FRIDAY",
          "totalEpisodes": 12,
          "publishedEpisodeCount": 6,
          "broadcastStatus": "AIRING"
        }
      ]
    }
  ]
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `429` | `TOO_MANY_REQUESTS` |

---

## GET /api/v1/animes/{animeId}

C 端查询指定已上架番剧的完整公开详情（走按 `animeId` 分键的 Redis Cache-Aside 缓存，仅返回启用状态的关联标签）。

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
    "id": "1928374655123457001",
    "title": "葬送的芙莉莲",
    "originalTitle": "葬送のフリーレン",
    "aliases": [
      "Frieren: Beyond Journey's End"
    ],
    "summary": "打倒魔王之后，精灵魔法使芙莉莲踏上了重新认识人类的旅程。",
    "coverUrl": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456002.webp",
    "bannerUrl": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456009.webp",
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
    "studio": "MADHOUSE",
    "region": "JAPAN",
    "releaseDate": "2023-09-29",
    "releaseYear": 2023,
    "releaseSeason": "AUTUMN",
    "broadcastWeekday": "FRIDAY",
    "totalEpisodes": 28,
    "publishedEpisodeCount": 28,
    "broadcastStatus": "FINISHED",
    "createdAt": "2026-12-10T10:00:00Z"
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `404` | `ANIME_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## GET /api/v1/admin/animes

管理员分页检索未逻辑删除的番剧列表（支持按分类、上下架状态、连载状态、地区、年份、季度与关键词模糊筛选，按创建时间与 ID 倒序）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `page` | `long` | `query` | ❌ | 页码，默认 `1`，最小 `1` |
| `size` | `long` | `query` | ❌ | 每页条数，默认 `20`，范围 `1`~`100` |
| `categoryId` | `long` | `query` | ❌ | 所属主分类 ID，须为正整数 |
| `publishStatus` | `string` | `query` | ❌ | 上下架状态：`DRAFT`=草稿，`PUBLISHED`=已上架，`OFFLINE`=已下架 |
| `broadcastStatus` | `string` | `query` | ❌ | 连载状态：`UPCOMING`=即将开播，`AIRING`=连载中，`FINISHED`=已完结 |
| `region` | `string` | `query` | ❌ | 制作国家或地区：`JAPAN`=日本，`CHINA`=中国，`WESTERN`=欧美，`OTHER`=其他 |
| `year` | `integer` | `query` | ❌ | 首播年份，范围 `1900`~`2100` |
| `season` | `string` | `query` | ❌ | 放送季度：`WINTER`=冬季，`SPRING`=春季，`SUMMER`=夏季，`AUTUMN`=秋季 |
| `keyword` | `string` | `query` | ❌ | 模糊匹配标题、原名、别名或制作公司，最大 100 字符 |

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
        "totalEpisodes": 28,
        "broadcastStatus": "FINISHED",
        "publishStatus": "PUBLISHED",
        "createdAt": "2026-12-10T10:00:00Z",
        "updatedAt": "2026-12-10T10:30:00Z"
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

## GET /api/v1/admin/animes/{animeId}

管理员查询指定未逻辑删除番剧的编辑回显详情（包含封面/头图文件 ID 与全量关联标签）。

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
    "id": "1928374655123457001",
    "title": "葬送的芙莉莲",
    "originalTitle": "葬送のフリーレン",
    "aliases": [
      "Frieren: Beyond Journey's End"
    ],
    "summary": "打倒魔王之后，精灵魔法使芙莉莲踏上了重新认识人类的旅程。",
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
    "coverFileId": "1928374655123456002",
    "coverUrl": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456002.webp",
    "bannerFileId": "1928374655123456009",
    "bannerUrl": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456009.webp",
    "studio": "MADHOUSE",
    "region": "JAPAN",
    "releaseDate": "2023-09-29",
    "releaseYear": 2023,
    "releaseSeason": "AUTUMN",
    "broadcastWeekday": "FRIDAY",
    "totalEpisodes": 28,
    "broadcastStatus": "FINISHED",
    "publishStatus": "PUBLISHED",
    "createdAt": "2026-12-10T10:00:00Z",
    "updatedAt": "2026-12-10T10:30:00Z"
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `ANIME_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /api/v1/admin/animes

管理员新增番剧（默认 `publishStatus=DRAFT`；未传 `releaseYear` 时自动取 `releaseDate` 年份），成功后返回新建番剧主键 ID 字符串。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `title` | `string` | `body` | ✅ | 番剧中文标题，非空，最大 120 字符 |
| `originalTitle` | `string` | `body` | ❌ | 番剧原名，最大 120 字符 |
| `aliases` | `string[]` | `body` | ❌ | 番剧别名列表，最多 20 项，每项非空且最大 120 字符（自动去空格与去重） |
| `summary` | `string` | `body` | ❌ | 番剧简介，最大 2000 字符 |
| `categoryId` | `string` | `body` | ✅ | 所属主分类雪花 ID 字符串，须为正整数 |
| `tagIds` | `string[]` | `body` | ❌ | 关联标签雪花 ID 字符串列表，最多 20 项，每项须为正整数 |
| `coverFileId` | `string` | `body` | ❌ | 封面文件雪花 ID 字符串，须为正整数且为可用公开图片资产 |
| `bannerFileId` | `string` | `body` | ❌ | 头图文件雪花 ID 字符串，须为正整数且为可用公开图片资产 |
| `studio` | `string` | `body` | ❌ | 动画制作公司，最大 64 字符 |
| `region` | `string` | `body` | ❌ | 制作国家或地区：`JAPAN`=日本，`CHINA`=中国，`WESTERN`=欧美，`OTHER`=其他 |
| `releaseDate` | `string` | `body` | ❌ | 首播或上映日期，格式 `YYYY-MM-DD` |
| `releaseYear` | `integer` | `body` | ❌ | 首播年份，范围 `1900`~`2100`（不传时按 `releaseDate` 年份推导） |
| `releaseSeason` | `string` | `body` | ❌ | 放送季度：`WINTER`=冬季，`SPRING`=春季，`SUMMER`=夏季，`AUTUMN`=秋季 |
| `broadcastWeekday` | `string` | `body` | ❌ | 周更放送星期：`MONDAY`~`SUNDAY` |
| `totalEpisodes` | `integer` | `body` | ❌ | 总集数，范围 `1`~`9999` |
| `broadcastStatus` | `string` | `body` | ✅ | 连载状态：`UPCOMING`=即将开播，`AIRING`=连载中，`FINISHED`=已完结 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": "1928374655123457001"
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` / `ANIME_FILE_INVALID` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `CATEGORY_NOT_FOUND` / `TAG_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/admin/animes/{animeId}

管理员全量编辑指定番剧信息并重建标签关联（已上架番剧不可清空封面），同事务写入旧图清理与变更 Outbox 事件，提交后清理已上架公开缓存。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `animeId` | `long` | `path` | ✅ | 番剧主键 ID，须大于 0 |
| `title` | `string` | `body` | ✅ | 番剧中文标题，非空，最大 120 字符 |
| `originalTitle` | `string` | `body` | ❌ | 番剧原名，最大 120 字符 |
| `aliases` | `string[]` | `body` | ❌ | 番剧别名列表，最多 20 项，每项非空且最大 120 字符（自动去空格与去重） |
| `summary` | `string` | `body` | ❌ | 番剧简介，最大 2000 字符 |
| `categoryId` | `string` | `body` | ✅ | 所属主分类雪花 ID 字符串，须为正整数 |
| `tagIds` | `string[]` | `body` | ❌ | 关联标签雪花 ID 字符串列表，最多 20 项，每项须为正整数（全量覆盖） |
| `coverFileId` | `string` | `body` | ❌ | 封面文件雪花 ID 字符串，已上架状态不可传空；变更时须为可用公开图片 |
| `bannerFileId` | `string` | `body` | ❌ | 头图文件雪花 ID 字符串，变更时须为可用公开图片 |
| `studio` | `string` | `body` | ❌ | 动画制作公司，最大 64 字符 |
| `region` | `string` | `body` | ❌ | 制作国家或地区：`JAPAN`=日本，`CHINA`=中国，`WESTERN`=欧美，`OTHER`=其他 |
| `releaseDate` | `string` | `body` | ❌ | 首播或上映日期，格式 `YYYY-MM-DD` |
| `releaseYear` | `integer` | `body` | ❌ | 首播年份，范围 `1900`~`2100`（不传时按 `releaseDate` 年份推导） |
| `releaseSeason` | `string` | `body` | ❌ | 放送季度：`WINTER`=冬季，`SPRING`=春季，`SUMMER`=夏季，`AUTUMN`=秋季 |
| `broadcastWeekday` | `string` | `body` | ❌ | 周更放送星期：`MONDAY`~`SUNDAY` |
| `totalEpisodes` | `integer` | `body` | ❌ | 总集数，范围 `1`~`9999` |
| `broadcastStatus` | `string` | `body` | ✅ | 连载状态：`UPCOMING`=即将开播，`AIRING`=连载中，`FINISHED`=已完结 |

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
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` / `ANIME_FILE_INVALID` / `ANIME_COVER_REQUIRED` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `ANIME_NOT_FOUND` / `CATEGORY_NOT_FOUND` / `TAG_NOT_FOUND` |
| `409` | `CONFLICT` |
| `429` | `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/admin/animes/{animeId}/publish-status

管理员更新单个番剧上下架状态（仅允许切换为 `PUBLISHED` 或 `OFFLINE`，上架前须已配置封面；目标状态相同时幂等跳过，变更时清理公开缓存，下架时同步清理关联分集公开缓存）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `animeId` | `long` | `path` | ✅ | 番剧主键 ID，须大于 0 |
| `publishStatus` | `string` | `body` | ✅ | 目标状态：`PUBLISHED`=上架，`OFFLINE`=下架（不允许切回 `DRAFT`） |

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
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` / `ANIME_PUBLISH_STATUS_INVALID` / `ANIME_COVER_REQUIRED` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `ANIME_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/admin/animes/batch-publish-status

管理员批量更新番剧上下架状态（去重幂等跳过不存在或已同状态 ID，批量上架前校验所有未删除目标均已配置封面，有实际变更时清理公开缓存，下架时同步清理关联分集公开缓存）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `animeIds` | `string[]` | `body` | ✅ | 番剧雪花 ID 字符串列表，非空，单次最多 100 条，每项须为正整数 |
| `publishStatus` | `string` | `body` | ✅ | 目标状态：`PUBLISHED`=上架，`OFFLINE`=下架（不允许切回 `DRAFT`） |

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
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` / `ANIME_PUBLISH_STATUS_INVALID` / `ANIME_COVER_REQUIRED` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `429` | `TOO_MANY_REQUESTS` |

---

## DELETE /api/v1/admin/animes/{animeId}

管理员逻辑删除单个非上架状态番剧（`DRAFT` / `OFFLINE`），事务内同步清理 `anime_tags`、级联逻辑删除关联分集并写入关联封面与头图清理 Outbox，提交后清理分集缓存。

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
| `404` | `ANIME_NOT_FOUND` |
| `409` | `ANIME_DELETE_FORBIDDEN` |
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /api/v1/admin/animes/batch-delete

管理员批量逻辑删除非上架状态番剧（含任意 `PUBLISHED` 记录时整体拒绝；去重幂等跳过不存在 ID，事务内级联逻辑删除关联分集并批量写入关联图片清理 Outbox，提交后清理分集缓存）。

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
| `409` | `ANIME_DELETE_FORBIDDEN` |
| `429` | `TOO_MANY_REQUESTS` |

---

## GET /internal/v1/animes/{animeId}

内部跨服务接口（不经网关暴露），按主键查询单部番剧基础摘要（包含未上架或已逻辑删除记录，通过 `available` 标识当前是否上架可用）。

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
    "id": 1928374655123457001,
    "title": "葬送的芙莉莲",
    "originalTitle": "葬送のフリーレン",
    "coverUrl": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456002.webp",
    "releaseYear": 2023,
    "releaseSeason": "AUTUMN",
    "totalEpisodes": 28,
    "publishedEpisodeCount": 28,
    "broadcastStatus": "FINISHED",
    "available": true
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` |
| `404` | `ANIME_NOT_FOUND` |

---

## POST /internal/v1/animes/batch-query

内部跨服务接口（不经网关暴露），按番剧 ID 列表去重批量查询基础摘要（不存在的 ID 自动跳过；已下架与已逻辑删除记录照常返回并标记 `available: false` 且 `publishedEpisodeCount: 0`，逻辑删除记录 `coverUrl` 置空）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `animeIds` | `long[]` | `body` | ✅ | 番剧主键 ID 列表，非空，单次最多 100 条，元素须为正数 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": [
    {
      "id": 1928374655123457001,
      "title": "葬送的芙莉莲",
      "originalTitle": "葬送のフリーレン",
      "coverUrl": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456002.webp",
      "releaseYear": 2023,
      "releaseSeason": "AUTUMN",
      "totalEpisodes": 28,
      "publishedEpisodeCount": 28,
      "broadcastStatus": "FINISHED",
      "available": true
    }
  ]
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |

---

## POST /internal/v1/animes/search-docs/batch-query

内部跨服务接口（不经网关暴露），按番剧 ID 列表批量查询已上架且未逻辑删除番剧的完整索引文档快照（未上架或已删除 ID 自动省略，仅返回启用标签与封面相对对象路径）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `animeIds` | `long[]` | `body` | ✅ | 番剧主键 ID 列表，非空，单次最多 `100` 条，元素须为正数 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": [
    {
      "id": 1928374655123457001,
      "title": "葬送的芙莉莲",
      "originalTitle": "葬送のフリーレン",
      "aliases": ["Frieren: Beyond Journey's End"],
      "summary": "打倒魔王之后，精灵魔法使芙莉莲踏上了重新认识人类的旅程。",
      "coverObjectKey": "images/2026/12/1928374655123456002.webp",
      "category": { "id": 1928374655123456001, "code": "tv", "name": "TV动画" },
      "tags": [{ "id": 1928374655123456101, "name": "奇幻" }],
      "studio": "MADHOUSE",
      "region": "JAPAN",
      "releaseDate": "2023-09-29",
      "releaseYear": 2023,
      "releaseSeason": "AUTUMN",
      "broadcastWeekday": "FRIDAY",
      "totalEpisodes": 28,
      "publishedEpisodeCount": 28,
      "broadcastStatus": "FINISHED",
      "createdAt": "2026-12-10T10:00:00Z",
      "updatedAt": "2026-12-10T10:30:00Z"
    }
  ]
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |

---

## POST /internal/v1/animes/search-docs/scan

内部跨服务接口（不经网关暴露），按主键升序游标扫描已上架番剧完整索引文档快照（用于 `yozora-search` 全量索引重建）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `afterId` | `long` | `body` | ❌ | 上一批最大番剧 ID（首次扫描留空），须大于 0 |
| `limit` | `integer` | `body` | ❌ | 单批最大扫描条数，默认 `100`，范围 `1`~`200` |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": []
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
