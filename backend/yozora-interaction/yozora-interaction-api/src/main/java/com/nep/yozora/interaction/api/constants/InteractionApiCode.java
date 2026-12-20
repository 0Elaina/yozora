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

    public static final ApiCode WATCH_EPISODE_UNAVAILABLE = new ApiCode(
            HttpStatus.BAD_REQUEST, "WATCH_EPISODE_UNAVAILABLE", "该分集暂不可播或已下架");

    public static final ApiCode DANMAKU_EPISODE_UNAVAILABLE = new ApiCode(
            HttpStatus.BAD_REQUEST, "DANMAKU_EPISODE_UNAVAILABLE", "该分集暂不可播或已下架，暂不可发送弹幕");

    public static final ApiCode DANMAKU_NOT_FOUND = new ApiCode(
            HttpStatus.NOT_FOUND, "DANMAKU_NOT_FOUND", "弹幕不存在");

    public static final ApiCode REVIEW_ANIME_UNAVAILABLE = new ApiCode(
            HttpStatus.BAD_REQUEST, "REVIEW_ANIME_UNAVAILABLE", "该番剧未上架或已下架，暂不可发表或修改评价");

    public static final ApiCode REVIEW_NOT_FOUND = new ApiCode(
            HttpStatus.NOT_FOUND, "REVIEW_NOT_FOUND", "评价不存在");

    public static final ApiCode REVIEW_BLOCKED_RESTRICTED = new ApiCode(
            HttpStatus.FORBIDDEN, "REVIEW_BLOCKED_RESTRICTED", "该番剧评价已被管理员屏蔽，暂不可修改或删除");

    public static final ApiCode REVIEW_LIKE_UNAVAILABLE = new ApiCode(
            HttpStatus.BAD_REQUEST, "REVIEW_LIKE_UNAVAILABLE", "该评价暂不可点赞");

    public static final ApiCode COMMENT_TARGET_UNAVAILABLE = new ApiCode(
            HttpStatus.BAD_REQUEST, "COMMENT_TARGET_UNAVAILABLE", "该番剧或分集未上架或已下架，暂不可发表评论");

    public static final ApiCode COMMENT_NOT_FOUND = new ApiCode(
            HttpStatus.NOT_FOUND, "COMMENT_NOT_FOUND", "评论不存在");

    public static final ApiCode COMMENT_BLOCKED_RESTRICTED = new ApiCode(
            HttpStatus.FORBIDDEN, "COMMENT_BLOCKED_RESTRICTED", "该评论已被管理员屏蔽，暂不可删除");

    public static final ApiCode COMMENT_LIKE_UNAVAILABLE = new ApiCode(
            HttpStatus.BAD_REQUEST, "COMMENT_LIKE_UNAVAILABLE", "该评论暂不可点赞");
}
