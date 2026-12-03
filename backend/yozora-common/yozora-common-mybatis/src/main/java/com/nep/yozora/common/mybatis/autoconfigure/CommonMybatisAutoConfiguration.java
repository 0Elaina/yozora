package com.nep.yozora.common.mybatis.autoconfigure;

import java.time.OffsetDateTime;

import org.apache.ibatis.reflection.MetaObject;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.core.incrementer.DefaultIdentifierGenerator;
import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.BlockAttackInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.properties.YozoraMybatisProperties;

/**
 * MyBatis-Plus 公共自动配置类
 */
@AutoConfiguration
@ConditionalOnClass(MybatisPlusInterceptor.class)
@EnableConfigurationProperties(YozoraMybatisProperties.class)
public class CommonMybatisAutoConfiguration {

    /**
     * 注册 MyBatis-Plus 拦截器
     *
     * @param properties MyBatis 配置属性
     * @return 拦截器实例
     */
    @Bean
    @ConditionalOnMissingBean
    MybatisPlusInterceptor mybatisPlusInterceptor(YozoraMybatisProperties properties) {
        MybatisPlusInterceptor mybatisPlusInterceptor = new MybatisPlusInterceptor();
        // 防止全表更新与删除
        mybatisPlusInterceptor.addInnerInterceptor(new BlockAttackInnerInterceptor());
        // 配置 PostgreSQL 分页插件及单页最大条数
        PaginationInnerInterceptor paginationInnerInterceptor = new PaginationInnerInterceptor(DbType.POSTGRE_SQL);
        paginationInnerInterceptor.setMaxLimit(properties.maxPageSize());
        mybatisPlusInterceptor.addInnerInterceptor(paginationInnerInterceptor);
        return mybatisPlusInterceptor;
    }

    /**
     * 注册审计字段自动填充处理器
     *
     * @return 元对象字段填充处理器
     */
    @Bean
    @ConditionalOnMissingBean
    MetaObjectHandler auditMetaObjectHandler() {
        return new MetaObjectHandler() {

            @Override
            public void insertFill(MetaObject metaObject) {
                // 插入时填充创建与更新时间
                OffsetDateTime now = TimeUtils.utcNow();
                strictInsertFill(metaObject, "createdAt", OffsetDateTime.class, now);
                strictInsertFill(metaObject, "updatedAt", OffsetDateTime.class, now);
            }

            @Override
            public void updateFill(MetaObject metaObject) {
                // 更新时刷新更新时间
                strictUpdateFill(metaObject, "updatedAt", OffsetDateTime.class, TimeUtils.utcNow());
            }

        };
    }

    /**
     * 注册分布式主键生成器
     *
     * @param properties MyBatis 配置属性
     * @return 雪花算法 ID 生成器
     */
    @Bean
    @ConditionalOnMissingBean
    IdentifierGenerator identifierGenerator(YozoraMybatisProperties properties) {
        // 使用配置的工作节点与数据中心 ID 初始化
        return new DefaultIdentifierGenerator(properties.workerId(), properties.datacenterId());
    }
}