package com.nep.yozora.common.feign.autoconfigure;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.cloud.openfeign.FeignAutoConfiguration;
import org.springframework.context.annotation.Bean;

import com.nep.yozora.common.feign.decoder.FeignErrorDecoder;
import com.nep.yozora.common.feign.interceptor.FeignHeaderRelayInterceptor;

import feign.RequestInterceptor;
import feign.codec.ErrorDecoder;
import tools.jackson.databind.json.JsonMapper;

/**
 * 公共 Feign 自动配置类
 * 负责注册请求头透传拦截器与自定义错误解码器
 */
@AutoConfiguration(after = JacksonAutoConfiguration.class, before = FeignAutoConfiguration.class)
@ConditionalOnClass({ RequestInterceptor.class, ErrorDecoder.class, JsonMapper.class })
public class CommonFeignAutoConfiguration {

    /**
     * 注册 Feign 请求头透传拦截器
     *
     * @return 请求头透传拦截器实例
     */
    @Bean
    @ConditionalOnMissingBean
    RequestInterceptor feignHeaderRelayInterceptor() {
        return new FeignHeaderRelayInterceptor();
    }

    /**
     * 注册 Feign 错误解码器
     *
     * @param jsonMapper JSON 映射器
     * @return 自定义错误解码器实例
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(JsonMapper.class)
    ErrorDecoder feignErrorDecoder(JsonMapper jsonMapper) {
        return new FeignErrorDecoder(jsonMapper);
    }
}