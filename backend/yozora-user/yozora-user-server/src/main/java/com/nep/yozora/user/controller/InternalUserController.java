package com.nep.yozora.user.controller;

import java.util.List;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.user.api.model.dto.UserBatchQueryRequest;
import com.nep.yozora.user.api.model.dto.UserSummaryDTO;
import com.nep.yozora.user.service.UserQueryService;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

@Hidden
@Validated
@RestController
@RequestMapping("/internal/v1/users")
@RequiredArgsConstructor
public class InternalUserController {
    private final UserQueryService userQueryService;

    /**
     * 根据用户 ID 查询单个用户摘要信息
     *
     * @param userId 用户 ID
     * @return 用户摘要信息响应
     */
    @GetMapping("/{userId}")
    public ApiResponse<UserSummaryDTO> getUser(@PathVariable @Positive(message = "用户 ID 必须大于 0") Long userId) {
        // 查询单个内部用户摘要并封装返回
        return ApiResponse.success(userQueryService.getInternalUser(userId));
    }

    /**
     * 批量查询用户摘要信息
     *
     * @param request 批量查询请求参数
     * @return 用户摘要信息列表响应
     */
    @PostMapping("/batch-query")
    public ApiResponse<List<UserSummaryDTO>> batchGetUsers(@Valid @RequestBody UserBatchQueryRequest request) {
        // 根据用户 ID 列表批量查询内部用户摘要并封装返回
        return ApiResponse.success(userQueryService.batchGetInternalUsers(request.userIds()));
    }
}