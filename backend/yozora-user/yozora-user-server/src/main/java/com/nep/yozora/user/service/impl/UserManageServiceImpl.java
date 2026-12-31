package com.nep.yozora.user.service.impl;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.common.core.utils.SqlUtils;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.utils.PageUtils;
import com.nep.yozora.common.web.file.FileUrlResolver;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.api.model.enums.AccountStatus;
import com.nep.yozora.user.mapper.UserAccountMapper;
import com.nep.yozora.user.mapper.UserProfileMapper;
import com.nep.yozora.user.model.dto.BatchUpdateUserStatusRequest;
import com.nep.yozora.user.model.dto.UpdateUserStatusRequest;
import com.nep.yozora.user.model.dto.UserPageQuery;
import com.nep.yozora.user.model.entity.UserAccount;
import com.nep.yozora.user.model.entity.UserProfile;
import com.nep.yozora.user.model.vo.UserDetailVO;
import com.nep.yozora.user.model.vo.UserListVO;
import com.nep.yozora.user.oauth.mapper.UserOAuthIdentityMapper;
import com.nep.yozora.user.oauth.model.UserOAuthIdentity;
import com.nep.yozora.user.oauth.model.vo.OAuthIdentityVO;
import com.nep.yozora.user.service.AuthSessionService;
import com.nep.yozora.user.service.UserManageService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserManageServiceImpl implements UserManageService {
    private final UserAccountMapper userAccountMapper;
    private final UserProfileMapper userProfileMapper;
    private final UserOAuthIdentityMapper oauthIdentityMapper;
    private final AuthSessionService authSessionService;
    private final FileUrlResolver fileUrlResolver;

    /**
     * 分页查询普通用户列表
     *
     * @param query 用户分页查询参数
     * @return 用户列表分页结果
     */
    @Override
    public PageResult<UserListVO> pageUsers(UserPageQuery query) {
        // 构建查询条件，限定普通用户类型并按状态可选过滤
        LambdaQueryWrapper<UserAccount> wrapper = new LambdaQueryWrapper<UserAccount>()
                .eq(UserAccount::getAccountType, AccountType.USER)
                .eq(query.getStatus() != null, UserAccount::getStatus, query.getStatus());

        // 按关键字对用户名、昵称与邮箱进行模糊匹配
        if (StringUtils.hasText(query.getKeyword())) {
            String pattern = SqlUtils.toContainsLikePattern(query.getKeyword());
            wrapper.and(w -> w.apply(SqlUtils.likeSql("username"), pattern)
                    .or()
                    .apply(SqlUtils.likeSql("nickname"), pattern)
                    .or()
                    .apply(SqlUtils.likeSql("email"), pattern));
        }

        // 按创建时间与 ID 降序排列
        wrapper.orderByDesc(UserAccount::getCreatedAt)
                .orderByDesc(UserAccount::getId);

        // 执行分页查询并转换为列表视图对象
        return PageUtils.of(
                userAccountMapper.selectPage(PageUtils.toPage(query), wrapper),
                account -> UserListVO.of(account, fileUrlResolver.resolvePublicUrl(account.getAvatarObjectKey())));
    }

    /**
     * 根据用户 ID 获取用户详情信息
     *
     * @param userId 用户 ID
     * @return 用户详情视图对象
     */
    @Override
    public UserDetailVO getUserDetail(Long userId) {
        // 查询账号并校验是否为普通用户类型
        UserAccount account = userAccountMapper.selectById(userId);
        if (account == null || account.getAccountType() != AccountType.USER) {
            throw new BusinessException(UserApiCode.USER_NOT_FOUND);
        }

        // 查询用户资料，不存在时抛出异常
        UserProfile profile = userProfileMapper.selectById(userId);
        if (profile == null) {
            throw new BusinessException(UserApiCode.USER_NOT_FOUND);
        }

        List<OAuthIdentityVO> oauthIdentities = oauthIdentityMapper.selectList(
                new LambdaQueryWrapper<UserOAuthIdentity>()
                        .eq(UserOAuthIdentity::getUserId, userId)
                        .orderByAsc(UserOAuthIdentity::getCreatedAt))
                .stream()
                .map(OAuthIdentityVO::of)
                .toList();

        // 组装账号、资料与第三方绑定信息并转换为详情视图对象返回
        return UserDetailVO.of(
                account,
                profile,
                fileUrlResolver.resolvePublicUrl(account.getAvatarObjectKey()),
                oauthIdentities);
    }

    /**
     * 更新普通用户账号状态，封禁时同步吊销所有活跃会话
     *
     * @param userId  用户 ID
     * @param request 更新用户状态请求参数
     */
    @Override
    @Transactional
    public void updateUserStatus(Long userId, UpdateUserStatusRequest request) {
        // 校验目标状态是否适用于普通用户
        AccountStatus targetStatus = request.status();
        if (!targetStatus.isUserStatus()) {
            throw new BusinessException(ApiCode.BAD_REQUEST, "普通用户仅支持正常或封禁");
        }

        // 查询账号并校验是否为普通用户类型
        UserAccount account = userAccountMapper.selectById(userId);
        if (account == null || AccountType.USER != account.getAccountType()) {
            throw new BusinessException(UserApiCode.USER_NOT_FOUND);
        }

        // 目标状态与当前状态一致时直接返回
        if (account.getStatus() == targetStatus) {
            log.debug("用户状态未发生变化，跳过更新: userId={}, status={}", userId, targetStatus);
            return;
        }

        // 更新账号状态与更新时间
        userAccountMapper.update(null, new LambdaUpdateWrapper<UserAccount>()
                .eq(UserAccount::getId, userId)
                .eq(UserAccount::getAccountType, AccountType.USER)
                .set(UserAccount::getStatus, targetStatus)
                .set(UserAccount::getUpdatedAt, TimeUtils.utcNow()));

        // 封禁用户时吊销其所有活跃会话
        if (targetStatus == AccountStatus.BANNED) {
            authSessionService.revokeAllActiveSessions(userId, AccountType.USER);
        }

        log.info("管理端更新用户状态成功: operatorId={}, userId={}, oldStatus={}, newStatus={}",
                AuthContext.currentAccountId(), userId, account.getStatus(), targetStatus);
    }

    /**
     * 批量更新普通用户账号状态，封禁时同步吊销活跃会话
     *
     * @param request 批量更新用户状态请求参数
     */
    @Override
    @Transactional
    public void batchUpdateUserStatus(BatchUpdateUserStatusRequest request) {
        // 校验目标状态是否适用于普通用户
        AccountStatus targetStatus = request.status();
        if (!targetStatus.isUserStatus()) {
            throw new BusinessException(ApiCode.BAD_REQUEST, "普通用户仅支持正常或封禁");
        }

        // 对目标用户 ID 列表去重
        List<Long> distinctIds = request.userIds().stream().distinct().toList();

        // 批量更新状态发生变更的普通用户账号
        int updated = userAccountMapper.update(null, new LambdaUpdateWrapper<UserAccount>()
                .in(UserAccount::getId, distinctIds)
                .eq(UserAccount::getAccountType, AccountType.USER)
                .ne(UserAccount::getStatus, targetStatus)
                .set(UserAccount::getStatus, targetStatus)
                .set(UserAccount::getUpdatedAt, TimeUtils.utcNow()));

        // 目标状态为封禁时批量吊销所有活跃会话
        if (targetStatus == AccountStatus.BANNED) {
            authSessionService.revokeAllActiveSessions(distinctIds, AccountType.USER);
        }

        // 记录管理端批量更新用户状态的操作日志
        log.info("管理端批量更新用户状态完成: operatorId={}, requestedCount={}, updatedCount={}, targetStatus={}",
                AuthContext.currentAccountId(), distinctIds.size(), updated, targetStatus);
    }

}
