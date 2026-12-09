package com.nep.yozora.anime.api.constants;

import org.springframework.http.HttpStatus;

import com.nep.yozora.common.core.response.ApiCode;

/**
 * 番剧服务领域错误码常量
 */
public final class AnimeApiCode {

    private AnimeApiCode() {
    }

    public static final ApiCode CATEGORY_NOT_FOUND = new ApiCode(
            HttpStatus.NOT_FOUND, "CATEGORY_NOT_FOUND", "分类不存在");

    public static final ApiCode CATEGORY_CODE_ALREADY_EXISTS = new ApiCode(
            HttpStatus.CONFLICT, "CATEGORY_CODE_ALREADY_EXISTS", "分类编码已存在");

    public static final ApiCode CATEGORY_NAME_ALREADY_EXISTS = new ApiCode(
            HttpStatus.CONFLICT, "CATEGORY_NAME_ALREADY_EXISTS", "分类名称已存在");

    public static final ApiCode TAG_NOT_FOUND = new ApiCode(
            HttpStatus.NOT_FOUND, "TAG_NOT_FOUND", "标签不存在");

    public static final ApiCode TAG_NAME_ALREADY_EXISTS = new ApiCode(
            HttpStatus.CONFLICT, "TAG_NAME_ALREADY_EXISTS", "标签名称已存在");
}
