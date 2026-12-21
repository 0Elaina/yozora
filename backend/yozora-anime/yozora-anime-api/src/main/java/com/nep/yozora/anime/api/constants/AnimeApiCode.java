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

    public static final ApiCode CATEGORY_ALREADY_EXISTS = new ApiCode(
            HttpStatus.CONFLICT, "CATEGORY_ALREADY_EXISTS", "分类编码或名称已存在");

    public static final ApiCode CATEGORY_IN_USE = new ApiCode(
            HttpStatus.CONFLICT, "CATEGORY_IN_USE", "分类下存在关联番剧，无法删除");

    public static final ApiCode TAG_NOT_FOUND = new ApiCode(
            HttpStatus.NOT_FOUND, "TAG_NOT_FOUND", "标签不存在");

    public static final ApiCode TAG_NAME_ALREADY_EXISTS = new ApiCode(
            HttpStatus.CONFLICT, "TAG_NAME_ALREADY_EXISTS", "标签名称已存在");

    public static final ApiCode ANIME_NOT_FOUND = new ApiCode(
            HttpStatus.NOT_FOUND, "ANIME_NOT_FOUND", "番剧不存在");

    public static final ApiCode ANIME_FILE_INVALID = new ApiCode(
            HttpStatus.BAD_REQUEST, "ANIME_FILE_INVALID", "封面或头图文件不可用或无权使用");

    public static final ApiCode ANIME_COVER_REQUIRED = new ApiCode(
            HttpStatus.BAD_REQUEST, "ANIME_COVER_REQUIRED", "番剧上架前必须先设置封面图");

    public static final ApiCode ANIME_PUBLISH_STATUS_INVALID = new ApiCode(
            HttpStatus.BAD_REQUEST, "ANIME_PUBLISH_STATUS_INVALID", "目标上下架状态不合法");

    public static final ApiCode ANIME_DELETE_FORBIDDEN = new ApiCode(
            HttpStatus.CONFLICT, "ANIME_DELETE_FORBIDDEN", "已上架番剧不可直接删除，请先下架");

    public static final ApiCode EPISODE_NOT_FOUND = new ApiCode(
            HttpStatus.NOT_FOUND, "EPISODE_NOT_FOUND", "分集不存在");

    public static final ApiCode EPISODE_NUMBER_ALREADY_EXISTS = new ApiCode(
            HttpStatus.CONFLICT, "EPISODE_NUMBER_ALREADY_EXISTS", "同番剧同类型下分集编号已存在");

    public static final ApiCode EPISODE_PUBLISH_STATUS_INVALID = new ApiCode(
            HttpStatus.BAD_REQUEST, "EPISODE_PUBLISH_STATUS_INVALID", "目标上下架状态不合法");

    public static final ApiCode EPISODE_DELETE_FORBIDDEN = new ApiCode(
            HttpStatus.CONFLICT, "EPISODE_DELETE_FORBIDDEN", "已上架分集不可直接删除，请先下架");

    public static final ApiCode EPISODE_VIDEO_NOT_FOUND = new ApiCode(
            HttpStatus.NOT_FOUND, "EPISODE_VIDEO_NOT_FOUND", "分集视频不存在");

    public static final ApiCode EPISODE_VIDEO_NOT_READY = new ApiCode(
            HttpStatus.NOT_FOUND, "EPISODE_VIDEO_NOT_READY", "分集暂未就绪可播视频");

    public static final ApiCode EPISODE_VIDEO_TRANSCODING = new ApiCode(
            HttpStatus.CONFLICT, "EPISODE_VIDEO_TRANSCODING", "该分集已有视频正在转码中");

    public static final ApiCode EPISODE_VIDEO_STATUS_INVALID = new ApiCode(
            HttpStatus.CONFLICT, "EPISODE_VIDEO_STATUS_INVALID", "当前视频状态不允许此操作");

    public static final ApiCode EPISODE_VIDEO_FILE_INVALID = new ApiCode(
            HttpStatus.BAD_REQUEST, "EPISODE_VIDEO_FILE_INVALID", "视频源文件不存在或不可用");

    public static final ApiCode EPISODE_VIDEO_DELETE_FORBIDDEN = new ApiCode(
            HttpStatus.CONFLICT, "EPISODE_VIDEO_DELETE_FORBIDDEN", "当前生效或转码中的视频不可直接删除");

    public static final ApiCode EXTERNAL_SOURCE_UNAVAILABLE = new ApiCode(
            HttpStatus.SERVICE_UNAVAILABLE, "EXTERNAL_SOURCE_UNAVAILABLE", "外部番剧数据源暂不可用，请稍后重试");

    public static final ApiCode EXTERNAL_ANIME_NOT_FOUND = new ApiCode(
            HttpStatus.NOT_FOUND, "EXTERNAL_ANIME_NOT_FOUND", "外部数据源中未找到对应番剧");

    public static final ApiCode EXTERNAL_ANIME_ALREADY_IMPORTED = new ApiCode(
            HttpStatus.CONFLICT, "EXTERNAL_ANIME_ALREADY_IMPORTED", "该外部番剧已导入或已绑定其他番剧");

    public static final ApiCode EXTERNAL_MAPPING_NOT_FOUND = new ApiCode(
            HttpStatus.NOT_FOUND, "EXTERNAL_MAPPING_NOT_FOUND", "番剧尚未绑定该外部数据源");

    public static final ApiCode SYNC_CATEGORY_UNRESOLVED = new ApiCode(
            HttpStatus.BAD_REQUEST, "SYNC_CATEGORY_UNRESOLVED", "未能自动匹配到可用的番剧分类，请手动指定分类");

    public static final ApiCode SYNC_JOB_NOT_FOUND = new ApiCode(
            HttpStatus.NOT_FOUND, "SYNC_JOB_NOT_FOUND", "同步任务不存在");

    public static final ApiCode SYNC_JOB_ALREADY_RUNNING = new ApiCode(
            HttpStatus.CONFLICT, "SYNC_JOB_ALREADY_RUNNING", "已有同步任务正在执行，请稍后再试");
}
