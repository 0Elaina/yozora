package com.nep.yozora.common.jwt.autoconfigure;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import com.nep.yozora.common.jwt.JwtTokenCodec;
import com.nep.yozora.common.jwt.properties.YozoraJwtProperties;
import com.nimbusds.jwt.SignedJWT;

/**
 * JWT 公共自动配置类，仅在引入 yozora-common-jwt 的服务中按需装配 JwtTokenCodec
 */
@AutoConfiguration
@ConditionalOnClass(SignedJWT.class)
@EnableConfigurationProperties(YozoraJwtProperties.class)
public class CommonJwtAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    JwtTokenCodec jwtTokenCodec(YozoraJwtProperties properties) {
        return new JwtTokenCodec(properties);
    }
}
