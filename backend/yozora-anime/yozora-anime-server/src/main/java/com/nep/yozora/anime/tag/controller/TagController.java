package com.nep.yozora.anime.tag.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.anime.tag.model.vo.TagOptionVO;
import com.nep.yozora.anime.tag.service.TagService;
import com.nep.yozora.common.core.response.ApiResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * C 端标签公开查询控制器
 */
@Tag(name = "标签公开接口")
@RestController
@RequestMapping("/api/v1/tags")
@RequiredArgsConstructor
public class TagController {

    private final TagService tagService;

    @Operation(summary = "查询启用标签列表")
    @GetMapping
    public ApiResponse<List<TagOptionVO>> listPublicTags(
            @RequestParam(required = false) Boolean featured) {
        return ApiResponse.success(tagService.listPublicTags(featured));
    }
}
