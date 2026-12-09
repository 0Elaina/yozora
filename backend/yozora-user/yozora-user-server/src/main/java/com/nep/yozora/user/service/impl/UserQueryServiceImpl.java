package com.nep.yozora.user.service.impl;

import java.util.List;

import org.springframework.stereotype.Service;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.web.file.FileUrlResolver;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.api.model.dto.UserSummaryDTO;
import com.nep.yozora.user.mapper.UserAccountMapper;
import com.nep.yozora.user.model.entity.UserAccount;
import com.nep.yozora.user.service.UserQueryService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UserQueryServiceImpl implements UserQueryService {
    private final UserAccountMapper userAccountMapper;
    private final FileUrlResolver fileUrlResolver;

    /**
     * 批量查询内部用户摘要信息
     *
     * @param userIds 用户 ID 列表
     * @return 用户摘要信息列表
     */
    @Override
    public List<UserSummaryDTO> batchGetInternalUsers(List<Long> userIds) {
        // 入参为空时直接返回空列表
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }

        // 去重后批量查询用户并转换为摘要 DTO
        List<Long> distinctIds = userIds.stream().distinct().toList();
        List<UserAccount> accounts = userAccountMapper.selectByIds(distinctIds);
        return accounts.stream()
                .map(account -> account.toSummaryDTO(fileUrlResolver.resolvePublicUrl(account.getAvatarObjectKey())))
                .toList();
    }

    /**
     * 根据用户 ID 查询内部用户摘要信息
     *
     * @param userId 用户 ID
     * @return 用户摘要信息
     */
    @Override
    public UserSummaryDTO getInternalUser(Long userId) {
        // 查询用户账号，不存在时抛出异常
        UserAccount account = userAccountMapper.selectById(userId);
        if (account == null) {
            throw new BusinessException(UserApiCode.USER_NOT_FOUND);
        }

        // 转换为摘要 DTO 返回
        return account.toSummaryDTO(fileUrlResolver.resolvePublicUrl(account.getAvatarObjectKey()));
    }

}