package com.nep.yozora.user.service.impl;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.function.Consumer;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.web.file.FileUrlResolver;
import com.nep.yozora.file.api.helper.FileAssetHelper;
import com.nep.yozora.file.api.helper.FileCleanupOutboxHelper;
import com.nep.yozora.file.api.model.dto.FileObjectDTO;
import com.nep.yozora.file.api.model.enums.FileCategory;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.api.model.enums.AccountStatus;
import com.nep.yozora.user.mail.EmailCodeService;
import com.nep.yozora.user.mapper.UserAccountMapper;
import com.nep.yozora.user.mapper.UserProfileMapper;
import com.nep.yozora.user.model.dto.SendBindEmailCodeRequest;
import com.nep.yozora.user.model.dto.UpdateAvatarRequest;
import com.nep.yozora.user.model.dto.UpdateEmailRequest;
import com.nep.yozora.user.model.entity.UserAccount;
import com.nep.yozora.user.model.enums.EmailCodePurpose;
import com.nep.yozora.user.security.AccountReauthHelper;
import com.nep.yozora.user.security.LoginGuardService;
import com.nep.yozora.user.service.AuthSessionService;

@ExtendWith(MockitoExtension.class)
class UserProfileServiceImplTest {

    @Mock
    private UserAccountMapper userAccountMapper;
    @Mock
    private UserProfileMapper userProfileMapper;
    @Mock
    private FileAssetHelper fileAssetHelper;
    @Mock
    private FileCleanupOutboxHelper fileCleanupOutboxHelper;
    @Mock
    private FileUrlResolver fileUrlResolver;
    @Mock
    private EmailCodeService emailCodeService;
    @Mock
    private AuthSessionService authSessionService;
    @Mock
    private LoginGuardService loginGuardService;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private TransactionTemplate transactionTemplate;

    private UserProfileServiceImpl service;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), UserAccount.class);
    }

    @BeforeEach
    void setUp() {
        AccountReauthHelper accountReauthHelper =
                new AccountReauthHelper(loginGuardService, passwordEncoder, emailCodeService);
        service = new UserProfileServiceImpl(
                userAccountMapper,
                userProfileMapper,
                fileAssetHelper,
                fileCleanupOutboxHelper,
                fileUrlResolver,
                emailCodeService,
                authSessionService,
                accountReauthHelper,
                transactionTemplate);
    }

    @Test
    void updateAvatarLocksAccountAndPublishesOldAvatarCleanupInTransaction() {
        UserAccount active = buildUser(10L, AccountStatus.ACTIVE, 100L, "images/old.png");
        when(userAccountMapper.selectById(10L)).thenReturn(active);
        when(fileAssetHelper.claimPublicAsset(200L, FileCategory.IMAGE, 10L, AccountType.USER, UserApiCode.AVATAR_FILE_INVALID))
                .thenReturn(FileObjectDTO.builder().id(200L).objectKey("images/new.png").build());
        when(userAccountMapper.selectByIdForUpdate(10L)).thenReturn(active);
        stubExecuteWithRollbackCompensation();

        service.updateAvatar(10L, new UpdateAvatarRequest(200L));

        verify(userAccountMapper).update(eq(null), any());
        verify(fileCleanupOutboxHelper).publishFileIdInTransaction(100L);
        verify(fileCleanupOutboxHelper).executeWithoutResultWithRollbackCompensation(
                eq(transactionTemplate), eq(List.of(200L)), eq("userId=10"), any());
    }

    @Test
    void updateAvatarDelegatesRollbackCompensationWhenAccountBannedConcurrently() {
        UserAccount active = buildUser(10L, AccountStatus.ACTIVE, 100L, "images/old.png");
        UserAccount banned = buildUser(10L, AccountStatus.BANNED, 100L, "images/old.png");
        when(userAccountMapper.selectById(10L)).thenReturn(active);
        when(fileAssetHelper.claimPublicAsset(200L, FileCategory.IMAGE, 10L, AccountType.USER, UserApiCode.AVATAR_FILE_INVALID))
                .thenReturn(FileObjectDTO.builder().id(200L).objectKey("images/new.png").build());
        when(userAccountMapper.selectByIdForUpdate(10L)).thenReturn(banned);
        stubExecuteWithRollbackCompensation();

        assertThatThrownBy(() -> service.updateAvatar(10L, new UpdateAvatarRequest(200L)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.ACCOUNT_BANNED);

        verify(userAccountMapper, never()).update(eq(null), any());
        verify(fileCleanupOutboxHelper).executeWithoutResultWithRollbackCompensation(
                eq(transactionTemplate), eq(List.of(200L)), eq("userId=10"), any());
    }

    @Test
    void removeAvatarLocksAccountAndPublishesOldAvatarCleanupInTransaction() {
        UserAccount active = buildUser(10L, AccountStatus.ACTIVE, 100L, "images/old.png");
        when(userAccountMapper.selectByIdForUpdate(10L)).thenReturn(active);
        stubExecuteWithoutResult();

        service.removeAvatar(10L);

        verify(userAccountMapper).update(eq(null), any());
        verify(fileCleanupOutboxHelper).publishFileIdInTransaction(100L);
    }

    @Test
    void sendBindEmailCodeRejectsRevokedSessionSameOrOccupiedEmail() {
        doThrow(new BusinessException(ApiCode.UNAUTHORIZED))
                .when(authSessionService).requireActiveAccessSession(99L, 10L, AccountType.USER);

        assertThatThrownBy(() -> service.sendBindEmailCode(10L, 99L, new SendBindEmailCodeRequest("new@example.com")))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(ApiCode.UNAUTHORIZED);

        UserAccount active = buildUser(10L, AccountStatus.ACTIVE, null, null);
        active.setEmail("old@example.com");
        when(userAccountMapper.selectById(10L)).thenReturn(active);

        assertThatThrownBy(() -> service.sendBindEmailCode(10L, 100L, new SendBindEmailCodeRequest("Old@Example.com")))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.EMAIL_UNCHANGED);

        when(userAccountMapper.selectCount(any())).thenReturn(1L);
        assertThatThrownBy(() -> service.sendBindEmailCode(10L, 100L, new SendBindEmailCodeRequest("taken@example.com")))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.EMAIL_ALREADY_EXISTS);
        verify(emailCodeService, never()).sendCode(any(), any(), any());
    }

    @Test
    void updateEmailRequiresCurrentPasswordForPasswordedAccountAndVerifiesBoundCode() {
        UserAccount active = buildUser(10L, AccountStatus.ACTIVE, null, null);
        active.setEmail("old@example.com");
        active.setPasswordHash("encoded-pw");
        when(userAccountMapper.selectById(10L)).thenReturn(active);
        when(userAccountMapper.selectCount(any())).thenReturn(0L);

        // 缺少或错误当前密码时在核销验证码前直接拦截并记录失败次数
        assertThatThrownBy(() -> service.updateEmail(
                10L, 100L, new UpdateEmailRequest("new@example.com", "123456", "", null)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.INVALID_CURRENT_PASSWORD);
        verify(loginGuardService).recordPasswordVerifyFailure(AccountType.USER, 10L);
        verify(emailCodeService, never()).verifyAndConsume(any(), any(), any(), any());

        when(passwordEncoder.matches("Secret@123", "encoded-pw")).thenReturn(true);
        when(userAccountMapper.selectByIdForUpdate(10L)).thenReturn(active);
        when(userAccountMapper.update(eq(null), any())).thenReturn(1);
        stubExecuteWithoutResult();

        service.updateEmail(10L, 100L, new UpdateEmailRequest("New@Example.com", "123456", "Secret@123", null));

        verify(loginGuardService).clearPasswordVerifyFailures(AccountType.USER, 10L);
        verify(authSessionService, times(3)).requireActiveAccessSession(100L, 10L, AccountType.USER);
        verify(emailCodeService).verifyAndConsume("new@example.com", EmailCodePurpose.BIND_EMAIL, "123456", 10L);
        verify(userAccountMapper).update(eq(null), any());
    }

    @Test
    void updateEmailRequiresCurrentEmailVerificationForPasswordlessAccount() {
        UserAccount passwordless = buildUser(11L, AccountStatus.ACTIVE, null, null);
        passwordless.setEmail("old@gmail.com");
        passwordless.setPasswordHash(null);
        when(userAccountMapper.selectById(11L)).thenReturn(passwordless);
        when(userAccountMapper.selectCount(any())).thenReturn(0L);
        when(userAccountMapper.selectByIdForUpdate(11L)).thenReturn(passwordless);
        when(userAccountMapper.update(eq(null), any())).thenReturn(1);
        stubExecuteWithoutResult();

        service.sendSecurityVerificationCode(11L, 101L);
        verify(emailCodeService).sendCode("old@gmail.com", EmailCodePurpose.VERIFY_IDENTITY, 11L);

        service.updateEmail(11L, 101L, new UpdateEmailRequest("new@example.com", "654321", null, "111222"));

        verify(passwordEncoder, never()).matches(any(), any());
        verify(emailCodeService).verifyAndConsumePair(
                "old@gmail.com",
                EmailCodePurpose.VERIFY_IDENTITY,
                "111222",
                "当前邮箱安全验证码错误或已过期",
                "new@example.com",
                EmailCodePurpose.BIND_EMAIL,
                "654321",
                "新邮箱验证码错误或已过期",
                11L);
        verify(userAccountMapper).update(eq(null), any());
    }

    private void stubExecuteWithoutResult() {
        doAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            Consumer<TransactionStatus> action = invocation.getArgument(0);
            action.accept(null);
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());
    }

    private void stubExecuteWithRollbackCompensation() {
        doAnswer(invocation -> {
            Runnable action = invocation.getArgument(3);
            action.run();
            return null;
        }).when(fileCleanupOutboxHelper).executeWithoutResultWithRollbackCompensation(any(), any(), any(), any());
    }

    private static UserAccount buildUser(Long id, AccountStatus status, Long avatarFileId, String avatarObjectKey) {
        UserAccount account = new UserAccount();
        account.setId(id);
        account.setAccountType(AccountType.USER);
        account.setStatus(status);
        account.setAvatarFileId(avatarFileId);
        account.setAvatarObjectKey(avatarObjectKey);
        return account;
    }
}
