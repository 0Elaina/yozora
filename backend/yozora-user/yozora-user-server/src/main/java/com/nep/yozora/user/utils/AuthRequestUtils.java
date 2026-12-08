package com.nep.yozora.user.utils;

import org.springframework.http.HttpHeaders;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.context.AuthHeaders;
import com.nep.yozora.user.model.ClientMetadata;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 认证请求上下文提取工具类
 */
public final class AuthRequestUtils {

    private AuthRequestUtils() {
    }

    /**
     * 从 HTTP 请求中提取客户端 IP 与 User-Agent 元数据
     *
     * @param request HTTP 请求对象
     * @return 规范化后的客户端元数据
     */
    public static ClientMetadata extractClient(HttpServletRequest request) {
        return new ClientMetadata(request.getRemoteAddr(), request.getHeader(HttpHeaders.USER_AGENT));
    }

    /**
     * 从网关透传请求头中解析当前会话 ID
     *
     * @param request HTTP 请求对象
     * @return 正整数会话 ID，缺失或非法时返回 null
     */
    public static Long parseCurrentSessionId(HttpServletRequest request) {
        String raw = request.getHeader(AuthHeaders.SESSION_ID);
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        try {
            long id = Long.parseLong(raw.strip());
            return id > 0 ? id : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
