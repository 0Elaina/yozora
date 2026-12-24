# 管理端概览统计接口

通用错误码与统一响应结构参见 [00-error-codes.md](00-error-codes.md)。以下接口均归属各自领域服务维护（无跨服务聚合依赖），均须携带管理员 `Authorization: Bearer <accessToken>`，前端管理台并发拉取；按日趋势接口均采用 UTC 自然日分桶并在服务端补零。

---

## GET /api/v1/admin/users/stats

查询 C 端普通用户（`account_type = USER`）总量、状态分布及近 N 天每日注册趋势。`todayNewUsers` 与 `rangeNewUsers` 直接由 `dailyRegistrations` 推导，且总量与趋势在同一只读快照内查询。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `days` | `integer` | `query` | ❌ | 趋势统计天数，默认 `7`，范围 `1~30` |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "totalUsers": 120,
    "activeUsers": 110,
    "bannedUsers": 7,
    "disabledUsers": 3,
    "todayNewUsers": 5,
    "rangeNewUsers": 7,
    "days": 3,
    "dailyRegistrations": [
      { "date": "2026-12-20", "count": 2 },
      { "date": "2026-12-21", "count": 0 },
      { "date": "2026-12-22", "count": 5 }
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

---

## GET /api/v1/admin/animes/stats

查询番剧目录、分集可播性、视频转码积压/失败、分类标签及外部数据源同步异常概览统计。其中 `playableEpisodes` 与公开播放接口保持一致，仅统计所属番剧已上架、分集已上架且当前生效视频就绪（`READY`、未删除、存在主播放清单）的记录；`processingVideos` 与 `failedVideos` 统计未逻辑删除的分集视频版本。

**请求参数**

无请求参数

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "totalAnimes": 100,
    "publishedAnimes": 80,
    "draftAnimes": 12,
    "offlineAnimes": 8,
    "airingAnimes": 25,
    "totalEpisodes": 1200,
    "publishedEpisodes": 1100,
    "playableEpisodes": 950,
    "processingVideos": 3,
    "failedVideos": 1,
    "totalCategories": 5,
    "totalTags": 48,
    "linkedExternalAnimes": 60,
    "failedExternalSyncs": 2
  }
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |

---

## GET /api/v1/admin/files/stats

查询可用文件资产数量与总占用空间统计。

**请求参数**

无请求参数

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "availableFiles": 50,
    "boundFiles": 42,
    "imageFiles": 35,
    "videoFiles": 15,
    "totalAvailableBytes": 104857600,
    "totalBoundBytes": 94371840
  }
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |

---

## GET /api/v1/admin/interactions/stats

查询全站收藏、弹幕、评价、评论总量与治理状态分布，以及近 N 天未删除互动内容（含正常及隐藏/屏蔽状态，排除 `DELETED`）按 UTC 创建自然日分布趋势。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `days` | `integer` | `query` | ❌ | 趋势统计天数，默认 `7`，范围 `1~30` |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "totalFavorites": 88,
    "normalDanmakus": 500,
    "hiddenDanmakus": 12,
    "normalReviews": 45,
    "blockedReviews": 3,
    "normalComments": 210,
    "blockedComments": 9,
    "days": 7,
    "dailyTrends": [
      { "date": "2026-12-16", "danmakuCount": 20, "reviewCount": 2, "commentCount": 8 },
      { "date": "2026-12-22", "danmakuCount": 35, "reviewCount": 4, "commentCount": 11 }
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
