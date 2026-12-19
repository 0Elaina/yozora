# 番剧分集接口文档（`yozora-anime`）

通用错误码与统一响应结构参见 [00-error-codes.md](00-error-codes.md)，分集播放源与视频版本治理接口参见 [10-anime-episode-video-api.md](10-anime-episode-video-api.md)。对外浏览器端接口（`/api/v1/**`）所有雪花 ID 字段均序列化为 `String`；C 端分集接口公开免登录，`/api/v1/admin/**` 须携带管理员 `Authorization: Bearer <accessToken>`。

### 分集领域错误码（`AnimeApiCode`）

| HTTP 状态码 | 错误码 | 默认提示文案 |
| :--- | :--- | :--- |
| `404` | `ANIME_NOT_FOUND` | 番剧不存在 |
| `404` | `EPISODE_NOT_FOUND` | 分集不存在 |
| `409` | `EPISODE_NUMBER_ALREADY_EXISTS` | 同番剧同类型下分集编号已存在 |
| `400` | `EPISODE_PUBLISH_STATUS_INVALID` | 目标上下架状态不合法 |
| `409` | `EPISODE_DELETE_FORBIDDEN` | 已上架分集不可直接删除，请先下架 |

---

## GET /api/v1/animes/{animeId}/episodes

C 端查询指定已上架番剧的已上架分集列表（按 `sortOrder` 升序、`id` 升序，走按 `animeId` 分键的 Redis 缓存并在内存按 `episodeType` 过滤；`durationSeconds` 与 `playable` 由当前生效就绪视频回填）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `animeId` | `long` | `path` | ✅ | 番剧主键 ID，须大于 0 |
| `episodeType` | `string` | `query` | ❌ | 分集类型筛选：`MAIN`=正片，`SP`=特别篇/OVA/总集篇，`PV`=预告/宣传片 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": [
    {
      "id": "1928374655123458001",
      "episodeType": "MAIN",
      "episodeNumber": "1",
      "title": "冒险的终点",
      "airDate": "2023-09-29",
      "durationSeconds": 1440,
      "playable": true,
      "sortOrder": 10
    }
  ]
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `404` | `ANIME_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## GET /api/v1/episodes/{episodeId}

C 端查询指定已上架分集的公开元数据详情（要求分集与所属番剧均为 `PUBLISHED` 且未删除，走按 `episodeId` 分键的 Redis 缓存；播放地址由 `GET /api/v1/episodes/{episodeId}/play` 获取）。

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
    "id": "1928374655123458001",
    "animeId": "1928374655123457001",
    "episodeType": "MAIN",
    "episodeNumber": "1",
    "title": "冒险的终点",
    "originalTitle": "冒険の終わり",
    "summary": "打倒魔王凯旋王都后，勇者一行相约五十年后再赏流星雨。",
    "airDate": "2023-09-29",
    "durationSeconds": 1440,
    "playable": true,
    "sortOrder": 10
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `404` | `EPISODE_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## GET /api/v1/admin/animes/{animeId}/episodes

管理员查询指定未逻辑删除番剧下的全量未删分集列表（不分页，按 `sortOrder` 升序、`id` 升序，支持类型、上下架状态与关键词筛选）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `animeId` | `long` | `path` | ✅ | 番剧主键 ID，须大于 0 |
| `episodeType` | `string` | `query` | ❌ | 分集类型：`MAIN`=正片，`SP`=特别篇/OVA/总集篇，`PV`=预告/宣传片 |
| `publishStatus` | `string` | `query` | ❌ | 上下架状态：`DRAFT`=草稿，`PUBLISHED`=已上架，`OFFLINE`=已下架 |
| `keyword` | `string` | `query` | ❌ | 模糊匹配分集编号、标题或原名，最大 100 字符 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": [
    {
      "id": "1928374655123458001",
      "animeId": "1928374655123457001",
      "episodeType": "MAIN",
      "episodeNumber": "1",
      "title": "冒险的终点",
      "originalTitle": "冒険の終わり",
      "airDate": "2023-09-29",
      "durationSeconds": 1440,
      "activeVideoId": "1928374655123462001",
      "hasProcessingVideo": false,
      "sortOrder": 10,
      "publishStatus": "PUBLISHED",
      "createdAt": "2026-12-11T10:00:00Z",
      "updatedAt": "2026-12-11T10:30:00Z"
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
| `404` | `ANIME_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## GET /api/v1/admin/episodes/{episodeId}

管理员查询指定未逻辑删除分集的编辑回显详情（包含分集简介与上下架状态）。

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
    "id": "1928374655123458001",
    "animeId": "1928374655123457001",
    "episodeType": "MAIN",
    "episodeNumber": "1",
    "title": "冒险的终点",
    "originalTitle": "冒険の終わり",
    "summary": "打倒魔王凯旋王都后，勇者一行相约五十年后再赏流星雨。",
    "airDate": "2023-09-29",
    "durationSeconds": 1440,
    "activeVideoId": "1928374655123462001",
    "hasProcessingVideo": false,
    "sortOrder": 10,
    "publishStatus": "PUBLISHED",
    "createdAt": "2026-12-11T10:00:00Z",
    "updatedAt": "2026-12-11T10:30:00Z"
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `EPISODE_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /api/v1/admin/animes/{animeId}/episodes

管理员为指定番剧新增单个分集（默认 `publishStatus=DRAFT`；未传 `sortOrder` 时按当前番剧最大值 `+10` 自动追加），成功后返回新建分集 ID 字符串。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `animeId` | `long` | `path` | ✅ | 番剧主键 ID，须大于 0 |
| `episodeType` | `string` | `body` | ✅ | 分集类型：`MAIN`=正片，`SP`=特别篇/OVA/总集篇，`PV`=预告/宣传片 |
| `episodeNumber` | `string` | `body` | ✅ | 分集编号，非空，最大 16 字符（同番剧同类型下大小写不敏感唯一） |
| `title` | `string` | `body` | ❌ | 分集标题，最大 120 字符 |
| `originalTitle` | `string` | `body` | ❌ | 分集原名，最大 120 字符 |
| `summary` | `string` | `body` | ❌ | 分集简介，最大 1000 字符 |
| `airDate` | `string` | `body` | ❌ | 首播日期，格式 `YYYY-MM-DD` |
| `sortOrder` | `integer` | `body` | ❌ | 排序权重，范围 `0`~`99999`（不传时按当前番剧最大权重 `+10` 顺延，封顶 `99999`） |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": "1928374655123458001"
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `ANIME_NOT_FOUND` |
| `409` | `EPISODE_NUMBER_ALREADY_EXISTS` |
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /api/v1/admin/animes/{animeId}/episodes/batch

管理员批量新增分集（默认 `DRAFT`，按 `(episodeType, LOWER(episodeNumber))` 跳过请求内及库中已存在项，未传 `sortOrder` 的项按步长 `+10` 顺延递增）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `animeId` | `long` | `path` | ✅ | 番剧主键 ID，须大于 0 |
| `items` | `object[]` | `body` | ✅ | 分集条目列表，非空，单次最多 100 条，元素结构同 `POST /api/v1/admin/animes/{animeId}/episodes` 请求体 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "createdCount": 2,
    "skippedItems": [
      {
        "episodeType": "MAIN",
        "episodeNumber": "1"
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
| `404` | `ANIME_NOT_FOUND` |
| `409` | `EPISODE_NUMBER_ALREADY_EXISTS` |
| `429` | `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/admin/episodes/{episodeId}

管理员全量编辑指定分集元数据（未传 `sortOrder` 时沿用原排序值；已上架分集编辑后清理公开分集缓存，若正片类型变化同步清理番剧公开目录缓存）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `episodeId` | `long` | `path` | ✅ | 分集主键 ID，须大于 0 |
| `episodeType` | `string` | `body` | ✅ | 分集类型：`MAIN`=正片，`SP`=特别篇/OVA/总集篇，`PV`=预告/宣传片 |
| `episodeNumber` | `string` | `body` | ✅ | 分集编号，非空，最大 16 字符（同番剧同类型下大小写不敏感唯一） |
| `title` | `string` | `body` | ❌ | 分集标题，最大 120 字符 |
| `originalTitle` | `string` | `body` | ❌ | 分集原名，最大 120 字符 |
| `summary` | `string` | `body` | ❌ | 分集简介，最大 1000 字符 |
| `airDate` | `string` | `body` | ❌ | 首播日期，格式 `YYYY-MM-DD` |
| `sortOrder` | `integer` | `body` | ❌ | 排序权重，范围 `0`~`99999`（不传时沿用原值） |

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
| `404` | `ANIME_NOT_FOUND` / `EPISODE_NOT_FOUND` |
| `409` | `EPISODE_NUMBER_ALREADY_EXISTS` |
| `429` | `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/admin/animes/{animeId}/episodes/reorder

管理员批量调整指定番剧下分集的排序权重（校验分集 ID 无重复且均归属该番剧未删除，事务内单条 SQL 批量更新，涉及已上架分集时清理公开缓存）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `animeId` | `long` | `path` | ✅ | 番剧主键 ID，须大于 0 |
| `items` | `object[]` | `body` | ✅ | 排序项列表，非空，单次最多 200 条，项内 `episodeId` 不可重复 |
| `items[].episodeId` | `string` | `body` | ✅ | 分集雪花 ID 字符串，须为正整数 |
| `items[].sortOrder` | `integer` | `body` | ✅ | 目标排序权重，范围 `0`~`99999` |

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
| `404` | `ANIME_NOT_FOUND` / `EPISODE_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/admin/episodes/{episodeId}/publish-status

管理员更新单个分集上下架状态（仅允许切换为 `PUBLISHED` 或 `OFFLINE`，同状态幂等跳过，变更时清理分集公开缓存，正片变更同步清理番剧公开目录缓存）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `episodeId` | `long` | `path` | ✅ | 分集主键 ID，须大于 0 |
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
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` / `EPISODE_PUBLISH_STATUS_INVALID` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `EPISODE_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/admin/episodes/batch-publish-status

管理员批量更新分集上下架状态（去重幂等跳过不存在或已同状态 ID，有实际变更时清理关联分集缓存，正片变更同步清理番剧公开目录缓存）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `episodeIds` | `string[]` | `body` | ✅ | 分集雪花 ID 字符串列表，非空，单次最多 100 条，每项须为正整数 |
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
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` / `EPISODE_PUBLISH_STATUS_INVALID` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `429` | `TOO_MANY_REQUESTS` |

---

## DELETE /api/v1/admin/episodes/{episodeId}

管理员逻辑删除单个非上架状态分集（`DRAFT` / `OFFLINE`），事务内同步清空 `active_video_id` 并将关联未删视频标入冷却期。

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

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `EPISODE_NOT_FOUND` |
| `409` | `EPISODE_DELETE_FORBIDDEN` |
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /api/v1/admin/episodes/batch-delete

管理员批量逻辑删除非上架状态分集（包含任意 `PUBLISHED` 记录时整体拒绝；去重幂等跳过不存在 ID，事务内同步清空 `active_video_id` 并将关联未删视频标入冷却期）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `episodeIds` | `string[]` | `body` | ✅ | 分集雪花 ID 字符串列表，非空，单次最多 100 条，每项须为正整数 |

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
| `409` | `EPISODE_DELETE_FORBIDDEN` |
| `429` | `TOO_MANY_REQUESTS` |

---

## GET /internal/v1/episodes/{episodeId}

内部跨服务接口（不经网关暴露），按主键查询单个分集基础摘要（包含未上架或已逻辑删除记录，通过 `available` 与 `playable` 分别标识分集/所属番剧可用状态与是否具备有效就绪视频时长）。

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
    "id": 1928374655123458001,
    "animeId": 1928374655123457001,
    "episodeType": "MAIN",
    "episodeNumber": "1",
    "title": "冒险的终点",
    "durationSeconds": 1440,
    "available": true,
    "playable": true
  }
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` |
| `404` | `EPISODE_NOT_FOUND` |

---

## POST /internal/v1/episodes/batch-query

内部跨服务接口（不经网关暴露），按分集 ID 列表去重批量查询基础摘要（不存在的 ID 自动跳过；分集或其所属番剧不可用时返回 `available: false`、`playable: false` 与 `durationSeconds: null`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `episodeIds` | `long[]` | `body` | ✅ | 分集主键 ID 列表，非空，单次最多 100 条，元素须为正数 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": [
    {
      "id": 1928374655123458001,
      "animeId": 1928374655123457001,
      "episodeType": "MAIN",
      "episodeNumber": "1",
      "title": "冒险的终点",
      "durationSeconds": 1440,
      "available": true,
      "playable": true
    }
  ]
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
