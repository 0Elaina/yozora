# 番剧评分、短评与内容治理接口文档（`yozora-interaction`）

通用错误码与统一响应结构参见 [00-error-codes.md](00-error-codes.md)。对外浏览器端接口（`/api/v1/**`）所有雪花 ID 字段均序列化为 `String`；`GET /api/v1/reviews/animes/{animeId}` 公开免登录并兼容普通用户登录态，其余 C 端接口须携带普通用户 `Authorization: Bearer <accessToken>`，`/api/v1/admin/reviews/**` 须携带管理员 `Authorization: Bearer <accessToken>`。

### 评分与短评领域错误码（`InteractionApiCode`）

| HTTP 状态码 | 错误码 | 默认提示文案 |
| :--- | :--- | :--- |
| `400` | `REVIEW_ANIME_UNAVAILABLE` | 该番剧未上架或已下架，暂不可发表或修改评价 |
| `404` | `REVIEW_NOT_FOUND` | 评价不存在 |
| `403` | `REVIEW_BLOCKED_RESTRICTED` | 该番剧评价已被管理员屏蔽，暂不可修改或删除 |
| `400` | `REVIEW_LIKE_UNAVAILABLE` | 该评价暂不可点赞 |

---

## PUT /api/v1/reviews/animes/{animeId}

普通用户幂等发表或修改指定已上架番剧的个人评分与可选短评（每人每部番剧最多一条未删除评价，已有 `BLOCKED` 记录时禁止修改；同事务原子维护 `anime_stats` 的 `rating_count` 与 `rating_sum`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `animeId` | `long` | `path` | ✅ | 番剧主键 ID，须大于 0 |
| `score` | `integer` | `body` | ✅ | 番剧评分，范围 `1`~`10` |
| `content` | `string` | `body` | ❌ | 短评正文，最大 500 字符，允许常规换行，禁止非法控制字符；纯空白或省略视为仅打分（清空短评） |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "id": "1928374655123463001",
    "animeId": "1928374655123457001",
    "score": 9,
    "content": "节奏温柔治愈，作画和配乐都很顶",
    "likeCount": 0,
    "status": "NORMAL",
    "createdAt": "2026-12-20T06:00:00Z",
    "updatedAt": "2026-12-20T06:00:00Z"
  }
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` / `REVIEW_ANIME_UNAVAILABLE` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` / `REVIEW_BLOCKED_RESTRICTED` |
| `404` | `ANIME_NOT_FOUND` |
| `409` | `CONFLICT` |
| `429` | `TOO_MANY_REQUESTS` |

---

## DELETE /api/v1/reviews/{reviewId}

普通用户逻辑删除本人处于 `NORMAL` 状态的评价（不校验番剧当前上架状态；非本人返回 `403`，已被管理员屏蔽返回 `403 REVIEW_BLOCKED_RESTRICTED`，删除成功同事务原子递减 `anime_stats` 评分统计）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `reviewId` | `long` | `path` | ✅ | 评价主键 ID，须大于 0 |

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
| `403` | `FORBIDDEN` / `REVIEW_BLOCKED_RESTRICTED` |
| `404` | `REVIEW_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## GET /api/v1/reviews/animes/{animeId}

公开免登录分页查询指定番剧的正常有正文短评列表（批量回填作者昵称与头像，携带普通用户登录态时动态回填 `liked` 与 `mine`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `animeId` | `long` | `path` | ✅ | 番剧主键 ID，须大于 0 |
| `page` | `long` | `query` | ❌ | 页码，默认 `1`，最小 `1` |
| `size` | `long` | `query` | ❌ | 每页条数，默认 `20`，范围 `1`~`100` |
| `sort` | `string` | `query` | ❌ | 排序方式，默认 `HOT`：`HOT`=点赞数倒序，`LATEST`=创建时间倒序，`SCORE_DESC`=评分倒序，`SCORE_ASC`=评分正序 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "items": [
      {
        "id": "1928374655123463001",
        "animeId": "1928374655123457001",
        "score": 9,
        "content": "节奏温柔治愈，作画和配乐都很顶",
        "likeCount": 12,
        "liked": true,
        "mine": false,
        "authorNickname": "夜空旅人",
        "authorAvatarUrl": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456001.png",
        "createdAt": "2026-12-20T06:00:00Z",
        "updatedAt": "2026-12-20T06:00:00Z"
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

---

## GET /api/v1/reviews/me

普通用户按最近更新时间倒序分页查看「我的评价」（包含仅打分无正文及已被管理员屏蔽记录，批量回填番剧基础摘要并标注 `animeAvailable`）。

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
        "id": "1928374655123463001",
        "animeId": "1928374655123457001",
        "title": "葬送的芙莉莲",
        "originalTitle": "葬送のフリーレン",
        "coverUrl": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456002.webp",
        "releaseYear": 2023,
        "releaseSeason": "AUTUMN",
        "broadcastStatus": "FINISHED",
        "animeAvailable": true,
        "score": 9,
        "content": "节奏温柔治愈，作画和配乐都很顶",
        "likeCount": 12,
        "status": "NORMAL",
        "createdAt": "2026-12-20T06:00:00Z",
        "updatedAt": "2026-12-20T06:00:00Z"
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
| `429` | `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/reviews/{reviewId}/like

普通用户幂等点赞指定短评（校验目标评价存在、处于 `NORMAL` 状态且包含短评正文，底层写入共享 `content_likes` 表并同事务按实际写入行数原子递增 `like_count`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `reviewId` | `long` | `path` | ✅ | 评价主键 ID，须大于 0 |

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
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` / `REVIEW_LIKE_UNAVAILABLE` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `REVIEW_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## DELETE /api/v1/reviews/{reviewId}/like

普通用户幂等取消点赞指定评价（不校验评价当前状态，确保已屏蔽或已删除评价仍可取消，同事务按实际删除行数原子递减 `like_count`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `reviewId` | `long` | `path` | ✅ | 评价主键 ID，须大于 0 |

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
| `429` | `TOO_MANY_REQUESTS` |

---

## GET /api/v1/admin/reviews

管理员多维度分页检索未逻辑删除的番剧评价列表（按 `createdAt`、`id` 倒序，批量回填番剧标题与评价用户用户名/昵称）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `page` | `long` | `query` | ❌ | 页码，默认 `1`，最小 `1` |
| `size` | `long` | `query` | ❌ | 每页条数，默认 `20`，范围 `1`~`100` |
| `animeId` | `long` | `query` | ❌ | 所属番剧 ID，须大于 0 |
| `userId` | `long` | `query` | ❌ | 评价用户 ID，须大于 0 |
| `status` | `string` | `query` | ❌ | 治理状态筛选，仅支持 `NORMAL`=正常可见、`BLOCKED`=已屏蔽 |
| `hasContent` | `boolean` | `query` | ❌ | 是否包含短评正文：`true`=仅看短评，`false`=仅看纯打分 |
| `keyword` | `string` | `query` | ❌ | 短评正文关键词模糊匹配，最大 100 字符 |
| `createdFrom` | `string` | `query` | ❌ | 创建时间起（ISO-8601 UTC 时间），不能晚于 `createdTo` |
| `createdTo` | `string` | `query` | ❌ | 创建时间止（ISO-8601 UTC 时间） |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "items": [
      {
        "id": "1928374655123463001",
        "animeId": "1928374655123457001",
        "animeTitle": "葬送的芙莉莲",
        "userId": "1928374655123456001",
        "username": "yozora_fan",
        "nickname": "夜空旅人",
        "score": 9,
        "content": "节奏温柔治愈，作画和配乐都很顶",
        "likeCount": 12,
        "status": "NORMAL",
        "createdAt": "2026-12-20T06:00:00Z",
        "updatedAt": "2026-12-20T06:00:00Z"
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
| `429` | `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/admin/reviews/{reviewId}/status

管理员切换单条未逻辑删除评价的治理状态（仅允许 `NORMAL` 与 `BLOCKED` 互转，同状态幂等，实际翻转时同事务批量原子更新 `anime_stats` 评分统计）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `reviewId` | `long` | `path` | ✅ | 评价主键 ID，须大于 0 |
| `status` | `string` | `body` | ✅ | 目标状态，仅支持 `NORMAL`=正常可见、`BLOCKED`=屏蔽 |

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
| `404` | `REVIEW_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/admin/reviews/batch-status

管理员批量切换未逻辑删除评价的治理状态（去重幂等跳过不存在、已逻辑删除或已同状态项，按实际状态翻转行数与分值和同事务单次批量 SQL 更新 `anime_stats`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `reviewIds` | `string[]` | `body` | ✅ | 评价雪花 ID 字符串列表，非空，单次最多 100 条，每项须为正整数 |
| `status` | `string` | `body` | ✅ | 目标状态，仅支持 `NORMAL`=正常可见、`BLOCKED`=屏蔽 |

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
| `429` | `TOO_MANY_REQUESTS` |

---

## DELETE /api/v1/admin/reviews/{reviewId}

管理员逻辑删除单条未删除评价（置为 `DELETED` 不可恢复；仅当删前为 `NORMAL` 时同事务原子扣减 `anime_stats` 评分统计，已屏蔽评价删除不重复扣减）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `reviewId` | `long` | `path` | ✅ | 评价主键 ID，须大于 0 |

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
| `404` | `REVIEW_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /api/v1/admin/reviews/batch-delete

管理员批量逻辑删除未删除评价（去重幂等跳过不存在或已删除项，仅按删前为 `NORMAL` 的条数与分值和同事务单次批量 SQL 扣减 `anime_stats`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `reviewIds` | `string[]` | `body` | ✅ | 评价雪花 ID 字符串列表，非空，单次最多 100 条，每项须为正整数 |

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
| `429` | `TOO_MANY_REQUESTS` |
