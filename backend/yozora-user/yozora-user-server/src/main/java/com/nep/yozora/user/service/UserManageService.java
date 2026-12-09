package com.nep.yozora.user.service;

import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.user.model.dto.BatchUpdateUserStatusRequest;
import com.nep.yozora.user.model.dto.UpdateUserStatusRequest;
import com.nep.yozora.user.model.dto.UserPageQuery;
import com.nep.yozora.user.model.vo.UserDetailVO;
import com.nep.yozora.user.model.vo.UserListVO;

public interface UserManageService {
    /**
     * 分页查询普通用户列表
     *
     * @param query 用户分页查询参数
     * @return 用户列表分页结果
     */
    PageResult<UserListVO> pageUsers(UserPageQuery query);

    /**
     * 根据用户 ID 获取用户详情信息
     *
     * @param userId 用户 ID
     * @return 用户详情视图对象
     */
    UserDetailVO getUserDetail(Long userId);

    /**
     * 更新普通用户账号状态，封禁时同步吊销所有活跃会话
     *
     * @param userId  用户 ID
     * @param request 更新用户状态请求参数
     */
    void updateUserStatus(Long userId, UpdateUserStatusRequest request);

    /**
     * 批量更新普通用户账号状态，封禁时同步吊销活跃会话
     *
     * @param request 批量更新用户状态请求参数
     */
    void batchUpdateUserStatus(BatchUpdateUserStatusRequest request);
}
