package com.nep.yozora.common.web.autoconfigure;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.nep.yozora.common.core.properties.InternalAuthProperties;
import com.nep.yozora.common.web.exception.GlobalExceptionHandler;
import com.nep.yozora.common.web.file.FileUrlResolver;
import com.nep.yozora.common.web.filter.RequestIdFilter;
import com.nep.yozora.common.web.interceptor.AuthContextInterceptor;
import com.nep.yozora.common.web.interceptor.InternalApiAuthInterceptor;
import com.nep.yozora.common.web.properties.YozoraFileProperties;

/**
 * 通用 Web 自动配置类
 * 仅在传统 Servlet Web 环境下生效，排除 Reactive 响应式与非 Web 应用
 */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableConfigurationProperties({ YozoraFileProperties.class, InternalAuthProperties.class })
public class CommonWebAutoConfiguration {

    /**
     * 注册默认全局异常处理器
     * 仅在容器未注册 GlobalExceptionHandler 实例时生效，允许业务方自定义同类型 Bean 覆盖
     *
     * @return 全局异常处理器实例
     */
    @Bean
    @ConditionalOnMissingBean
    GlobalExceptionHandler globalExceptionHandler() {
        return new GlobalExceptionHandler();
    }

    /**
     * 注册默认认证上下文拦截器
     * 仅在容器未注册 AuthContextInterceptor 实例时生效，允许业务方自定义覆盖
     *
     * @return 认证上下文拦截器实例
     */
    @Bean
    @ConditionalOnMissingBean
    AuthContextInterceptor authContextInterceptor() {
        return new AuthContextInterceptor();
    }

    /**
     * 注册内部 RPC 接口共享密钥拦截器
     *
     * @param internalAuthProperties 内部接口共享密钥配置
     * @return 内部接口鉴权拦截器实例
     */
    @Bean
    @ConditionalOnMissingBean
    InternalApiAuthInterceptor internalApiAuthInterceptor(InternalAuthProperties internalAuthProperties) {
        return new InternalApiAuthInterceptor(internalAuthProperties);
    }

    /**
     * 配置认证上下文与内部接口鉴权拦截器的注册规则与执行优先级
     *
     * @param authContextInterceptor     认证上下文拦截器实例
     * @param internalApiAuthInterceptor 内部接口鉴权拦截器实例
     * @return Web MVC 配置器实例
     */
    @Bean
    WebMvcConfigurer authContextWebMvcConfigurer(
            AuthContextInterceptor authContextInterceptor,
            InternalApiAuthInterceptor internalApiAuthInterceptor) {
        return new WebMvcConfigurer() {

            @Override
            public void addInterceptors(InterceptorRegistry registry) {
                // 拦截所有请求路径并以最高优先级执行，确保下游拦截器与业务代码可读取认证上下文
                registry.addInterceptor(authContextInterceptor)
                        .addPathPatterns("/**")
                        .order(Ordered.HIGHEST_PRECEDENCE);
                // 保护所有 /internal/** 内部 RPC 路径
                registry.addInterceptor(internalApiAuthInterceptor)
                        .addPathPatterns("/internal/**")
                        .order(Ordered.HIGHEST_PRECEDENCE + 10);
            }

        };
    }

    /**
     * 注册默认请求 ID 过滤器
     * 仅在容器未注册 RequestIdFilter 实例时生效，允许业务方自定义同类型 Bean 覆盖
     *
     * @return 请求 ID 过滤器实例
     */
    @Bean
    @ConditionalOnMissingBean
    RequestIdFilter requestIdFilter() {
        return new RequestIdFilter();
    }

    /**
     * 配置请求 ID 过滤器的拦截路径与执行优先级
     * 仅在容器未注册名为 requestIdFilterRegistration 的 Bean 时生效，允许业务方自定义覆盖
     *
     * @param requestIdFilter 请求 ID 过滤器实例
     * @return 过滤器注册 Bean
     */
    @Bean
    @ConditionalOnMissingBean(name = "requestIdFilterRegistration")
    FilterRegistrationBean<RequestIdFilter> requestIdFilterRegistration(RequestIdFilter requestIdFilter) {
        FilterRegistrationBean<RequestIdFilter> filterRegistrationBean = new FilterRegistrationBean<>(requestIdFilter);
        // 拦截所有请求并以最高优先级执行，确保全链路日志均携带请求 ID
        filterRegistrationBean.addUrlPatterns("/*");
        filterRegistrationBean.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return filterRegistrationBean;
    }

    /**
     * 注册公开文件地址解析器
     *
     * @param properties 公共文件访问配置属性
     * @return 文件地址解析器实例
     */
    @Bean
    @ConditionalOnMissingBean
    FileUrlResolver fileUrlResolver(YozoraFileProperties properties) {
        return new FileUrlResolver(properties);
    }
}
