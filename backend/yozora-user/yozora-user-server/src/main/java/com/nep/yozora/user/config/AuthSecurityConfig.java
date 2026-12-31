package com.nep.yozora.user.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.nep.yozora.user.config.properties.AuthProperties;
import com.nep.yozora.user.config.properties.OAuthProperties;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({ AuthProperties.class, OAuthProperties.class })
public class AuthSecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }
}
