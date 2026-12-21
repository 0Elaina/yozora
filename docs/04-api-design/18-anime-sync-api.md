# 番剧外部源拉取与同步接口文档（`yozora-anime`）

通用错误码与统一响应结构参见 [00-error-codes.md](00-error-codes.md)。对外浏览器端接口（`/api/v1/**`）所有雪花 ID 字段均序列化为 `String`；本文件全部接口均须携带管理员 `Authorization: Bearer <accessToken>`。

### 同步领域错误码（`AnimeApiCode`）

| HTTP 状态码 | 错误码 | 默认提示文案 |
| :--- | :--- | :--- |
| `503` | `EXTERNAL_SOURCE_UNAVAILABLE` | 外部番剧数据源暂不可用，请稍后重试 |
| `404` | `EXTERNAL_ANIME_NOT_FOUND` | 外部数据源中未找到对应番剧 |
| `409` | `EXTERNAL_ANIME_ALREADY_IMPORTED` | 该外部番剧已导入或已绑定其他番剧 |
| `404` | `EXTERNAL_MAPPING_NOT_FOUND` | 番剧尚未绑定该外部数据源 |
| `400` | `SYNC_CATEGORY_UNRESOLVED` | 未能自动匹配到可用的番剧分类，请手动指定分类 |
| `404` | `SYNC_JOB_NOT_FOUND` | 同步任务不存在 |
| `409` | `SYNC_JOB_ALREADY_RUNNING` | 已有同步任务正在执行，请稍后再试 |

---

## GET /api/v1/admin/anime-sync/search

按关键词检索外部数据源候选番剧，并批量标注本站是否已导入及对应本地番剧 ID。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `source` | `string` | `query` | ❌ | 外部数据源，默认 `BANGUMI` |
| `keyword` | `string` | `query` | ✅ | 搜索关键词，最大 100 字符 |
| `page` | `long` | `query` | ❌ | 页码，默认 `1`，上限 `100` |
| `size` | `long` | `query` | ❌ | 每页条数，默认 `20`，上限 `25` |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "items": [
      {
        "externalId": "400602",
        "title": "葬送的芙莉莲",
        "originalTitle": "葬送のフリーレン",
        "summary": "精灵魔法使芙莉莲的旅程",
        "coverUrl": "https://lain.bgm.tv/pic/cover/l/13/c5/400602_ZI8Y9.jpg",
        "platform": "TV",
        "releaseDate": "2023-09-29",
        "broadcastWeekday": null,
        "totalEpisodes": 28,
        "externalScore": 8.6,
        "externalUrl": "https://bgm.tv/subject/400602",
        "imported": true,
        "localAnimeId": "1928374655123457001"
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
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `503` | `EXTERNAL_SOURCE_UNAVAILABLE` |

---

## GET /api/v1/admin/anime-sync/calendar

获取外部数据源当季每日放送表（按星期分组），并批量标注本站是否已导入。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `source` | `string` | `query` | ❌ | 外部数据源，默认 `BANGUMI` |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": [
    {
      "weekday": "FRIDAY",
      "items": [
        {
          "externalId": "400602",
          "title": "葬送的芙莉莲",
          "originalTitle": "葬送のフリーレン",
          "coverUrl": "https://lain.bgm.tv/pic/cover/l/13/c5/400602_ZI8Y9.jpg",
          "platform": "TV",
          "releaseDate": "2023-09-29",
          "broadcastWeekday": "FRIDAY",
          "totalEpisodes": 28,
          "externalScore": 8.6,
          "externalUrl": "https://bgm.tv/subject/400602",
          "imported": false,
          "localAnimeId": null
        }
      ]
    }
  ]
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `503` | `EXTERNAL_SOURCE_UNAVAILABLE` |

---

## GET /api/v1/admin/anime-sync/preview

按外部条目 ID 预览标准化后的番剧详情、建议分类编码、命中的本地启用标签与分集列表。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `source` | `string` | `query` | ❌ | 外部数据源，默认 `BANGUMI` |
| `externalId` | `string` | `query` | ✅ | 外部条目 ID，最大 64 字符 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "source": "BANGUMI",
    "externalId": "400602",
    "externalUrl": "https://bgm.tv/subject/400602",
    "title": "葬送的芙莉莲",
    "originalTitle": "葬送のフリーレン",
    "aliases": ["Frieren: Beyond Journey's End"],
    "summary": "精灵魔法使芙莉莲的旅程",
    "coverUrl": "https://lain.bgm.tv/pic/cover/l/13/c5/400602_ZI8Y9.jpg",
    "platform": "TV",
    "suggestedCategoryCode": "tv",
    "studio": "MADHOUSE",
    "region": "JAPAN",
    "releaseDate": "2023-09-29",
    "releaseYear": 2023,
    "releaseSeason": "SUMMER",
    "broadcastWeekday": "FRIDAY",
    "totalEpisodes": 28,
    "broadcastStatus": "FINISHED",
    "externalTags": ["奇幻", "冒险"],
    "matchedLocalTags": ["奇幻"],
    "imported": false,
    "localAnimeId": null,
    "episodeCount": 28,
    "episodes": [
      {
        "externalEpisodeId": "123456",
        "episodeType": "MAIN",
        "episodeNumber": "1",
        "title": "冒险的终点",
        "originalTitle": "冒険の終わり",
        "airDate": "2023-09-29",
        "sortOrder": 10
      }
    ]
  }
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `EXTERNAL_ANIME_NOT_FOUND` |
| `503` | `EXTERNAL_SOURCE_UNAVAILABLE` |

---

## POST /api/v1/admin/anime-sync/import

单部导入外部番剧并同步返回结果（番剧与分集均默认落 `DRAFT`；封面经 `yozora-file` 转存 RustFS，失败时降级无封面落草稿并返回 `warning`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `source` | `string` | `body` | ❌ | 外部数据源，默认 `BANGUMI` |
| `externalId` | `string` | `body` | ✅ | 外部条目 ID，最大 64 字符 |
| `categoryId` | `long` | `body` | ❌ | 可选主分类 ID；省略时按 `platform -> category.code` 映射启用分类 |
| `syncEpisodes` | `boolean` | `body` | ❌ | 是否同步导入分集（`MAIN`/`SP`/`PV`），默认 `true` |
| `autoCreateTags` | `boolean` | `body` | ❌ | 是否过滤噪声后自动创建高票缺失标签，默认 `false`（仅匹配已有启用标签） |
| `autoSyncEnabled` | `boolean` | `body` | ❌ | 是否纳入定时追更，默认 `true` |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "animeId": "1928374655123457001",
    "source": "BANGUMI",
    "externalId": "400602",
    "title": "葬送的芙莉莲",
    "created": true,
    "episodesAdded": 28,
    "episodesUpdated": 0,
    "coverImported": true,
    "warning": null
  }
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `SYNC_CATEGORY_UNRESOLVED` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `CATEGORY_NOT_FOUND` / `EXTERNAL_ANIME_NOT_FOUND` |
| `409` | `EXTERNAL_ANIME_ALREADY_IMPORTED` |
| `503` | `EXTERNAL_SOURCE_UNAVAILABLE` |

---

## POST /api/v1/admin/anime-sync/batch-import

提交批量导入外部番剧异步任务（受 Redis 互斥锁防并发重入，单批上限 20 部，串行节流执行并实时落库进度与逐条明细；已导入条目自动记为 `SKIPPED`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `source` | `string` | `body` | ❌ | 外部数据源，默认 `BANGUMI` |
| `externalIds` | `string[]` | `body` | ✅ | 外部条目 ID 列表，去重后最多 20 条 |
| `categoryId` | `long` | `body` | ❌ | 可选统一主分类 ID；省略时逐条按 `platform` 映射 |
| `syncEpisodes` | `boolean` | `body` | ❌ | 是否同步导入分集，默认 `true` |
| `autoCreateTags` | `boolean` | `body` | ❌ | 是否自动创建缺失标签，默认 `false` |
| `autoSyncEnabled` | `boolean` | `body` | ❌ | 是否纳入定时追更，默认 `true` |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "id": "1928374655123499001",
    "jobType": "BATCH_IMPORT",
    "source": "BANGUMI",
    "triggerSource": "MANUAL",
    "syncMode": "FILL_MISSING",
    "status": "PENDING",
    "totalCount": 5,
    "processedCount": 0,
    "succeededCount": 0,
    "failedCount": 0,
    "skippedCount": 0,
    "errorMessage": null,
    "operatorId": "1001",
    "startedAt": null,
    "finishedAt": null,
    "createdAt": "2026-12-21T06:40:00Z"
  }
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `409` | `SYNC_JOB_ALREADY_RUNNING` |

---

## POST /api/v1/admin/anime-sync/batch-sync

提交批量增量同步异步任务（单批上限 20 部，Redis 互斥防重；未找到或未绑定外源的番剧自动记为 `SKIPPED`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `source` | `string` | `body` | ❌ | 外部数据源，默认 `BANGUMI` |
| `animeIds` | `long[]` | `body` | ✅ | 本站番剧 ID 列表，去重后最多 20 条 |
| `syncMode` | `string` | `body` | ❌ | 合并策略，默认 `FILL_MISSING`：`FILL_MISSING`=仅补缺并刷新进展与分集，`OVERWRITE_METADATA`=覆写元数据文本 |
| `syncEpisodes` | `boolean` | `body` | ❌ | 是否同步分集，默认 `true` |
| `replaceCover` | `boolean` | `body` | ❌ | 仅 `OVERWRITE_METADATA` 下生效，是否强制重新拉取替换现有封面，默认 `false` |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "id": "1928374655123499002",
    "jobType": "BATCH_SYNC",
    "source": "BANGUMI",
    "triggerSource": "MANUAL",
    "syncMode": "FILL_MISSING",
    "status": "PENDING",
    "totalCount": 3,
    "processedCount": 0,
    "succeededCount": 0,
    "failedCount": 0,
    "skippedCount": 0,
    "errorMessage": null,
    "operatorId": "1001",
    "startedAt": null,
    "finishedAt": null,
    "createdAt": "2026-12-21T06:42:00Z"
  }
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `409` | `SYNC_JOB_ALREADY_RUNNING` |

---

## GET /api/v1/admin/anime-sync/jobs

分页查询批量导入、批量同步与定时追更任务历史（按创建时间倒序）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `page` | `long` | `query` | ❌ | 页码，默认 `1` |
| `size` | `long` | `query` | ❌ | 每页条数，默认 `20`，上限 `100` |
| `jobType` | `string` | `query` | ❌ | 任务类型：`BATCH_IMPORT` / `BATCH_SYNC` / `SCHEDULED_SYNC` |
| `triggerSource` | `string` | `query` | ❌ | 触发来源：`MANUAL` / `SCHEDULED` |
| `status` | `string` | `query` | ❌ | 任务状态：`PENDING` / `RUNNING` / `SUCCEEDED` / `PARTIAL_FAILED` / `FAILED` |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "items": [
      {
        "id": "1928374655123499001",
        "jobType": "SCHEDULED_SYNC",
        "source": "BANGUMI",
        "triggerSource": "SCHEDULED",
        "syncMode": "FILL_MISSING",
        "status": "SUCCEEDED",
        "totalCount": 6,
        "processedCount": 6,
        "succeededCount": 6,
        "failedCount": 0,
        "skippedCount": 0,
        "errorMessage": null,
        "operatorId": null,
        "startedAt": "2026-12-21T04:00:00Z",
        "finishedAt": "2026-12-21T04:00:18Z",
        "createdAt": "2026-12-21T04:00:00Z"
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

## GET /api/v1/admin/anime-sync/jobs/{jobId}

查询单个同步任务详情与逐条执行结果明细（用于异步轮询与失败排查）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `jobId` | `long` | `path` | ✅ | 同步任务主键 ID，须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "id": "1928374655123499001",
    "jobType": "BATCH_IMPORT",
    "source": "BANGUMI",
    "triggerSource": "MANUAL",
    "syncMode": "FILL_MISSING",
    "status": "PARTIAL_FAILED",
    "totalCount": 2,
    "processedCount": 2,
    "succeededCount": 1,
    "failedCount": 0,
    "skippedCount": 1,
    "errorMessage": null,
    "operatorId": "1001",
    "startedAt": "2026-12-21T06:40:01Z",
    "finishedAt": "2026-12-21T06:40:05Z",
    "createdAt": "2026-12-21T06:40:00Z",
    "results": [
      {
        "externalId": "400602",
        "animeId": "1928374655123457001",
        "title": "葬送的芙莉莲",
        "status": "SUCCEEDED",
        "episodesAdded": 28,
        "episodesUpdated": 0,
        "coverImported": true,
        "warning": null,
        "errorMessage": null
      },
      {
        "externalId": "400603",
        "animeId": null,
        "title": null,
        "status": "SKIPPED",
        "episodesAdded": null,
        "episodesUpdated": null,
        "coverImported": null,
        "warning": "该外部番剧已导入，自动跳过",
        "errorMessage": null
      }
    ]
  }
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `SYNC_JOB_NOT_FOUND` |

---

## POST /api/v1/admin/animes/{animeId}/sync

手动同步刷新单部已关联外部源的番剧（同步返回结果；绝不改变上下架状态、不删除已有分集与视频；已上架番剧同步变更后自动清理公开缓存并广播 ES 索引更新事件）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `animeId` | `long` | `path` | ✅ | 番剧主键 ID，须大于 0 |
| `source` | `string` | `body` | ❌ | 外部数据源，默认 `BANGUMI` |
| `syncMode` | `string` | `body` | ❌ | 合并策略，默认 `FILL_MISSING`（可选 `OVERWRITE_METADATA`） |
| `syncEpisodes` | `boolean` | `body` | ❌ | 是否同步分集，默认 `true` |
| `replaceCover` | `boolean` | `body` | ❌ | 仅 `OVERWRITE_METADATA` 下生效，是否强制重新拉取替换现有封面，默认 `false` |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "animeId": "1928374655123457001",
    "source": "BANGUMI",
    "externalId": "400602",
    "title": "葬送的芙莉莲",
    "created": false,
    "episodesAdded": 2,
    "episodesUpdated": 1,
    "coverImported": false,
    "warning": null
  }
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `ANIME_NOT_FOUND` / `EXTERNAL_MAPPING_NOT_FOUND` / `EXTERNAL_ANIME_NOT_FOUND` |
| `503` | `EXTERNAL_SOURCE_UNAVAILABLE` |

---

## GET /api/v1/admin/animes/{animeId}/external-mapping

查询指定番剧的外部数据源映射状态与最近一次同步结果。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `animeId` | `long` | `path` | ✅ | 番剧主键 ID，须大于 0 |
| `source` | `string` | `query` | ❌ | 外部数据源，默认 `BANGUMI` |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "id": "1928374655123488001",
    "animeId": "1928374655123457001",
    "source": "BANGUMI",
    "externalId": "400602",
    "externalUrl": "https://bgm.tv/subject/400602",
    "autoSyncEnabled": true,
    "lastSyncStatus": "SUCCEEDED",
    "lastSyncError": null,
    "lastSyncedAt": "2026-12-21T06:40:00Z",
    "createdAt": "2026-12-21T06:30:00Z",
    "updatedAt": "2026-12-21T06:40:00Z"
  }
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `ANIME_NOT_FOUND` / `EXTERNAL_MAPPING_NOT_FOUND` |

---

## PUT /api/v1/admin/animes/{animeId}/external-mapping

为手工创建的番剧绑定外部数据源映射，或更新已有映射的外部条目 ID 与定时追更开关（换绑 `externalId` 时自动清理旧分集映射）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `animeId` | `long` | `path` | ✅ | 番剧主键 ID，须大于 0 |
| `source` | `string` | `body` | ❌ | 外部数据源，默认 `BANGUMI` |
| `externalId` | `string` | `body` | ✅ | 外部条目 ID，最大 64 字符 |
| `externalUrl` | `string` | `body` | ❌ | 可选外部详情页链接，缺省自动拼装 |
| `autoSyncEnabled` | `boolean` | `body` | ❌ | 是否允许定时自动追更，默认 `true` |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "id": "1928374655123488001",
    "animeId": "1928374655123457001",
    "source": "BANGUMI",
    "externalId": "400602",
    "externalUrl": "https://bgm.tv/subject/400602",
    "autoSyncEnabled": true,
    "lastSyncStatus": null,
    "lastSyncError": null,
    "lastSyncedAt": null,
    "createdAt": "2026-12-21T06:30:00Z",
    "updatedAt": "2026-12-21T06:30:00Z"
  }
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `ANIME_NOT_FOUND` |
| `409` | `EXTERNAL_ANIME_ALREADY_IMPORTED` |

---

## DELETE /api/v1/admin/animes/{animeId}/external-mapping

解除指定番剧与外部数据源的关联映射（同步清理关联分集映射，不删除本地番剧与分集）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `animeId` | `long` | `path` | ✅ | 番剧主键 ID，须大于 0 |
| `source` | `string` | `query` | ❌ | 外部数据源，默认 `BANGUMI` |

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
| `400` | `VALIDATION_FAILED` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `ANIME_NOT_FOUND` / `EXTERNAL_MAPPING_NOT_FOUND` |
