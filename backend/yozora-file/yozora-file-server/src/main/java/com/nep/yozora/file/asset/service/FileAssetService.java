package com.nep.yozora.file.asset.service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.common.core.utils.SqlUtils;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.utils.PageUtils;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.api.model.dto.FileClaimItem;
import com.nep.yozora.file.api.model.dto.FileObjectDTO;
import com.nep.yozora.file.api.model.enums.FileStatus;
import com.nep.yozora.file.asset.mapper.FileObjectMapper;
import com.nep.yozora.file.asset.model.dto.FileQuery;
import com.nep.yozora.file.asset.model.entity.FileObject;
import com.nep.yozora.file.asset.model.vo.FileObjectVO;
import com.nep.yozora.file.common.storage.ObjectStorageService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 文件资产管理服务
 * 提供用户文件查询、分页检索、逻辑删除及内部跨服务元数据查询功能
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileAssetService {
    private final FileObjectMapper fileObjectMapper;
    private final ObjectStorageService objectStorageService;

    /**
     * 查询当前用户名下的指定文件详情
     *
     * @param fileId      文件 ID
     * @param authAccount 当前认证账号信息
     * @return 文件对象视图
     */
    public FileObjectVO getUserFile(Long fileId, AuthAccount authAccount) {
        // 校验文件存在性及未删除状态
        FileObject fileObject = fileObjectMapper.selectById(fileId);
        if (fileObject == null || FileStatus.DELETED == fileObject.getStatus()) {
            throw new BusinessException(FileApiCode.FILE_NOT_FOUND);
        }
        // 校验文件归属权
        if (!authAccount.accountId().equals(fileObject.getUploaderId())
                || authAccount.accountType() != fileObject.getUploaderType()) {
            log.warn("无权限查看他人文件: fileId={}, operatorId={}, operatorType={}, ownerId={}, ownerType={}",
                    fileId, authAccount.accountId(), authAccount.accountType(),
                    fileObject.getUploaderId(), fileObject.getUploaderType());
            throw new BusinessException(ApiCode.FORBIDDEN, "无权限查看该文件");
        }
        return FileObjectVO.of(fileObject,
                resolveAccessUrl(fileObject, authAccount.isAdminAccount()));
    }

    /**
     * 分页查询文件列表
     *
     * @param query 分页与筛选查询条件
     * @return 文件分页结果
     */
    public PageResult<FileObjectVO> pageFiles(FileQuery query) {
        // 组装动态筛选条件
        LambdaQueryWrapper<FileObject> wrapper = new LambdaQueryWrapper<FileObject>()
                .eq(query.getStatus() != null, FileObject::getStatus, query.getStatus())
                .eq(query.getCategory() != null, FileObject::getCategory, query.getCategory())
                .eq(query.getVisibility() != null, FileObject::getVisibility, query.getVisibility())
                .eq(query.getUploaderId() != null, FileObject::getUploaderId, query.getUploaderId());

        // 按原始文件名关键字模糊匹配
        if (StringUtils.hasText(query.getKeyword())) {
            wrapper.apply(SqlUtils.likeSql("original_name"), SqlUtils.toContainsLikePattern(query.getKeyword()));
        }
        wrapper.orderByDesc(FileObject::getCreatedAt);
        wrapper.orderByDesc(FileObject::getId);

        Page<FileObject> page = fileObjectMapper.selectPage(PageUtils.toPage(query), wrapper);
        return PageUtils.of(page, item -> FileObjectVO.of(item, resolveAccessUrl(item, false)));
    }

    /**
     * 根据文件 ID 获取文件详情，包含私有文件的临时访问链接
     *
     * @param fileId 文件 ID
     * @return 文件对象视图
     */
    public FileObjectVO getFile(Long fileId) {
        FileObject fileObject = fileObjectMapper.selectById(fileId);
        if (fileObject == null) {
            throw new BusinessException(FileApiCode.FILE_NOT_FOUND);
        }
        return FileObjectVO.of(fileObject, resolveAccessUrl(fileObject, true));
    }

    /**
     * 逻辑删除指定文件记录，物理对象交由后台任务延迟清理
     *
     * @param fileId 文件 ID
     */
    public void softDeleteFile(Long fileId) {
        FileObject fileObject = fileObjectMapper.selectById(fileId);
        if (fileObject == null) {
            throw new BusinessException(FileApiCode.FILE_NOT_FOUND);
        }
        // 已删除时直接返回，保证删除操作幂等
        if (FileStatus.DELETED == fileObject.getStatus()) {
            log.debug("文件已处于逻辑删除状态，跳过重复删除: fileId={}", fileId);
            return;
        }

        // 基于非删除状态执行乐观更新
        OffsetDateTime now = TimeUtils.utcNow();
        int updated = fileObjectMapper.update(null, new LambdaUpdateWrapper<FileObject>()
                .eq(FileObject::getId, fileId)
                .ne(FileObject::getStatus, FileStatus.DELETED)
                .set(FileObject::getStatus, FileStatus.DELETED)
                .set(FileObject::getDeletedAt, now)
                .set(FileObject::getUpdatedAt, now));
        if (updated > 0) {
            log.info("已逻辑删除文件记录，等待后台延迟物理清理: fileId={}, bucket={}, objectKey={}",
                    fileId, fileObject.getBucket(), fileObject.getObjectKey());
        } else {
            log.debug("并发逻辑删除已由其他请求完成: fileId={}", fileId);
        }
    }

    /**
     * 供内部服务查询单个文件数据传输对象
     *
     * @param fileId 文件 ID
     * @return 文件数据传输对象
     */
    public FileObjectDTO getInternalFile(Long fileId) {
        FileObject fileObject = fileObjectMapper.selectById(fileId);
        if (fileObject == null) {
            log.debug("内部查询目标文件不存在: fileId={}", fileId);
            throw new BusinessException(FileApiCode.FILE_NOT_FOUND);
        }
        return fileObject.toDTO(resolveAccessUrl(fileObject, false));
    }

    /**
     * 供内部服务批量查询文件数据传输对象列表
     *
     * @param fileIds 文件 ID 列表
     * @return 文件数据传输对象列表
     */
    public List<FileObjectDTO> batchGetInternalFiles(List<Long> fileIds) {
        if (fileIds == null || fileIds.isEmpty()) {
            return List.of();
        }
        // 对入参 ID 去重后批量查询
        List<Long> distinctIds = fileIds.stream().distinct().toList();

        List<FileObject> files = fileObjectMapper.selectByIds(distinctIds);
        return files.stream().map(item -> item.toDTO(resolveAccessUrl(item, false))).toList();
    }

    /**
     * 供内部服务批量校验并原子认领文件资产（任意一项不符合条件时整体拒绝）
     * 通过主键升序行锁与条件更新确保与未认领清理任务严格互斥
     *
     * @param items 待认领文件校验项列表
     * @return 已认领的文件数据传输对象列表
     */
    @Transactional(rollbackFor = Exception.class)
    public List<FileObjectDTO> batchClaimFiles(List<FileClaimItem> items) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }

        // 去重并按主键升序排列，避免并发批量认领交叉加锁引发死锁
        List<Long> distinctIds = items.stream()
                .map(FileClaimItem::fileId)
                .distinct()
                .sorted()
                .toList();

        List<FileObject> lockedFiles = fileObjectMapper.selectByIdsForUpdate(distinctIds);
        Map<Long, FileObject> fileMap = lockedFiles.stream()
                .collect(Collectors.toMap(FileObject::getId, Function.identity()));

        // 在行级排他锁保护下逐项核验存在性、可用状态及调用方前置断言
        for (FileClaimItem item : items) {
            FileObject file = fileMap.get(item.fileId());
            if (file == null) {
                log.debug("内部批量认领目标文件不存在: fileId={}", item.fileId());
                throw new BusinessException(FileApiCode.FILE_NOT_FOUND);
            }
            if (file.getStatus() != FileStatus.AVAILABLE) {
                log.warn("内部批量认领文件状态不可用: fileId={}, status={}", file.getId(), file.getStatus());
                throw new BusinessException(FileApiCode.FILE_INVALID_STATUS);
            }
            if (!matchesClaimItem(file, item)) {
                log.warn("内部批量认领文件不符合前置条件: fileId={}, expectedCategory={}, actualCategory={}, expectedVisibility={}, actualVisibility={}, expectedUploaderId={}, actualUploaderId={}, expectedUploaderType={}, actualUploaderType={}",
                        file.getId(), item.category(), file.getCategory(), item.visibility(), file.getVisibility(),
                        item.uploaderId(), file.getUploaderId(), item.uploaderType(), file.getUploaderType());
                throw new BusinessException(FileApiCode.FILE_INVALID_STATUS, "文件不符合认领条件");
            }
        }

        // 每次认领均刷新 bound_at 作为最新认领时间围栏，防止迟到的异步清理事件误删已重新绑定的资产
        OffsetDateTime now = TimeUtils.utcNow();
        fileObjectMapper.update(null, new LambdaUpdateWrapper<FileObject>()
                .in(FileObject::getId, distinctIds)
                .eq(FileObject::getStatus, FileStatus.AVAILABLE)
                .set(FileObject::getBoundAt, now)
                .set(FileObject::getUpdatedAt, now));
        lockedFiles.forEach(file -> file.setBoundAt(now));
        log.info("内部批量原子认领文件完成: claimedCount={}", distinctIds.size());

        return lockedFiles.stream().map(file -> file.toDTO(resolveAccessUrl(file, false))).toList();
    }

    /**
     * 批量逻辑删除文件
     *
     * @param fileIds 文件 ID 列表
     */
    public void batchSoftDeleteFiles(List<Long> fileIds) {
        if (fileIds == null || fileIds.isEmpty()) {
            return;
        }

        // 对文件 ID 去重
        List<Long> distinctIds = fileIds.stream().distinct().toList();
        OffsetDateTime now = TimeUtils.utcNow();

        // 批量更新未删除文件的状态与删除时间
        int updated = fileObjectMapper.update(null, new LambdaUpdateWrapper<FileObject>()
                .in(FileObject::getId, distinctIds)
                .ne(FileObject::getStatus, FileStatus.DELETED)
                .set(FileObject::getStatus, FileStatus.DELETED)
                .set(FileObject::getDeletedAt, now)
                .set(FileObject::getUpdatedAt, now));

        log.info("内部批量逻辑删除文件完成: requestedCount={}, updatedCount={}", distinctIds.size(), updated);
    }

    /**
     * 按清理请求时间戳围栏批量逻辑删除文件，跳过请求产生后已被重新认领的资产
     *
     * @param fileIds     文件 ID 列表
     * @param requestedAt 清理请求产生时间（为空时退化为无时间围栏的批量逻辑删除）
     */
    public void batchSoftDeleteFilesBefore(List<Long> fileIds, OffsetDateTime requestedAt) {
        if (fileIds == null || fileIds.isEmpty()) {
            return;
        }
        if (requestedAt == null) {
            batchSoftDeleteFiles(fileIds);
            return;
        }

        List<Long> distinctIds = fileIds.stream().distinct().toList();
        OffsetDateTime now = TimeUtils.utcNow();

        int updated = fileObjectMapper.update(null, new LambdaUpdateWrapper<FileObject>()
                .in(FileObject::getId, distinctIds)
                .ne(FileObject::getStatus, FileStatus.DELETED)
                .and(w -> w.isNull(FileObject::getBoundAt).or().le(FileObject::getBoundAt, requestedAt))
                .set(FileObject::getStatus, FileStatus.DELETED)
                .set(FileObject::getDeletedAt, now)
                .set(FileObject::getUpdatedAt, now));

        log.info("按时间围栏批量逻辑删除文件完成: requestedCount={}, updatedCount={}, requestedAt={}",
                distinctIds.size(), updated, requestedAt);
    }

    /**
     * 持久化已校验转正的新文件资产记录
     *
     * @param fileObject 待落库的文件对象实体
     * @return 落库后的文件对象实体
     */
    public FileObject createFile(FileObject fileObject) {
        try {
            fileObjectMapper.insert(fileObject);
            return fileObject;
        } catch (DuplicateKeyException ex) {
            log.warn("创建文件记录发生存储路径唯一键冲突: bucket={}, objectKey={}", fileObject.getBucket(), fileObject.getObjectKey(),
                    ex);
            throw new BusinessException(FileApiCode.FILE_INVALID_STATUS, "文件存储路径已存在");
        }
    }

    private boolean matchesClaimItem(FileObject file, FileClaimItem item) {
        if (item.category() != null && file.getCategory() != item.category()) {
            return false;
        }
        if (item.visibility() != null && file.getVisibility() != item.visibility()) {
            return false;
        }
        if (item.uploaderId() != null && !item.uploaderId().equals(file.getUploaderId())) {
            return false;
        }
        if (item.uploaderType() != null && file.getUploaderType() != item.uploaderType()) {
            return false;
        }
        return true;
    }

    private String resolveAccessUrl(FileObject fileObject, boolean includePrivateUrl) {
        return objectStorageService.resolveAccessUrl(
                fileObject.getStatus(),
                fileObject.getVisibility(),
                fileObject.getBucket(),
                fileObject.getObjectKey(),
                includePrivateUrl);
    }
}