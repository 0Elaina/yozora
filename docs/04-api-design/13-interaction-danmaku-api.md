# 分集弹幕与内容治理接口文档（`yozora-interaction`）

通用错误码与统一响应结构参见 [00-error-codes.md](00-error-codes.md)。对外浏览器端接口（`/api/v1/**`）所有雪花 ID 字段均序列化为 `String`；`GET /api/v1/danmakus/episodes/{episodeId}` 公开免登录并兼容普通用户登录态，其余 C 端接口须携带普通用户 `Authorization: Bearer <accessToken>`，`/api/v1/admin/danmakus/**` 须携带管理员 `Authorization: Bearer <accessToken>`。网关对 `POST /api/v1/danmakus/**` 单独配置低频限流（`1 req/s`，突发容量 `3`）。

### 弹幕领域错误码（`InteractionApiCode`）

| HTTP 状态码 | 错误码 | 默认提示文案 |
| :--- | :--- | :--- |
| `400` | `DANMAKU_EPISODE_UNAVAILABLE` | 该分集暂不可播或已下架，暂不可发送弹幕 |
| `404` | `DANMAKU_NOT_FOUND` | 弹幕不存在 |

---

## GET /api/v1/danmakus/episodes/{episodeId}

公开免登录拉取指定分集的正常点播时间轴弹幕（受可配置弹幕池上限 `max-fetch-size` 约束，默认 `3000` 条；超上限时保留最新发出的 N 条再按 `timeMs`、`id` 升序返回；携带普通用户登录态时动态计算 `mine`，不暴露其他发送者身份信息）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `episodeId` | `long` | `path` | ✅ | 分集主键 ID，须大于 0 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": [
    {
      "id": "1928374655123462001",
      "timeMs": 125400,
      "mode": "SCROLL",
      "color": "#FFFFFF",
      "content": "前方高能！",
      "mine": true,
      "createdAt": "2026-12-20T06:00:00Z"
    }
  ]
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /api/v1/danmakus/episodes/{episodeId}

普通用户向指定可播分集发送时间轴弹幕（事务外校验分集与番剧均已上架且具备有效时长，超总时长时自动钳制至分集末尾，正文去除首尾空白且禁止控制字符，颜色规范化为大写 `#RRGGBB`，同事务原子递增 `anime_stats.danmaku_count`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `episodeId` | `long` | `path` | ✅ | 分集主键 ID，须大于 0 |
| `timeMs` | `integer` | `body` | ✅ | 弹幕时间点（毫秒），最小 `0`，超分集总时长时自动钳制 |
| `mode` | `string` | `body` | ❌ | 展示模式，默认 `SCROLL`：`SCROLL`=滚动，`TOP`=顶部，`BOTTOM`=底部 |
| `color` | `string` | `body` | ❌ | 颜色十六进制值，默认 `#FFFFFF`，格式须为 `#RRGGBB` |
| `content` | `string` | `body` | ✅ | 弹幕正文，非空，最大 100 字符，禁止包含换行或控制字符 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "id": "1928374655123462001",
    "timeMs": 125400,
    "mode": "SCROLL",
    "color": "#FFFFFF",
    "content": "前方高能！",
    "mine": true,
    "createdAt": "2026-12-20T06:00:00Z"
  }
}
```

**业务码**

| 状态码 | 业务码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` / `DANMAKU_EPISODE_UNAVAILABLE` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `404` | `EPISODE_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## DELETE /api/v1/danmakus/{danmakuId}

普通用户逻辑删除本人发送的可见弹幕（仅允许操作处于 `NORMAL` 状态的本人弹幕，已隐藏或已删除记录视同不可见返回 `404`，非本人返回 `403`；删除成功同事务原子递减 `anime_stats.danmaku_count`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `danmakuId` | `long` | `path` | ✅ | 弹幕主键 ID，须大于 0 |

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
| `404` | `DANMAKU_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## GET /api/v1/admin/danmakus

管理员按番剧、分集、发送者、治理状态、正文关键词与发送时间范围分页检索未逻辑删除的弹幕列表（按 `createdAt`、`id` 倒序，批量回填番剧标题、分集编号/标题与发送者用户名/昵称）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `page` | `long` | `query` | ❌ | 页码，默认 `1`，最小 `1` |
| `size` | `long` | `query` | ❌ | 每页条数，默认 `20`，范围 `1`~`100` |
| `animeId` | `long` | `query` | ❌ | 所属番剧 ID，须大于 0 |
| `episodeId` | `long` | `query` | ❌ | 所属分集 ID，须大于 0 |
| `userId` | `long` | `query` | ❌ | 发送者用户 ID，须大于 0 |
| `status` | `string` | `query` | ❌ | 治理状态筛选，仅支持 `NORMAL`=正常可见、`HIDDEN`=已隐藏 |
| `keyword` | `string` | `query` | ❌ | 弹幕正文关键词模糊匹配，最大 100 字符 |
| `createdFrom` | `string` | `query` | ❌ | 发送时间起（ISO-8601 UTC 时间），不能晚于 `createdTo` |
| `createdTo` | `string` | `query` | ❌ | 发送时间止（ISO-8601 UTC 时间） |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "items": [
      {
        "id": "1928374655123462001",
        "animeId": "1928374655123457001",
        "animeTitle": "葬送的芙莉莲",
        "episodeId": "1928374655123458001",
        "episodeType": "MAIN",
        "episodeNumber": "1",
        "episodeTitle": "冒险的终点",
        "userId": "1928374655123456001",
        "username": "yozora_fan",
        "nickname": "夜空旅人",
        "timeMs": 125400,
        "mode": "SCROLL",
        "color": "#FFFFFF",
        "content": "前方高能！",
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

## PUT /api/v1/admin/danmakus/{danmakuId}/status

管理员切换单条未逻辑删除弹幕的治理状态（仅允许 `NORMAL` 与 `HIDDEN` 互转，同状态幂等，实际翻转时同事务原子维护 `anime_stats.danmaku_count`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `danmakuId` | `long` | `path` | ✅ | 弹幕主键 ID，须大于 0 |
| `status` | `string` | `body` | ✅ | 目标状态，仅支持 `NORMAL`=正常可见、`HIDDEN`=隐藏 |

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
| `404` | `DANMAKU_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/admin/danmakus/batch-status

管理员批量切换未逻辑删除弹幕的治理状态（去重幂等跳过不存在、已逻辑删除或已同状态项，按实际状态翻转行数同事务分组原子维护 `anime_stats.danmaku_count`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `danmakuIds` | `string[]` | `body` | ✅ | 弹幕雪花 ID 字符串列表，非空，单次最多 100 条，每项须为正整数 |
| `status` | `string` | `body` | ✅ | 目标状态，仅支持 `NORMAL`=正常可见、`HIDDEN`=隐藏 |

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

## DELETE /api/v1/admin/danmakus/{danmakuId}

管理员逻辑删除单条未删除弹幕（置为 `DELETED` 不可恢复；仅当删前为 `NORMAL` 时同事务原子递减 `anime_stats.danmaku_count`，已隐藏弹幕删除不重复扣减）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `danmakuId` | `long` | `path` | ✅ | 弹幕主键 ID，须大于 0 |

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
| `404` | `DANMAKU_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /api/v1/admin/danmakus/batch-delete

管理员批量逻辑删除未删除弹幕（去重幂等跳过不存在或已删除项，仅按删前为 `NORMAL` 的行数同事务分组原子递减 `anime_stats.danmaku_count`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `danmakuIds` | `string[]` | `body` | ✅ | 弹幕雪花 ID 字符串列表，非空，单次最多 100 条，每项须为正整数 |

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
