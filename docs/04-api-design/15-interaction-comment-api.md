# 评论、回复与内容治理接口文档（`yozora-interaction`）

通用错误码与统一响应结构参见 [00-error-codes.md](00-error-codes.md)。对外浏览器端接口（`/api/v1/**`）所有雪花 ID 字段均序列化为 `String`；`GET /api/v1/comments` 与 `GET /api/v1/comments/{rootId}/replies` 公开免登录并兼容普通用户登录态，其余 C 端接口须携带普通用户 `Authorization: Bearer <accessToken>`，`/api/v1/admin/comments/**` 须携带管理员 `Authorization: Bearer <accessToken>`。网关对 `POST /api/v1/comments/**` 单独配置低频限流（`1 req/s`，突发容量 `3`）。

### 评论领域错误码（`InteractionApiCode`）

| HTTP 状态码 | 错误码 | 默认提示文案 |
| :--- | :--- | :--- |
| `400` | `COMMENT_TARGET_UNAVAILABLE` | 该番剧或分集未上架或已下架，暂不可发表评论 |
| `404` | `COMMENT_NOT_FOUND` | 评论不存在 |
| `403` | `COMMENT_BLOCKED_RESTRICTED` | 该评论已被管理员屏蔽，暂不可删除 |
| `400` | `COMMENT_LIKE_UNAVAILABLE` | 该评论暂不可点赞 |

---

## GET /api/v1/comments

公开免登录分页查询指定番剧讨论区或分集评论区的正常主楼列表（单次窗口函数查询附带每条主楼前 3 条预览回复，批量回填作者与被回复者昵称头像，携带普通用户登录态时动态回填 `liked` 与 `mine`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `targetType` | `string` | `query` | ✅ | 挂载目标类型：`ANIME`=番剧讨论区，`EPISODE`=分集评论区 |
| `targetId` | `long` | `query` | ✅ | 挂载目标主键 ID（番剧 ID 或分集 ID），须大于 0 |
| `sort` | `string` | `query` | ❌ | 排序方式，默认 `HOT`：`HOT`=点赞数倒序，`LATEST`=创建时间倒序 |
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
        "id": "1928374655123464001",
        "animeId": "1928374655123457001",
        "targetType": "EPISODE",
        "targetId": "1928374655123458001",
        "content": "这一话的演出太神了！",
        "replyCount": 2,
        "likeCount": 15,
        "liked": true,
        "mine": false,
        "authorNickname": "夜空旅人",
        "authorAvatarUrl": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456001.png",
        "previewReplies": [
          {
            "id": "1928374655123464002",
            "rootId": "1928374655123464001",
            "parentId": "1928374655123464001",
            "content": "配乐一响直接破防",
            "likeCount": 3,
            "liked": false,
            "mine": false,
            "authorNickname": "追番路人",
            "authorAvatarUrl": null,
            "replyToNickname": null,
            "createdAt": "2026-12-20T06:05:00Z"
          }
        ],
        "createdAt": "2026-12-20T06:00:00Z"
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

## GET /api/v1/comments/{rootId}/replies

公开免登录按创建时间正序分页查询指定正常主楼下的全部子回复（若主楼不存在或非 `NORMAL` 状态返回 `404`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `rootId` | `long` | `path` | ✅ | 主楼评论主键 ID，须大于 0 |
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
        "id": "1928374655123464003",
        "rootId": "1928374655123464001",
        "parentId": "1928374655123464002",
        "content": "同感，ED 插入时机绝了",
        "likeCount": 1,
        "liked": false,
        "mine": true,
        "authorNickname": "星辰观察员",
        "authorAvatarUrl": null,
        "replyToNickname": "追番路人",
        "createdAt": "2026-12-20T06:10:00Z"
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
| `404` | `COMMENT_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## GET /api/v1/comments/me

普通用户按创建时间倒序分页查看「我的评论」（包含主楼、子回复及已被管理员屏蔽记录，批量回填所属番剧与分集摘要并标注可用性）。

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
        "id": "1928374655123464001",
        "animeId": "1928374655123457001",
        "animeTitle": "葬送的芙莉莲",
        "coverUrl": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456002.webp",
        "animeAvailable": true,
        "targetType": "EPISODE",
        "targetId": "1928374655123458001",
        "episodeType": "MAIN",
        "episodeNumber": "1",
        "episodeTitle": "冒险的终点",
        "episodeAvailable": true,
        "rootId": null,
        "parentId": null,
        "content": "这一话的演出太神了！",
        "replyCount": 2,
        "likeCount": 15,
        "status": "NORMAL",
        "createdAt": "2026-12-20T06:00:00Z"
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

## POST /api/v1/comments

普通用户在已上架的番剧讨论区或分集评论区发表主楼评论（同事务原子递增 `anime_stats.comment_count`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `targetType` | `string` | `body` | ✅ | 挂载目标类型：`ANIME`=番剧讨论区，`EPISODE`=分集评论区 |
| `targetId` | `long` | `body` | ✅ | 挂载目标主键 ID，须大于 0 |
| `content` | `string` | `body` | ✅ | 评论正文，非空，最大 1000 字符，允许常规换行，禁止非法控制字符 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "id": "1928374655123464001",
    "animeId": "1928374655123457001",
    "targetType": "ANIME",
    "targetId": "1928374655123457001",
    "content": "这部番后劲太大了",
    "replyCount": 0,
    "likeCount": 0,
    "liked": false,
    "mine": true,
    "authorNickname": "夜空旅人",
    "authorAvatarUrl": "http://localhost:9000/yozora-public/images/2026/12/1928374655123456001.png",
    "previewReplies": [],
    "createdAt": "2026-12-20T06:00:00Z"
  }
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` / `COMMENT_TARGET_UNAVAILABLE` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `ANIME_NOT_FOUND` / `EPISODE_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /api/v1/comments/{commentId}/replies

普通用户回复指定正常评论（支持回复主楼或楼中楼子回复，自动归属到同一主楼并按主键升序锁定主楼后递增 `reply_count`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `commentId` | `long` | `path` | ✅ | 被回复评论主键 ID，须大于 0 |
| `content` | `string` | `body` | ✅ | 回复正文，非空，最大 1000 字符，允许常规换行，禁止非法控制字符 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "id": "1928374655123464003",
    "rootId": "1928374655123464001",
    "parentId": "1928374655123464002",
    "content": "同感，ED 插入时机绝了",
    "likeCount": 0,
    "liked": false,
    "mine": true,
    "authorNickname": "星辰观察员",
    "authorAvatarUrl": null,
    "replyToNickname": "追番路人",
    "createdAt": "2026-12-20T06:10:00Z"
  }
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` / `COMMENT_TARGET_UNAVAILABLE` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `COMMENT_NOT_FOUND` / `ANIME_NOT_FOUND` / `EPISODE_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## DELETE /api/v1/comments/{commentId}

普通用户逻辑删除本人 `NORMAL` 评论（删主楼时同事务级联逻辑删除未删子回复并递减 `anime_stats.comment_count`；删子回复时按主键升序锁定主楼与子回复并递减主楼 `reply_count`；已被管理员屏蔽的评论禁止自删）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `commentId` | `long` | `path` | ✅ | 评论主键 ID，须大于 0 |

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
| `403` | `FORBIDDEN` / `COMMENT_BLOCKED_RESTRICTED` |
| `404` | `COMMENT_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/comments/{commentId}/like

普通用户幂等点赞指定可见评论（校验目标评论及所属主楼均为 `NORMAL` 状态，写入共享 `content_likes` 表并同事务原子递增 `like_count`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `commentId` | `long` | `path` | ✅ | 评论主键 ID，须大于 0 |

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
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` / `COMMENT_LIKE_UNAVAILABLE` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `COMMENT_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## DELETE /api/v1/comments/{commentId}/like

普通用户幂等取消点赞指定评论（不校验评论当前状态，同事务按实际删除行数原子递减 `like_count`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `commentId` | `long` | `path` | ✅ | 评论主键 ID，须大于 0 |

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

## GET /api/v1/admin/comments

管理员多维度分页检索未逻辑删除的评论列表（按 `createdAt`、`id` 倒序，批量回填番剧、分集与用户摘要）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `page` | `long` | `query` | ❌ | 页码，默认 `1`，最小 `1` |
| `size` | `long` | `query` | ❌ | 每页条数，默认 `20`，范围 `1`~`100` |
| `animeId` | `long` | `query` | ❌ | 所属番剧 ID，须大于 0 |
| `targetType` | `string` | `query` | ❌ | 目标类型：`ANIME` / `EPISODE` |
| `targetId` | `long` | `query` | ❌ | 目标主键 ID，须大于 0 |
| `rootId` | `long` | `query` | ❌ | 所属主楼评论 ID，须大于 0 |
| `userId` | `long` | `query` | ❌ | 发表用户 ID，须大于 0 |
| `status` | `string` | `query` | ❌ | 治理状态筛选，仅支持 `NORMAL`=正常可见、`BLOCKED`=已屏蔽 |
| `keyword` | `string` | `query` | ❌ | 评论正文关键词模糊匹配，最大 100 字符 |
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
        "id": "1928374655123464002",
        "animeId": "1928374655123457001",
        "animeTitle": "葬送的芙莉莲",
        "targetType": "EPISODE",
        "targetId": "1928374655123458001",
        "episodeType": "MAIN",
        "episodeNumber": "1",
        "episodeTitle": "冒险的终点",
        "rootId": "1928374655123464001",
        "parentId": "1928374655123464001",
        "userId": "1928374655123456002",
        "username": "anime_lover",
        "nickname": "追番路人",
        "replyToUserId": "1928374655123456001",
        "replyToNickname": "夜空旅人",
        "content": "配乐一响直接破防",
        "replyCount": 0,
        "likeCount": 3,
        "status": "NORMAL",
        "createdAt": "2026-12-20T06:05:00Z",
        "updatedAt": "2026-12-20T06:05:00Z"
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

## PUT /api/v1/admin/comments/{commentId}/status

管理员切换单条未逻辑删除评论的治理状态（仅允许 `NORMAL` 与 `BLOCKED` 互转，同状态幂等；屏蔽主楼不改子回复状态以便无损恢复，同步批量维护 `reply_count` 与 `anime_stats.comment_count`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `commentId` | `long` | `path` | ✅ | 评论主键 ID，须大于 0 |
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
| `404` | `COMMENT_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/admin/comments/batch-status

管理员批量切换未逻辑删除评论的治理状态（去重幂等跳过不存在、已逻辑删除或已同状态项，按实际状态翻转行数同事务批量维护主楼 `reply_count` 与 `anime_stats.comment_count`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `commentIds` | `string[]` | `body` | ✅ | 评论雪花 ID 字符串列表，非空，单次最多 100 条，每项须为正整数 |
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

## DELETE /api/v1/admin/comments/{commentId}

管理员逻辑删除单条未删除评论（删主楼时同事务级联逻辑删除其下全部未删子回复；仅对删前为 `NORMAL` 的主楼扣减 `anime_stats.comment_count`，仅对未连带删除主楼的 `NORMAL` 子回复扣减主楼 `reply_count`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `commentId` | `long` | `path` | ✅ | 评论主键 ID，须大于 0 |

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
| `404` | `COMMENT_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /api/v1/admin/comments/batch-delete

管理员批量逻辑删除未删除评论（去重幂等跳过不存在或已删除项，删主楼自动级联逻辑删除未删子回复并单次批量精准扣减对应统计）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `commentIds` | `string[]` | `body` | ✅ | 评论雪花 ID 字符串列表，非空，单次最多 100 条，每项须为正整数 |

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
