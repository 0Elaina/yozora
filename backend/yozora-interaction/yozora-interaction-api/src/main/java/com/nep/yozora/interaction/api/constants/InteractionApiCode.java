package com.nep.yozora.interaction.api.constants;

import org.springframework.http.HttpStatus;

import com.nep.yozora.common.core.response.ApiCode;

/**
 * 互动服务领域错误码常量
 */
public final class InteractionApiCode {

    private InteractionApiCode() {
    }

    public static final ApiCode FAVORITE_ANIME_UNAVAILABLE = new ApiCode(
            HttpStatus.BAD_REQUEST, "FAVORITE_ANIME_UNAVAILABLE", "该番剧未上架或已下架，暂不可收藏");
}
