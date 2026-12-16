package com.nep.yozora.file.config;

import java.net.URI;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import com.nep.yozora.file.common.constants.StorageConstants;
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
     * 创建存储上传专用的线程池任务执行器
     * 按配置固定核心与最大线程数，并在容器关闭时等待在途上传任务完成
     *
     * @param fileProperties 文件服务配置属性
     * @return 初始化完成的线程池任务执行器
     */
    @Bean(name = StorageConstants.STORAGE_UPLOAD_EXECUTOR)
    ThreadPoolTaskExecutor storageUploadExecutor(FileProperties fileProperties) {
        int concurrency = fileProperties.storage().uploadConcurrency();

        // 按配置固定核心与最大并发线程数
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(concurrency);
        executor.setMaxPoolSize(concurrency);
        // 配置线程名前缀及优雅停机等待策略
        executor.setThreadNamePrefix(StorageConstants.STORAGE_UPLOAD_THREAD_PREFIX);
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(StorageConstants.STORAGE_UPLOAD_AWAIT_SECONDS);
        // 初始化线程池
        executor.initialize();

        return executor;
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