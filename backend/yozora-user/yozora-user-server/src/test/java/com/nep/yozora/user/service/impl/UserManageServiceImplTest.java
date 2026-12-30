package com.nep.yozora.user.service.impl;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.web.file.FileUrlResolver;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.api.model.enums.AccountStatus;
import com.nep.yozora.user.mapper.UserAccountMapper;
import com.nep.yozora.user.mapper.UserProfileMapper;
import com.nep.yozora.user.model.dto.BatchUpdateUserStatusRequest;
import com.nep.yozora.user.model.dto.UpdateUserStatusRequest;
import com.nep.yozora.user.model.entity.UserAccount;
import com.nep.yozora.user.oauth.mapper.UserOAuthIdentityMapper;
import com.nep.yozora.user.service.AuthSessionService;

@ExtendWith(MockitoExtension.class)
class UserManageServiceImplTest {

    @Mock
    private UserAccountMapper userAccountMapper;
    @Mock
    private UserProfileMapper userProfileMapper;
    @Mock
    private UserOAuthIdentityMapper oauthIdentityMapper;
    @Mock
    private AuthSessionService authSessionService;
    @Mock
    private FileUrlResolver fileUrlResolver;

    private UserManageServiceImpl userManageService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), UserAccount.class);
    }

    @BeforeEach
    void setUp() {
        userManageService = new UserManageServiceImpl(
                userAccountMapper, userProfileMapper, oauthIdentityMapper, authSessionService, fileUrlResolver);
    }

    @Test
    void updateUserStatusRevokesSessionsWhenBanningActiveUser() {
        UserAccount activeUser = new UserAccount();
        activeUser.setId(1001L);
        activeUser.setAccountType(AccountType.USER);
        activeUser.setStatus(AccountStatus.ACTIVE);
        when(userAccountMapper.selectById(1001L)).thenReturn(activeUser);

        userManageService.updateUserStatus(1001L, new UpdateUserStatusRequest(AccountStatus.BANNED));

        verify(userAccountMapper).update(eq(null), any());
        verify(authSessionService).revokeAllActiveSessions(1001L, AccountType.USER);
    }

    @Test
    void updateUserStatusRejectsDisabledTargetOrAdminAccount() {
        assertThatThrownBy(() -> userManageService.updateUserStatus(
                1001L, new UpdateUserStatusRequest(AccountStatus.DISABLED)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(ApiCode.BAD_REQUEST);

        UserAccount adminAccount = new UserAccount();
        adminAccount.setId(1L);
        adminAccount.setAccountType(AccountType.ADMIN);
        adminAccount.setStatus(AccountStatus.ACTIVE);
        when(userAccountMapper.selectById(1L)).thenReturn(adminAccount);

        assertThatThrownBy(() -> userManageService.updateUserStatus(
                1L, new UpdateUserStatusRequest(AccountStatus.BANNED)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.USER_NOT_FOUND);
        verify(authSessionService, never()).revokeAllActiveSessions(any(Long.class), any());
    }

    @Test
    void batchUpdateUserStatusDeduplicatesIdsAndRevokesSessionsOnBan() {
        when(userAccountMapper.update(eq(null), any())).thenReturn(2);

        userManageService.batchUpdateUserStatus(
                new BatchUpdateUserStatusRequest(List.of(1001L, 1002L, 1001L), AccountStatus.BANNED));

        verify(authSessionService).revokeAllActiveSessions(List.of(1001L, 1002L), AccountType.USER);
    }
}
