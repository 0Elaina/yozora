package com.nep.yozora.user.controller;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.user.model.dto.BatchUpdateUserStatusRequest;
import com.nep.yozora.user.model.dto.UpdateUserStatusRequest;
import com.nep.yozora.user.model.dto.UserPageQuery;
import com.nep.yozora.user.model.vo.UserDetailVO;
import com.nep.yozora.user.model.vo.UserListVO;
import com.nep.yozora.user.model.vo.UserStatsVO;
import com.nep.yozora.user.service.UserManageService;
import com.nep.yozora.user.service.UserStatsService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * 管理端普通用户管理控制器
 */
@Tag(name = "用户管理接口")
@Validated
@RestController
@RequestMapping("/api/v1/admin/users")
@RequiredArgsConstructor
public class AdminUserController {
    private final UserManageService userManageService;
    private final UserStatsService userStatsService;

    /**
     * 查询普通用户概览统计与近 N 天注册趋势
     *
     * @param days 趋势统计天数，默认 7，范围 1~30
     * @return 普通用户概览统计响应
     */
    @Operation(summary = "查询普通用户概览统计")
    @GetMapping("/stats")
    public ApiResponse<UserStatsVO> getUserStats(
            @RequestParam(defaultValue = "7") @Min(value = 1, message = "统计天数至少为 1") @Max(value = 30, message = "统计天数最多为 30") int days) {
        AuthContext.requireAdmin();
        return ApiResponse.success(userStatsService.getUserStats(days));
    }

    /**
     * 分页查询普通用户列表
     *
     * @param query 分页与筛选参数
     * @return 普通用户分页列表响应
     */
    @Operation(summary = "分页查询普通用户列表")
    @GetMapping
    public ApiResponse<PageResult<UserListVO>> pageUsers(@Valid @ParameterObject @ModelAttribute UserPageQuery query) {
        AuthContext.requireAdmin();
        return ApiResponse.success(userManageService.pageUsers(query));
    }

    /**
     * 查询指定普通用户详情
     *
     * @param userId 用户主键 ID
     * @return 普通用户详情视图响应
     */
    @Operation(summary = "查询普通用户详情")
    @GetMapping("/{userId}")
    public ApiResponse<UserDetailVO> getUserDetail(@PathVariable @Positive(message = "用户 ID 必须大于 0") Long userId) {
        AuthContext.requireAdmin();
        return ApiResponse.success(userManageService.getUserDetail(userId));
    }

    /**
     * 更新单个普通用户状态（封禁或解封）
     *
     * @param userId  用户主键 ID
     * @param request 状态更新请求参数
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "更新普通用户状态")
    @PutMapping("/{userId}/status")
    public ApiResponse<Void> updateUserStatus(
            @PathVariable @Positive(message = "用户 ID 必须大于 0") Long userId,
            @Valid @RequestBody UpdateUserStatusRequest request) {
        AuthContext.requireAdmin();
        userManageService.updateUserStatus(userId, request);
        return ApiResponse.success();
    }

    /**
     * 批量更新普通用户状态（批量封禁或解封）
     *
     * @param request 批量状态更新请求参数
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "批量更新普通用户状态")
    @PutMapping("/batch-status")
    public ApiResponse<Void> batchUpdateUserStatus(@Valid @RequestBody BatchUpdateUserStatusRequest request) {
        AuthContext.requireAdmin();
        userManageService.batchUpdateUserStatus(request);
        return ApiResponse.success();
    }
}
