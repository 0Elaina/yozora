package com.nep.yozora.file.task;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.utils.PageUtils;
import com.nep.yozora.file.api.model.enums.FileStatus;
import com.nep.yozora.file.config.properties.FileProperties;
import com.nep.yozora.file.mapper.FileObjectMapper;
import com.nep.yozora.file.model.entity.FileObject;
import com.nep.yozora.file.storage.ObjectStorageService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 文件定时清理任务
 * 通过配置开关控制启用，按固定批次完成上传超时收敛与异常、已删文件的物理回收
 * 采用先删对象存储再回写清理时间的策略，避免存储层残留孤儿对象
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "yozora.file.cleanup", name = "enabled", havingValue = "true")
public class FileCleanupTask {
    private final FileObjectMapper fileObjectMapper;
    private final ObjectStorageService objectStorageService;
    private final FileProperties fileProperties;

    /**
     * 定时调度入口
     * 按顺序执行超时状态收敛、异常上传清理与已删文件延迟清理
     * 各阶段共用单次批次上限，防止大批量扫描引发慢查询或对象存储限流
     */
    @Scheduled(cron = "${yozora.file.cleanup.cron}")
    public void cleanup() {
        // 统一本次调度的基准时间，避免各阶段时间窗口漂移
        OffsetDateTime now = TimeUtils.utcNow();
        int batchSize = fileProperties.cleanup().batchSize();
        // 先将超时上传收敛为过期状态，使本轮新过期记录可直接进入后续物理清理
        expireTimeoutUploads(now, batchSize);
        purgeAbortedUploads(now, batchSize);
        purgeDeletedFiles(now, batchSize);
    }

    /**
     * 批量将超过预签名有效期仍处于上传中的记录收敛为过期状态
     * 为后续物理清理提供明确的状态筛选条件
     *
     * @param now       当前基准时间
     * @param batchSize 单次最大更新条数
     */
    private void expireTimeoutUploads(OffsetDateTime now, int batchSize) {
        int expired = fileObjectMapper.expireTimeoutUploads(now, batchSize);
        if (expired > 0) {
            log.info("已将超时未确认的上传记录标记为过期: expired={}", expired);
        }
    }

    /**
     * 物理清理上传失败或已过期且尚未回收的文件对象
     * 按更新时间正序分批消费，优先消化最早积压的异常记录
     *
     * @param now       当前基准时间
     * @param batchSize 单次最大扫描条数
     */
    private void purgeAbortedUploads(OffsetDateTime now, int batchSize) {
        // 仅投影删除必需字段，并通过 purgedAt 为空排除已完成物理清理的历史记录
        LambdaQueryWrapper<FileObject> wrapper = new LambdaQueryWrapper<FileObject>()
                .select(FileObject::getId,
                        FileObject::getBucket,
                        FileObject::getObjectKey)
                .in(FileObject::getStatus, List.of(FileStatus.FAILED, FileStatus.EXPIRED))
                .isNull(FileObject::getPurgedAt)
                .orderByAsc(FileObject::getUpdatedAt);

        List<FileObject> fileObjects = PageUtils.selectLimit(fileObjectMapper, wrapper, batchSize);
        if (fileObjects.isEmpty()) {
            return;
        }
        int purged = purgeObjectBatch(fileObjects, now);
        log.info("已物理清理未完成的上传: scanned={}, purged={}", fileObjects.size(), purged);
    }

    /**
     * 物理清理已超过删除宽限期的逻辑删除文件
     * 延迟回收用于规避并发访问冲突并提供误删缓冲窗口，按删除时间正序优先清理最早记录
     *
     * @param now       当前基准时间
     * @param batchSize 单次最大扫描条数
     */
    private void purgeDeletedFiles(OffsetDateTime now, int batchSize) {
        // 仅扫描删除时间早于宽限期截止点且尚未物理清理的记录
        OffsetDateTime deadline = now.minus(fileProperties.cleanup().deleteGracePeriod());
        LambdaQueryWrapper<FileObject> wrapper = new LambdaQueryWrapper<FileObject>()
                .select(FileObject::getId,
                        FileObject::getBucket,
                        FileObject::getObjectKey)
                .eq(FileObject::getStatus, FileStatus.DELETED)
                .isNull(FileObject::getPurgedAt)
                .lt(FileObject::getDeletedAt, deadline)
                .orderByAsc(FileObject::getDeletedAt);

        List<FileObject> fileObjects = PageUtils.selectLimit(fileObjectMapper, wrapper, batchSize);
        if (fileObjects.isEmpty()) {
            return;
        }
        int purged = purgeObjectBatch(fileObjects, now);
        log.info("已物理清理已删除文件: scanned={}, purged={}", fileObjects.size(), purged);
    }

    /**
     * 按存储桶分组批量删除物理对象并回写清理标记
     * 单桶异常相互隔离且仅回写存储层确认成功的记录，失败项保持未清理状态等待下轮补偿重试
     *
     * @param files 待清理的文件记录列表
     * @param now   当前基准时间
     * @return 实际回写清理时间成功的记录数
     */
    private int purgeObjectBatch(List<FileObject> files, OffsetDateTime now) {
        if (files == null || files.isEmpty()) {
            return 0;
        }

        // 对象存储批量删除接口以桶为边界，按桶聚合以减少网络往返次数
        Map<String, List<FileObject>> filesByBucket = files.stream()
                .collect(Collectors.groupingBy(FileObject::getBucket));
        List<Long> purgedIds = new ArrayList<>();

        for (Map.Entry<String, List<FileObject>> entry : filesByBucket.entrySet()) {
            String bucket = entry.getKey();
            List<FileObject> bucketFiles = entry.getValue();

            List<String> keys = bucketFiles.stream()
                    .map(FileObject::getObjectKey)
                    .toList();

            try {
                // 兼容批量接口部分失败，仅回写存储层确认已删除的对象，未确认项保留至下次重试
                Set<String> deletedKeys = objectStorageService.deleteObjects(bucket, keys);
                for (FileObject fileObject : bucketFiles) {
                    if (deletedKeys.contains(fileObject.getObjectKey())) {
                        purgedIds.add(fileObject.getId());
                    }
                }
            } catch (RuntimeException ex) {
                // 单桶故障隔离，避免单个存储桶异常阻断其余存储桶的清理流程
                log.warn("按桶批量删除存储对象失败，等待下次调度重试: bucket={}, count={}", bucket, keys.size(), ex);
            }
        }

        if (purgedIds.isEmpty()) {
            return 0;
        }

        // 追加 purgedAt 为空条件保证幂等回写，避免多实例并发调度重复覆盖清理时间
        return fileObjectMapper.update(null, new LambdaUpdateWrapper<FileObject>()
                .in(FileObject::getId, purgedIds)
                .isNull(FileObject::getPurgedAt)
                .set(FileObject::getPurgedAt, now)
                .set(FileObject::getUpdatedAt, now));
    }
}