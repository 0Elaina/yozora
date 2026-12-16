package com.nep.yozora.file.common.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.common.constants.StorageConstants;
import com.nep.yozora.file.common.storage.model.StorageUploadItem;
import com.nep.yozora.file.common.utils.ObjectKeyUtils;
import com.nep.yozora.file.common.utils.S3ExceptionUtils;

import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.paginators.ListObjectsV2Iterable;

@Slf4j
@Component
public class StorageTransferService {
    private final S3Client s3Client;
    private final ObjectStorageService objectStorageService;
    private final Executor storageUploadExecutor;

    public StorageTransferService(S3Client s3Client,
            ObjectStorageService objectStorageService,
            @Qualifier(StorageConstants.STORAGE_UPLOAD_EXECUTOR) Executor storageUploadExecutor) {
        this.s3Client = s3Client;
        this.objectStorageService = objectStorageService;
        this.storageUploadExecutor = storageUploadExecutor;
    }

    /**
     * 将存储对象下载到本地目标文件
     * 下载前自动创建父目录并清理已存在的同名文件，遇到对象不存在或存储异常时转换为业务异常
     *
     * @param bucket     存储桶名称
     * @param objectKey  存储对象键
     * @param targetFile 本地目标文件路径
     */
    public void downloadToFile(String bucket, String objectKey, Path targetFile) {
        // 准备本地目录并清理已存在的目标文件
        try {
            Path parent = targetFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.deleteIfExists(targetFile);
        } catch (IOException ex) {
            log.error("准备本地下载目标文件失败: bucket={}, objectKey={}, targetFile={}",
                    bucket, objectKey, targetFile, ex);
            throw new IllegalStateException("准备本地下载目标文件失败: " + targetFile, ex);
        }

        // 从对象存储下载文件到本地路径
        try {
            GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(objectKey)
                    .build();
            s3Client.getObject(getObjectRequest, targetFile);
        } catch (NoSuchKeyException ex) {
            throw new BusinessException(FileApiCode.FILE_NOT_FOUND, "存储对象不存在");
        } catch (S3Exception ex) {
            // 兼容不同 S3 实现返回的 404 状态码
            if (S3ExceptionUtils.isNotFound(ex)) {
                throw new BusinessException(FileApiCode.FILE_NOT_FOUND, "存储对象不存在");
            }
            log.error("下载存储对象失败: bucket={}, objectKey={}, status={}",
                    bucket, objectKey, ex.statusCode(), ex);
            throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "下载存储对象失败");
        } catch (SdkException ex) {
            log.error("下载存储对象失败: bucket={}, objectKey={}", bucket, objectKey, ex);
            throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "下载存储对象失败");
        }
    }

    /**
     * 将本地文件上传至对象存储
     * 支持指定内容类型及可选的缓存控制头，上传失败时转换为业务异常
     *
     * @param bucket       存储桶名称
     * @param objectKey    存储对象键
     * @param sourceFile   本地源文件路径
     * @param contentType  文件内容类型
     * @param cacheControl 缓存控制头，为空时不设置
     */
    public void uploadFile(
            String bucket,
            String objectKey,
            Path sourceFile,
            String contentType,
            String cacheControl) {
        // 构建上传请求并设置基础元数据
        PutObjectRequest.Builder builder = PutObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .contentType(contentType);

        // 按需设置缓存控制头
        if (StringUtils.hasText(cacheControl)) {
            builder.cacheControl(cacheControl);
        }

        // 执行文件上传
        try {
            s3Client.putObject(builder.build(), sourceFile);
        } catch (SdkException ex) {
            log.error("上传存储对象失败: bucket={}, objectKey={}, sourceFile={}",
                    bucket, objectKey, sourceFile, ex);
            throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "上传存储对象失败");
        }
    }

    /**
     * 并发批量上传多个文件至指定存储桶
     * 单个文件直接同步上传，多文件通过线程池并行处理并在任一任务失败或中断时快速中止其余任务
     *
     * @param bucket 目标存储桶名称
     * @param items  待上传的存储对象项列表
     */
    public void uploadFiles(String bucket, List<StorageUploadItem> items) {
        // 空列表直接跳过
        if (items == null || items.isEmpty()) {
            return;
        }

        // 单文件直接同步上传，避免线程池调度开销
        if (items.size() == 1) {
            StorageUploadItem single = items.getFirst();
            uploadFile(bucket, single.objectKey(), single.sourceFile(), single.contentType(), single.cacheControl());
            return;
        }

        // 按完成顺序获取任务结果，便于在首个任务失败时立即感知
        CompletionService<Void> completionService = new ExecutorCompletionService<>(storageUploadExecutor);
        // 全局快速失败标志，通知尚未开始或刚启动的任务直接退出
        AtomicBoolean aborted = new AtomicBoolean(false);
        // 记录当前正在执行上传的工作线程，用于失败或中断时精准发送中断信号
        Set<Thread> runningThreads = ConcurrentHashMap.newKeySet();

        for (StorageUploadItem item : items) {
            completionService.submit(() -> {
                // 任务真正执行前先检查中止标志，避免无意义的线程登记与上传
                if (aborted.get()) {
                    return null;
                }

                // 将当前工作线程加入活跃集合，纳入统一中断管控
                Thread current = Thread.currentThread();
                runningThreads.add(current);

                try {
                    // 登记后二次检查中止标志，消除登记前主线程已广播中断的竞态窗口
                    if (aborted.get()) {
                        return null;
                    }

                    // 执行单文件实际上传
                    uploadFile(bucket, item.objectKey(), item.sourceFile(), item.contentType(), item.cacheControl());
                    return null;
                } catch (RuntimeException ex) {
                    // 发生运行时异常时立即置位中止标志并抛出给主线程汇总
                    aborted.set(true);
                    throw ex;
                } finally {
                    // 任务结束前移除活跃线程登记，防止误中断后续复用该线程的任务
                    runningThreads.remove(current);
                    // 清除当前线程的中断状态，避免残留中断标记污染线程池
                    Thread.interrupted();
                }
            });
        }

        int completed = 0;
        RuntimeException firstFailure = null;
        boolean interrupted = false;

        // 必须回收全部已提交任务，确保所有在途上传线程退出后再返回或抛错
        while (completed < items.size()) {
            try {
                // 阻塞等待任意一个任务完成
                Future<Void> finished = completionService.take();
                completed++;
                // 提取任务结果，若任务内部抛错则在此处触发 ExecutionException
                finished.get();
            } catch (ExecutionException ex) {
                // 仅保留首个失败异常作为最终抛出的根因
                if (firstFailure == null) {
                    Throwable cause = ex.getCause();
                    firstFailure = cause instanceof RuntimeException runtimeEx
                            ? runtimeEx
                            : new IllegalStateException("并发上传存储对象失败", cause);

                    // 触发快速失败并中断所有仍在运行的上传线程
                    aborted.set(true);
                    runningThreads.forEach(Thread::interrupt);
                }
            } catch (InterruptedException ex) {
                // 主线程等待期间被中断时记录状态，继续循环直到所有工作线程收尾
                interrupted = true;
                aborted.set(true);
                runningThreads.forEach(Thread::interrupt);
            }
        }

        // 若主线程曾被中断，恢复中断标记并优先抛出已捕获的首个业务异常
        if (interrupted) {
            Thread.currentThread().interrupt();
            if (firstFailure != null) {
                throw firstFailure;
            }
            throw new IllegalStateException("并发上传存储对象被中断");
        }

        // 存在业务失败时统一向上抛出首个异常
        if (firstFailure != null) {
            throw firstFailure;
        }
    }

    /**
     * 按目录前缀批量删除存储对象
     * 规范化前缀后分页列举匹配的对象并逐批清理，若列举异常或存在未删除成功的对象则抛出业务异常
     *
     * @param bucket 存储桶名称
     * @param prefix 目录前缀
     * @return 成功删除的对象总数
     */
    public long deleteByPrefix(String bucket, String prefix) {
        // 规范化并校验目录前缀
        String normalizedPrefix = ObjectKeyUtils.normalizeDirectoryPrefix(prefix);

        // 构建分页列举请求
        ListObjectsV2Request listObjectsV2Request = ListObjectsV2Request.builder()
                .bucket(bucket)
                .prefix(normalizedPrefix)
                .maxKeys(StorageConstants.S3_LIST_PAGE_SIZE)
                .build();

        ListObjectsV2Iterable pages = s3Client.listObjectsV2Paginator(listObjectsV2Request);

        long deletedCount = 0L;
        // 遍历分页结果并按批次删除对象
        try {
            for (ListObjectsV2Response page : pages) {
                if (!page.hasContents()) {
                    continue;
                }

                // 提取当前页中有效的对象键
                List<String> keys = page.contents().stream()
                        .map(S3Object::key)
                        .filter(StringUtils::hasText)
                        .toList();
                if (keys.isEmpty()) {
                    continue;
                }

                // 执行批量删除并校验是否全部成功
                Set<String> deletedKeys = objectStorageService.deleteObjects(bucket, keys);
                if (deletedKeys.size() < keys.size()) {
                    log.error("按前缀批量清理存储对象未全部完成: bucket={}, prefix={}, expected={}, deleted={}",
                            bucket, normalizedPrefix, keys.size(), deletedKeys.size());
                    throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "按前缀批量清理存储对象未全部完成");
                }
                deletedCount += deletedKeys.size();
            }
        } catch (SdkException ex) {
            log.error("按前缀列举存储对象失败: bucket={}, prefix={}", bucket, normalizedPrefix, ex);
            throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "按前缀列举存储对象失败");
        }

        return deletedCount;
    }

    /**
     * 静默按目录前缀批量清理存储对象
     *
     * @param bucket 存储桶名称
     * @param prefix 目录前缀
     */
    public void deleteByPrefixQuietly(String bucket, String prefix) {
        try {
            deleteByPrefix(bucket, prefix);
        } catch (RuntimeException ex) {
            log.warn("静默按前缀清理存储对象失败: bucket={}, prefix={}", bucket, prefix, ex);
        }
    }
}
