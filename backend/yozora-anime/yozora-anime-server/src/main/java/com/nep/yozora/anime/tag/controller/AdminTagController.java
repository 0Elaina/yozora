package com.nep.yozora.anime.tag.controller;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.anime.tag.model.dto.BatchCreateTagsRequest;
import com.nep.yozora.anime.tag.model.dto.BatchDeleteTagsRequest;
import com.nep.yozora.anime.tag.model.dto.BatchUpdateTagFeaturedRequest;
import com.nep.yozora.anime.tag.model.dto.BatchUpdateTagStatusRequest;
import com.nep.yozora.anime.tag.model.dto.SaveTagRequest;
import com.nep.yozora.anime.tag.model.dto.TagPageQuery;
import com.nep.yozora.anime.tag.model.dto.UpdateTagFeaturedRequest;
import com.nep.yozora.anime.tag.model.dto.UpdateTagStatusRequest;
import com.nep.yozora.anime.tag.model.vo.BatchCreateTagsVO;
import com.nep.yozora.anime.tag.model.vo.TagVO;
import com.nep.yozora.anime.tag.service.TagService;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.response.PageResult;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * 管理端标签管理控制器
 */
@Tag(name = "标签管理接口")
@Validated
@RestController
@RequestMapping("/api/v1/admin/tags")
@RequiredArgsConstructor
public class AdminTagController {

    private final TagService tagService;

    @Operation(summary = "分页查询标签列表")
    @GetMapping
    public ApiResponse<PageResult<TagVO>> pageTags(
            @Valid @ParameterObject @ModelAttribute TagPageQuery query) {
        AuthContext.requireAdmin();
        return ApiResponse.success(tagService.pageTags(query));
    }

    @Operation(summary = "新增单个标签")
    @PostMapping
    public ApiResponse<String> createTag(@Valid @RequestBody SaveTagRequest request) {
        AuthContext.requireAdmin();
        return ApiResponse.success(tagService.createTag(request));
    }

    @Operation(summary = "批量新增标签")
    @PostMapping("/batch")
    public ApiResponse<BatchCreateTagsVO> batchCreateTags(
            @Valid @RequestBody BatchCreateTagsRequest request) {
        AuthContext.requireAdmin();
        return ApiResponse.success(tagService.batchCreateTags(request));
    }

    @Operation(summary = "编辑标签")
    @PutMapping("/{tagId}")
    public ApiResponse<Void> updateTag(
            @PathVariable @Positive(message = "标签 ID 必须大于 0") Long tagId,
            @Valid @RequestBody SaveTagRequest request) {
        AuthContext.requireAdmin();
        tagService.updateTag(tagId, request);
        return ApiResponse.success();
    }

    @Operation(summary = "更新单个标签状态")
    @PutMapping("/{tagId}/status")
    public ApiResponse<Void> updateTagStatus(
            @PathVariable @Positive(message = "标签 ID 必须大于 0") Long tagId,
            @Valid @RequestBody UpdateTagStatusRequest request) {
        AuthContext.requireAdmin();
        tagService.updateTagStatus(tagId, request);
        return ApiResponse.success();
    }

    @Operation(summary = "批量更新标签状态")
    @PutMapping("/batch-status")
    public ApiResponse<Void> batchUpdateTagStatus(
            @Valid @RequestBody BatchUpdateTagStatusRequest request) {
        AuthContext.requireAdmin();
        tagService.batchUpdateTagStatus(request);
        return ApiResponse.success();
    }

    @Operation(summary = "更新单个标签推荐标记")
    @PutMapping("/{tagId}/featured")
    public ApiResponse<Void> updateTagFeatured(
            @PathVariable @Positive(message = "标签 ID 必须大于 0") Long tagId,
            @Valid @RequestBody UpdateTagFeaturedRequest request) {
        AuthContext.requireAdmin();
        tagService.updateTagFeatured(tagId, request);
        return ApiResponse.success();
    }

    @Operation(summary = "批量更新标签推荐标记")
    @PutMapping("/batch-featured")
    public ApiResponse<Void> batchUpdateTagFeatured(
            @Valid @RequestBody BatchUpdateTagFeaturedRequest request) {
        AuthContext.requireAdmin();
        tagService.batchUpdateTagFeatured(request);
        return ApiResponse.success();
    }

    @Operation(summary = "删除单个标签")
    @DeleteMapping("/{tagId}")
    public ApiResponse<Void> deleteTag(
            @PathVariable @Positive(message = "标签 ID 必须大于 0") Long tagId) {
        AuthContext.requireAdmin();
        tagService.deleteTag(tagId);
        return ApiResponse.success();
    }

    @Operation(summary = "批量删除标签")
    @PostMapping("/batch-delete")
    public ApiResponse<Void> batchDeleteTags(
            @Valid @RequestBody BatchDeleteTagsRequest request) {
        AuthContext.requireAdmin();
        tagService.batchDeleteTags(request);
        return ApiResponse.success();
    }
}
