package com.nep.yozora.file.config;

import java.net.URI;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.nep.yozora.file.config.properties.FileProperties;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * S3 客户端与预签名器配置类
 * 负责根据存储配置初始化并管理 S3 相关 Bean
 */
@Configuration
@EnableConfigurationProperties(FileProperties.class)
public class S3ClientConfig {

    /**
     * 创建 S3 客户端 Bean
     *
     * @param properties 文件配置属性
     * @return S3 客户端实例
     */
    @Bean(destroyMethod = "close")
    S3Client s3Client(FileProperties properties) {
        FileProperties.Storage storage = properties.storage();
        return S3Client.builder()
                .endpointOverride(URI.create(storage.endpoint()))
                .region(Region.of(storage.region()))
                .credentialsProvider(staticCredentialsProvider(storage))
                // 控制是否强制使用路径风格访问
                .forcePathStyle(storage.pathStyleAccess())
                // 仅在必要时执行请求与响应校验和，兼容第三方对象存储
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
                .build();
    }

    /**
     * 创建 S3 预签名器 Bean
     *
     * @param fileProperties 文件配置属性
     * @return S3 预签名器实例
     */
    @Bean(destroyMethod = "close")
    S3Presigner s3Presigner(FileProperties fileProperties) {
        FileProperties.Storage storage = fileProperties.storage();
        // 配置预签名器的路径风格访问策略
        S3Configuration s3Configuration = S3Configuration.builder()
                .pathStyleAccessEnabled(storage.pathStyleAccess())
                .build();
        return S3Presigner.builder()
                .endpointOverride(URI.create(storage.endpoint()))
                .region(Region.of(storage.region()))
                .credentialsProvider(staticCredentialsProvider(storage))
                .serviceConfiguration(s3Configuration)
                .build();
    }

    /**
     * 构建静态访问凭证提供器
     *
     * @param storage 存储配置
     * @return 静态凭证提供器
     */
    private StaticCredentialsProvider staticCredentialsProvider(FileProperties.Storage storage) {
        return StaticCredentialsProvider.create(
                AwsBasicCredentials.create(storage.accessKey(), storage.secretKey()));
    }
}