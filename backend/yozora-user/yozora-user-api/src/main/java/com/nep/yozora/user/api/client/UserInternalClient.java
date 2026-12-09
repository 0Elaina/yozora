package com.nep.yozora.user.api.client;

import java.util.List;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.user.api.model.dto.UserBatchQueryRequest;
import com.nep.yozora.user.api.model.dto.UserSummaryDTO;

import jakarta.validation.Valid;

@FeignClient(name = "yozora-user", contextId = "userInternalClient", path = "/internal/v1/users")
public interface UserInternalClient {

    /**
     * 根据用户 ID 查询单个用户摘要信息
     *
     * @param userId 用户 ID
     * @return 用户摘要响应
     */
    @GetMapping("/{userId}")
    ApiResponse<UserSummaryDTO> getUser(@PathVariable Long userId);

    /**
     * 批量查询用户摘要信息
     *
     * @param request 批量查询请求参数
     * @return 用户摘要列表响应
     */
    @PostMapping("/batch-query")
    ApiResponse<List<UserSummaryDTO>> batchGetUsers(@Valid @RequestBody UserBatchQueryRequest request);
}