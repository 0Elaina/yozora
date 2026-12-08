package com.nep.yozora.user.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.user.api.model.enums.AccountStatus;
import com.nep.yozora.user.api.model.enums.RoleCode;
import com.nep.yozora.user.config.properties.AuthProperties;
import com.nep.yozora.user.mapper.UserAccountMapper;
import com.nep.yozora.user.model.entity.UserAccount;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 应用启动初始化器，负责在无管理员账号时创建默认超级管理员
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BootstrapAdminRunner implements ApplicationRunner {
    private final AuthProperties authProperties;
    private final UserAccountMapper userAccountMapper;
    private final PasswordEncoder passwordEncoder;

    /**
     * 执行默认超级管理员初始化逻辑
     *
     * @param args 应用启动参数
     * @throws Exception 初始化过程中抛出的异常
     */
    @Override
    public void run(ApplicationArguments args) throws Exception {
        AuthProperties.BootstrapAdmin cfg = authProperties.bootstrapAdmin();
        // 未启用初始化配置时直接跳过
        if (cfg == null || !cfg.enabled()) {
            return;
        }

        // 校验必填凭证，避免创建无效账号
        if (!StringUtils.hasText(cfg.username()) || !StringUtils.hasText(cfg.password())) {
            log.warn("已启用初始超级管理员但用户名或密码为空，跳过初始化");
            return;
        }

        // 已存在任意管理员账号时不再重复初始化
        boolean exists = userAccountMapper.exists(new LambdaQueryWrapper<UserAccount>()
                .eq(UserAccount::getAccountType, AccountType.ADMIN));
        if (exists) {
            return;
        }

        // 组装默认超级管理员实体并加密密码
        UserAccount userAccount = new UserAccount();
        userAccount.setAccountType(AccountType.ADMIN);
        userAccount.setUsername(cfg.username().strip());
        userAccount.setNickname(StringUtils.hasText(cfg.nickname()) ? cfg.nickname().strip() : cfg.username().strip());
        userAccount.setPasswordHash(passwordEncoder.encode(cfg.password()));
        userAccount.setRoles(RoleCode.SUPER_ADMIN.name());
        userAccount.setStatus(AccountStatus.ACTIVE);

        try {
            userAccountMapper.insert(userAccount);
            log.info("已初始化默认超级管理员账号: username={}", userAccount.getUsername());
        } catch (DuplicateKeyException ignored) {
            // 多实例并发启动时忽略唯一索引冲突
            log.debug("默认超级管理员账号已存在，跳过初始化");
        }

    }

}