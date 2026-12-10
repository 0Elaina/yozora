# 番剧标签接口文档（`yozora-anime`）

通用错误码与统一响应结构参见 [00-error-codes.md](00-error-codes.md)。对外浏览器端接口（`/api/v1/**`）所有雪花 ID 字段均序列化为 `String`；`/api/v1/tags` 公开免登录，`/api/v1/admin/**` 须携带管理员 `Authorization: Bearer <accessToken>`。

### 标签领域错误码（`AnimeApiCode`）

| HTTP 状态码 | 错误码 | 默认提示文案 |
| :--- | :--- | :--- |
| `404` | `TAG_NOT_FOUND` | 标签不存在 |
| `409` | `TAG_NAME_ALREADY_EXISTS` | 标签名称已存在 |

---

## GET /api/v1/tags

C 端公开查询启用状态的标签列表（按 `featured` 降序、`sortOrder` 升序、`id` 升序，走单 Key Redis 缓存并在内存按 `featured` 过滤）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `featured` | `boolean` | `query` | ❌ | 推荐标记筛选：`true`=仅推荐标签，`false`=仅普通标签，不传返回全部启用标签 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": [
    {
      "id": "1928374655123456101",
      "name": "日常",
      "featured": true,
      "sortOrder": 10
    }
  ]
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `BAD_REQUEST` |
| `429` | `TOO_MANY_REQUESTS` |

---

## GET /api/v1/admin/tags

管理员分页检索标签列表（支持按状态、推荐标记与名称模糊筛选，按 `featured` 降序、`sortOrder` 升序、`id` 升序）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `page` | `long` | `query` | ❌ | 页码，默认 `1`，最小 `1` |
| `size` | `long` | `query` | ❌ | 每页条数，默认 `20`，范围 `1`~`100` |
| `status` | `string` | `query` | ❌ | 状态筛选：`ENABLED`=启用，`DISABLED`=停用 |
| `featured` | `boolean` | `query` | ❌ | 推荐标记筛选：`true`=推荐，`false`=普通 |
| `keyword` | `string` | `query` | ❌ | 标签名称模糊匹配关键词，最大 100 字符 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "items": [
      {
        "id": "1928374655123456101",
        "name": "日常",
        "featured": true,
        "sortOrder": 10,
        "status": "ENABLED",
        "createdAt": "2026-12-09T14:00:00Z",
        "updatedAt": "2026-12-09T14:00:00Z"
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

## POST /api/v1/admin/tags

管理员新增单个标签（默认状态为 `ENABLED`），成功后返回新建标签主键 ID 字符串并清理 C 端标签缓存。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `name` | `string` | `body` | ✅ | 标签名称，非空，最大 32 字符（大小写不敏感唯一） |
| `featured` | `boolean` | `body` | ❌ | 是否推荐展示，不传默认 `false` |
| `sortOrder` | `integer` | `body` | ❌ | 排序权重，范围 `0`~`99999`，不传默认 `0` |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": "1928374655123456101"
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `409` | `TAG_NAME_ALREADY_EXISTS` |
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /api/v1/admin/tags/batch

管理员批量新增标签（大小写不敏感去重并跳过库中已存在项，新项默认 `featured=false`、`sortOrder=0`、`status=ENABLED`）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `names` | `string[]` | `body` | ✅ | 标签名称列表，非空，单次最多 100 条，每项非空且最大 32 字符 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "createdCount": 2,
    "skippedNames": [
      "日常"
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
| `409` | `TAG_NAME_ALREADY_EXISTS` |
| `429` | `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/admin/tags/{tagId}

管理员编辑单个标签的名称、推荐标记与排序权重，成功后清理 C 端标签缓存。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `tagId` | `long` | `path` | ✅ | 标签主键 ID，须大于 0 |
| `name` | `string` | `body` | ✅ | 标签名称，非空，最大 32 字符（大小写不敏感唯一） |
| `featured` | `boolean` | `body` | ❌ | 是否推荐展示，不传默认 `false` |
| `sortOrder` | `integer` | `body` | ❌ | 排序权重，范围 `0`~`99999`，不传默认 `0` |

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
| `404` | `TAG_NOT_FOUND` |
| `409` | `TAG_NAME_ALREADY_EXISTS` |
| `429` | `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/admin/tags/{tagId}/status

管理员启停单个标签（目标状态相同时幂等跳过，变更时清理 C 端标签缓存）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `tagId` | `long` | `path` | ✅ | 标签主键 ID，须大于 0 |
| `status` | `string` | `body` | ✅ | 目标状态：`ENABLED`=启用，`DISABLED`=停用 |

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
| `404` | `TAG_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/admin/tags/batch-status

管理员批量启停标签（去重幂等更新，跳过不存在或已同状态 ID，有实际变更时清理 C 端标签缓存）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `tagIds` | `string[]` | `body` | ✅ | 标签雪花 ID 字符串列表，非空，单次最多 100 条，每项须为正整数 |
| `status` | `string` | `body` | ✅ | 目标状态：`ENABLED`=启用，`DISABLED`=停用 |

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

## PUT /api/v1/admin/tags/{tagId}/featured

管理员切换单个标签的推荐展示标记（目标值相同时幂等跳过，变更时清理 C 端标签缓存）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `tagId` | `long` | `path` | ✅ | 标签主键 ID，须大于 0 |
| `featured` | `boolean` | `body` | ✅ | 目标推荐标记：`true`=设为推荐，`false`=取消推荐 |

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
| `404` | `TAG_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/admin/tags/batch-featured

管理员批量设置或取消标签推荐标记（去重幂等更新，有实际变更时清理 C 端标签缓存）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `tagIds` | `string[]` | `body` | ✅ | 标签雪花 ID 字符串列表，非空，单次最多 100 条，每项须为正整数 |
| `featured` | `boolean` | `body` | ✅ | 目标推荐标记：`true`=设为推荐，`false`=取消推荐 |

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

## DELETE /api/v1/admin/tags/{tagId}

管理员物理删除单个标签（事务内同步解绑 `anime_tags` 关联），成功后清理 C 端标签缓存。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `tagId` | `long` | `path` | ✅ | 标签主键 ID，须大于 0 |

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
| `404` | `TAG_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /api/v1/admin/tags/batch-delete

管理员批量物理删除标签（事务内同步解绑 `anime_tags` 关联，去重幂等跳过不存在 ID，有实际删除时清理 C 端标签缓存）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `tagIds` | `string[]` | `body` | ✅ | 标签雪花 ID 字符串列表，非空，单次最多 100 条，每项须为正整数 |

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
