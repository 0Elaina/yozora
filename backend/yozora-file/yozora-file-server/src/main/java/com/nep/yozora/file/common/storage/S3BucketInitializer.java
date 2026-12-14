package com.nep.yozora.file.common.storage;

import java.util.List;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.nep.yozora.file.common.utils.ObjectKeyUtils;
import com.nep.yozora.file.common.utils.S3ExceptionUtils;
import com.nep.yozora.file.config.properties.FileProperties;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.AbortIncompleteMultipartUpload;
import software.amazon.awssdk.services.s3.model.BucketAlreadyOwnedByYouException;
import software.amazon.awssdk.services.s3.model.BucketLifecycleConfiguration;
import software.amazon.awssdk.services.s3.model.CORSConfiguration;
import software.amazon.awssdk.services.s3.model.CORSRule;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.ExpirationStatus;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.LifecycleExpiration;
import software.amazon.awssdk.services.s3.model.LifecycleRule;
import software.amazon.awssdk.services.s3.model.LifecycleRuleFilter;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.PutBucketCorsRequest;
import software.amazon.awssdk.services.s3.model.PutBucketLifecycleConfigurationRequest;
import software.amazon.awssdk.services.s3.model.PutBucketPolicyRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 * S3 存储桶启动初始化器
 * 启动时幂等确保公开与私有存储桶存在，并同步公开只读策略、私有桶暂存生命周期与跨域规则
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "yozora.file.storage", name = "auto-init-buckets", havingValue = "true")
public class S3BucketInitializer implements ApplicationRunner {

    /**
     * 公开存储桶匿名只读策略模板
     */
    private static final String PUBLIC_READ_POLICY_TEMPLATE = """
            {
              "Version": "2012-10-17",
              "Statement": [
                {
                  "Sid": "PublicReadGetObject",
                  "Effect": "Allow",
                  "Principal": "*",
                  "Action": [
                    "s3:GetObject"
                  ],
                  "Resource": [
                    "arn:aws:s3:::%s/*"
                  ]
                }
              ]
            }
            """;

    /**
     * 私有存储桶暂存目录自动清理规则 ID
     */
    private static final String STAGING_LIFECYCLE_RULE_ID = "expire-staging-objects";

    /**
     * 私有存储桶未完成分片上传自动中止规则 ID
     */
    private static final String MULTIPART_ABORT_LIFECYCLE_RULE_ID = "abort-incomplete-multipart-uploads";

    /**
     * 私有存储桶暂存目录对象过期天数
     */
    private static final int STAGING_EXPIRE_DAYS = 1;

    private final S3Client s3Client;
    private final FileProperties fileProperties;

    /**
     * 应用启动后执行存储桶初始化与策略同步
     *
     * @param args 应用启动参数
     */
    @Override
    public void run(ApplicationArguments args) {
        FileProperties.Storage storage = fileProperties.storage();
        String publicBucket = storage.publicBucket();
        String privateBucket = storage.privateBucket();

        ensureBucketExists(publicBucket);
        ensureBucketExists(privateBucket);
        applyPublicReadPolicy(publicBucket);
        applyPrivateBucketLifecycle(privateBucket);

        // 仅在配置了允许的跨域来源时同步 CORS 规则
        List<String> allowedOrigins = storage.corsAllowedOrigins();
        if (!allowedOrigins.isEmpty()) {
            applyBucketCors(publicBucket, allowedOrigins);
            applyBucketCors(privateBucket, allowedOrigins);
        }
    }

    /**
     * 确保存储桶存在，不存在时自动创建
     *
     * @param bucket 存储桶名称
     */
    private void ensureBucketExists(String bucket) {
        try {
            s3Client.headBucket(HeadBucketRequest.builder()
                    .bucket(bucket)
                    .build());
            log.info("S3 存储桶已存在，跳过创建: bucket={}", bucket);
        } catch (NoSuchBucketException ex) {
            createBucket(bucket);
        } catch (S3Exception ex) {
            // 兼容返回 404 状态码的 S3 实现
            if (S3ExceptionUtils.isNotFound(ex)) {
                createBucket(bucket);
                return;
            }
            log.error("检查 S3 存储桶状态失败: bucket={}, status={}", bucket, ex.statusCode(), ex);
            throw ex;
        }
    }

    /**
     * 创建指定存储桶并忽略并发创建导致的已存在异常
     *
     * @param bucket 存储桶名称
     */
    private void createBucket(String bucket) {
        try {
            s3Client.createBucket(CreateBucketRequest.builder()
                    .bucket(bucket)
                    .build());
            log.info("已自动创建 S3 存储桶: bucket={}", bucket);
        } catch (BucketAlreadyOwnedByYouException ex) {
            // 多实例并发启动时忽略已由其他节点创建的冲突
            log.info("S3 存储桶已被其他实例创建: bucket={}", bucket);
        }
    }

    /**
     * 为公开存储桶设置匿名只读访问策略
     *
     * @param bucket 存储桶名称
     */
    private void applyPublicReadPolicy(String bucket) {
        String policy = PUBLIC_READ_POLICY_TEMPLATE.formatted(bucket);
        s3Client.putBucketPolicy(PutBucketPolicyRequest.builder()
                .bucket(bucket)
                .policy(policy)
                .build());
        log.info("已同步 S3 公开桶只读访问策略: bucket={}", bucket);
    }

    /**
     * 为私有存储桶配置暂存目录自动过期与未完成分片自动中止生命周期规则
     *
     * @param bucket 私有存储桶名称
     */
    private void applyPrivateBucketLifecycle(String bucket) {
        LifecycleRule stagingExpireRule = LifecycleRule.builder()
                .id(STAGING_LIFECYCLE_RULE_ID)
                .filter(LifecycleRuleFilter.builder()
                        .prefix(ObjectKeyUtils.STAGING_PREFIX)
                        .build())
                .status(ExpirationStatus.ENABLED)
                .expiration(LifecycleExpiration.builder()
                        .days(STAGING_EXPIRE_DAYS)
                        .build())
                .build();

        int abortDays = fileProperties.multipart().resolveIncompleteAbortDays();
        LifecycleRule multipartAbortRule = LifecycleRule.builder()
                .id(MULTIPART_ABORT_LIFECYCLE_RULE_ID)
                .filter(LifecycleRuleFilter.builder()
                        .prefix("")
                        .build())
                .status(ExpirationStatus.ENABLED)
                .abortIncompleteMultipartUpload(AbortIncompleteMultipartUpload.builder()
                        .daysAfterInitiation(abortDays)
                        .build())
                .build();

        s3Client.putBucketLifecycleConfiguration(PutBucketLifecycleConfigurationRequest.builder()
                .bucket(bucket)
                .lifecycleConfiguration(BucketLifecycleConfiguration.builder()
                        .rules(stagingExpireRule, multipartAbortRule)
                        .build())
                .build());
        log.info("已同步 S3 私有桶生命周期规则: bucket={}, stagingPrefix={}, stagingExpireDays={}, multipartAbortDays={}",
                bucket, ObjectKeyUtils.STAGING_PREFIX, STAGING_EXPIRE_DAYS, abortDays);
    }

    /**
     * 为存储桶同步跨域访问规则
     *
     * @param bucket         存储桶名称
     * @param allowedOrigins 允许的跨域来源列表
     */
    private void applyBucketCors(String bucket, List<String> allowedOrigins) {
        // 放行前端直传与读取所需的请求方法和响应头
        CORSRule corsRule = CORSRule.builder()
                .allowedOrigins(allowedOrigins)
                .allowedMethods("GET", "PUT", "HEAD")
                .allowedHeaders("*")
                .exposeHeaders("ETag")
                .maxAgeSeconds(3600)
                .build();

        s3Client.putBucketCors(PutBucketCorsRequest.builder()
                .bucket(bucket)
                .corsConfiguration(CORSConfiguration.builder()
                        .corsRules(corsRule)
                        .build())
                .build());
        log.info("已同步 S3 存储桶 CORS 规则: bucket={}, allowedOrigins={}", bucket, allowedOrigins);
    }
}