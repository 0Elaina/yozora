package com.nep.yozora.common.core.context;

import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.util.StringUtils;

public final class TraceHeaders {
    private TraceHeaders() {
    }

    /**
     * 请求 ID 对应的 HTTP 请求头名称
     */
    public static final String REQUEST_ID = "X-Request-Id";

    /**
     * 日志 MDC 中存放请求 ID 的键名
     */
    public static final String MDC_KEY = "requestId";

    // 允许的请求 ID 格式：1 到 64 位字母、数字、点、下划线或连字符
    private static final Pattern SAFE_PATTERN = Pattern.compile("^[A-Za-z0-9._-]{1,64}$");

    /**
     * 规范化外部传入的请求 ID，仅在非空且符合安全格式时保留，否则自动生成新 ID
     *
     * @param raw 原始请求 ID
     * @return 合法的请求 ID 或新生成的 32 位无连字符 UUID
     */
    public static String normalizeOrGenerate(String raw) {
        if (StringUtils.hasText(raw)) {
            // 去除首尾空白并校验是否符合安全字符与长度规则
            String trimmed = raw.strip();
            if (SAFE_PATTERN.matcher(trimmed).matches()) {
                return trimmed;
            }
        }
        // 原始值为空或校验不通过时回退生成 32 位无连字符 UUID
        return UUID.randomUUID().toString().replace("-", "");
    }
}