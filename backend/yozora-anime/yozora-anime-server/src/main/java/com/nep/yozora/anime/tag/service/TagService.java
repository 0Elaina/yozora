package com.nep.yozora.anime.tag.service;

import java.util.List;

import com.nep.yozora.anime.tag.model.dto.BatchCreateTagsRequest;
import com.nep.yozora.anime.tag.model.dto.BatchDeleteTagsRequest;
import com.nep.yozora.anime.tag.model.dto.BatchUpdateTagFeaturedRequest;
import com.nep.yozora.anime.tag.model.dto.BatchUpdateTagStatusRequest;
import com.nep.yozora.anime.tag.model.dto.SaveTagRequest;
import com.nep.yozora.anime.tag.model.dto.TagPageQuery;
import com.nep.yozora.anime.tag.model.dto.UpdateTagFeaturedRequest;
import com.nep.yozora.anime.tag.model.dto.UpdateTagStatusRequest;
import com.nep.yozora.anime.tag.model.vo.BatchCreateTagsVO;
import com.nep.yozora.anime.tag.model.vo.TagOptionVO;
import com.nep.yozora.anime.tag.model.vo.TagVO;
import com.nep.yozora.common.core.response.PageResult;

public interface TagService {

    /**
     * 查询 C 端公开启用标签列表
     *
     * @param featured 可选推荐标记筛选，为 null 时返回全部启用标签
     * @return 按推荐优先与排序权重升序排列的标签选项列表
     */
    List<TagOptionVO> listPublicTags(Boolean featured);

    /**
     * 管理端分页查询标签列表
     *
     * @param query 分页与筛选参数
     * @return 标签分页结果
     */
    PageResult<TagVO> pageTags(TagPageQuery query);

    /**
     * 管理端新增单个标签
     *
     * @param request 标签表单参数
     * @return 新建标签主键 ID 字符串
     */
    String createTag(SaveTagRequest request);

    /**
     * 管理端批量新增标签（大小写不敏感去重并跳过已存在项）
     *
     * @param request 批量新增参数
     * @return 新建数量与跳过名称摘要
     */
    BatchCreateTagsVO batchCreateTags(BatchCreateTagsRequest request);

    /**
     * 管理端编辑单个标签
     *
     * @param tagId   标签主键 ID
     * @param request 标签表单参数
     */
    void updateTag(Long tagId, SaveTagRequest request);

    /**
     * 管理端更新单个标签启用状态
     *
     * @param tagId   标签主键 ID
     * @param request 状态更新参数
     */
    void updateTagStatus(Long tagId, UpdateTagStatusRequest request);

    /**
     * 管理端批量更新标签启用状态
     *
     * @param request 批量状态更新参数
     */
    void batchUpdateTagStatus(BatchUpdateTagStatusRequest request);

    /**
     * 管理端更新单个标签推荐标记
     *
     * @param tagId   标签主键 ID
     * @param request 推荐标记参数
     */
    void updateTagFeatured(Long tagId, UpdateTagFeaturedRequest request);

    /**
     * 管理端批量更新标签推荐标记
     *
     * @param request 批量推荐标记参数
     */
    void batchUpdateTagFeatured(BatchUpdateTagFeaturedRequest request);

    /**
     * 管理端物理删除单个标签
     *
     * @param tagId 标签主键 ID
     */
    void deleteTag(Long tagId);

    /**
     * 管理端批量物理删除标签
     *
     * @param request 批量删除参数
     */
    void batchDeleteTags(BatchDeleteTagsRequest request);
}
