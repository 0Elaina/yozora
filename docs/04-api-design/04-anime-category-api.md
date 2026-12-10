# 番剧分类接口文档（`yozora-anime`）

通用错误码与统一响应结构参见 [00-error-codes.md](00-error-codes.md)。对外浏览器端接口（`/api/v1/**`）所有雪花 ID 字段均序列化为 `String`；`/api/v1/categories` 公开免登录，`/api/v1/admin/**` 须携带管理员 `Authorization: Bearer <accessToken>`。

### 分类领域错误码（`AnimeApiCode`）

| HTTP 状态码 | 错误码 | 默认提示文案 |
| :--- | :--- | :--- |
| `404` | `CATEGORY_NOT_FOUND` | 分类不存在 |
| `409` | `CATEGORY_ALREADY_EXISTS` | 分类编码或名称已存在 |
| `409` | `CATEGORY_IN_USE` | 分类下存在关联番剧，无法删除 |

---

## GET /api/v1/categories

C 端公开查询全部启用状态的分类列表（按 `sortOrder` 升序、`id` 升序，走 Redis Cache-Aside 缓存）。

**请求参数**

无请求参数。

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": [
    {
      "id": "1928374655123456001",
      "code": "tv",
      "name": "TV动画",
      "sortOrder": 10
    }
  ]
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `429` | `TOO_MANY_REQUESTS` |

---

## GET /api/v1/admin/categories

管理员分页检索分类列表（支持按状态筛选与名称/编码模糊搜索，按 `sortOrder` 升序、`id` 升序）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `page` | `long` | `query` | ❌ | 页码，默认 `1`，最小 `1` |
| `size` | `long` | `query` | ❌ | 每页条数，默认 `20`，范围 `1`~`100` |
| `status` | `string` | `query` | ❌ | 状态筛选：`ENABLED`=启用，`DISABLED`=停用 |
| `keyword` | `string` | `query` | ❌ | 名称或编码模糊匹配关键词，最大 100 字符 |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {
    "items": [
      {
        "id": "1928374655123456001",
        "code": "tv",
        "name": "TV动画",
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

## POST /api/v1/admin/categories

管理员新增单个分类（默认状态为 `ENABLED`），成功后返回新建分类主键 ID 字符串并清理 C 端分类缓存。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `code` | `string` | `body` | ✅ | 分类唯一编码，最大 32 字符，仅支持小写字母、数字和连字符 |
| `name` | `string` | `body` | ✅ | 分类名称，非空，最大 32 字符（大小写不敏感唯一） |
| `sortOrder` | `integer` | `body` | ❌ | 排序权重，范围 `0`~`99999`，不传默认 `0` |

**响应示例**

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": "1928374655123456001"
}
```

**错误码**

| 状态码 | 错误码 |
| :--- | :--- |
| `400` | `VALIDATION_FAILED` / `BAD_REQUEST` |
| `401` | `UNAUTHORIZED` |
| `403` | `FORBIDDEN` |
| `409` | `CATEGORY_ALREADY_EXISTS` |
| `429` | `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/admin/categories/{categoryId}

管理员编辑单个分类的编码、名称与排序权重，成功后清理 C 端分类缓存。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `categoryId` | `long` | `path` | ✅ | 分类主键 ID，须大于 0 |
| `code` | `string` | `body` | ✅ | 分类唯一编码，最大 32 字符，仅支持小写字母、数字和连字符 |
| `name` | `string` | `body` | ✅ | 分类名称，非空，最大 32 字符（大小写不敏感唯一） |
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
| `404` | `CATEGORY_NOT_FOUND` |
| `409` | `CATEGORY_ALREADY_EXISTS` |
| `429` | `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/admin/categories/{categoryId}/status

管理员启停单个分类（目标状态相同时幂等跳过，变更时清理 C 端分类缓存）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `categoryId` | `long` | `path` | ✅ | 分类主键 ID，须大于 0 |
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
| `404` | `CATEGORY_NOT_FOUND` |
| `429` | `TOO_MANY_REQUESTS` |

---

## PUT /api/v1/admin/categories/batch-status

管理员批量启停分类（去重幂等更新，跳过不存在或已同状态 ID，有实际变更时清理 C 端分类缓存）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `categoryIds` | `string[]` | `body` | ✅ | 分类雪花 ID 字符串列表，非空，单次最多 100 条，每项须为正整数 |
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

## DELETE /api/v1/admin/categories/{categoryId}

管理员物理删除单个分类（存在未逻辑删除的关联番剧时拒绝删除），成功后清理 C 端分类缓存。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `categoryId` | `long` | `path` | ✅ | 分类主键 ID，须大于 0 |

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
| `404` | `CATEGORY_NOT_FOUND` |
| `409` | `CATEGORY_IN_USE` |
| `429` | `TOO_MANY_REQUESTS` |

---

## POST /api/v1/admin/categories/batch-delete

管理员批量物理删除分类（存在未逻辑删除的关联番剧时整体拒绝删除；去重幂等跳过不存在 ID，有实际删除时清理 C 端分类缓存）。

**请求参数**

| 字段 | 类型 | 位置 | 必填 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `categoryIds` | `string[]` | `body` | ✅ | 分类雪花 ID 字符串列表，非空，单次最多 100 条，每项须为正整数 |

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
| `409` | `CATEGORY_IN_USE` |
| `429` | `TOO_MANY_REQUESTS` |
