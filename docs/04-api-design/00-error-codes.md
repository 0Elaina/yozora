# 全局错误码与统一响应规范

## 统一响应结构

所有 HTTP 接口按 RESTful 语义返回对应 HTTP 状态码，响应体统一采用 `ApiResponse<T>` 结构（为 `null` 的字段自动省略）：

```json
{
  "code": "SUCCESS",
  "message": "响应成功",
  "data": {}
}
```

参数校验失败时返回结构化 `errors` 数组：

```json
{
  "code": "VALIDATION_FAILED",
  "message": "参数校验失败",
  "errors": [
    {
      "field": "username",
      "message": "用户名不能为空"
    }
  ]
}
```

分页数据统一封装在 `data` 的 `PageResult<T>` 中，包含 `items`、`total`、`page`、`size` 四个字段；所有对外返回的 ID 字段统一序列化为 `String`。

每次 HTTP 响应均在响应头中返回 `X-Request-Id`，用于前后端与跨微服务日志串联排查（客户端传入合法值时原样透传，缺失或非法时自动生成 32 位随机 ID）。

---

## 全局错误码表

以下错误码定义于 `com.nep.yozora.common.core.response.ApiCode`：

| HTTP 状态码 | 错误码 | 默认提示文案 | 说明 |
| :--- | :--- | :--- | :--- |
| `200` | `SUCCESS` | 响应成功 | 请求处理成功 |
| `400` | `BAD_REQUEST` | 请求参数错误 | 缺参、参数类型不匹配、请求体格式错误等 |
| `400` | `VALIDATION_FAILED` | 参数校验失败 | Bean Validation / 约束校验失败（附带 `errors`） |
| `401` | `UNAUTHORIZED` | 未登录或登录已过期 | 缺少有效认证上下文或令牌失效 |
| `403` | `FORBIDDEN` | 无权限访问 | 账号类型或角色不满足访问要求 |
| `404` | `NOT_FOUND` | 资源不存在 | 未知路由或目标业务资源不存在 |
| `405` | `METHOD_NOT_ALLOWED` | 不支持的请求方法 | HTTP 方法不匹配 |
| `409` | `CONFLICT` | 资源冲突 | 唯一约束冲突、重复操作或业务状态冲突 |
| `413` | `CONTENT_TOO_LARGE` | 上传内容超过大小限制 | 请求或上传文件超过限制 |
| `415` | `UNSUPPORTED_MEDIA_TYPE` | 不支持的媒体类型 | `Content-Type` 不受支持 |
| `429` | `TOO_MANY_REQUESTS` | 请求过于频繁，请稍后再试 | 触发频率限制 |
| `500` | `INTERNAL_ERROR` | 服务器内部错误 | 未预期服务端异常（屏蔽内部堆栈与详情） |
| `503` | `SERVICE_UNAVAILABLE` | 服务暂不可用 | 下游依赖或服务不可用 |
