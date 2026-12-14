package com.nep.yozora.file.multipart.service;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.common.enums.FileType;
import com.nep.yozora.file.common.storage.MultipartStorageService;
import com.nep.yozora.file.common.storage.ObjectStorageService;
import com.nep.yozora.file.common.storage.model.PresignedPartResult;
import com.nep.yozora.file.common.storage.model.UploadedPartMeta;
import com.nep.yozora.file.common.utils.ObjectKeyUtils;
import com.nep.yozora.file.config.properties.FileProperties;
import com.nep.yozora.file.multipart.mapper.FileUploadSessionMapper;
import com.nep.yozora.file.multipart.model.dto.InitMultipartUploadRequest;
import com.nep.yozora.file.multipart.model.dto.PresignMultipartPartsRequest;
import com.nep.yozora.file.multipart.model.entity.FileUploadSession;
import com.nep.yozora.file.multipart.model.enums.UploadSessionStatus;
import com.nep.yozora.file.multipart.model.vo.InitMultipartUploadVO;
import com.nep.yozora.file.multipart.model.vo.MultipartSessionPartsVO;
import com.nep.yozora.file.multipart.model.vo.PresignedPartVO;
import com.nep.yozora.file.multipart.support.MultipartSessionSupport;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class MultipartUploadService {
    private final FileUploadSessionMapper fileUploadSessionMapper;
    private final MultipartStorageService multipartStorageService;
    private final ObjectStorageService objectStorageService;
    private final MultipartSessionSupport multipartSessionSupport;
    private final FileProperties fileProperties;

    /**
     * 初始化分片上传会话并持久化会话记录
     *
     * @param request     分片上传初始化请求参数
     * @param authAccount 当前认证账号信息
     * @return 初始化后的分片上传会话视图对象
     */
    public InitMultipartUploadVO initUpload(InitMultipartUploadRequest request, AuthAccount authAccount) {
        // 清洗原始文件名并解析对应的文件类型
        String originalName = ObjectKeyUtils.sanitizeOriginalName(request.originalName());
        FileType fileType = FileType.resolveForUpload(request.contentType(), originalName);

        // 校验文件大小是否超出分片上传允许的最大限制
        long maxFileSizeBytes = fileProperties.multipart().maxFileSize().toBytes();
        if (request.fileSize() > maxFileSizeBytes) {
            throw new BusinessException(FileApiCode.FILE_SIZE_EXCEEDED);
        }

        // 计算单个分片大小和总分片数
        int partSize = fileProperties.multipart().resolvePartSizeBytes(request.fileSize());
        int totalParts = Math.toIntExact(Math.ceilDiv(request.fileSize(), partSize));

        // 计算会话过期时间并确定目标存储桶
        OffsetDateTime now = TimeUtils.utcNow();
        OffsetDateTime expiresAt = now.plus(fileProperties.multipart().sessionExpire());
        String bucket = fileProperties.storage().privateBucket();

        // 生成与主键解耦的对象存储键名并在对象存储侧创建分片上传任务
        String objectKey = ObjectKeyUtils.generateObjectKey(fileType, now);
        String uploadId = multipartStorageService.createMultipartUpload(bucket, objectKey, fileType.getMimeType());

        // 组装分片上传会话实体属性
        FileUploadSession session = new FileUploadSession();
        session.setBucket(bucket);
        session.setObjectKey(objectKey);
        session.setOriginalName(originalName);
        session.setContentType(fileType.getMimeType());
        session.setFileSize(request.fileSize());
        session.setPartSize(partSize);
        session.setTotalParts(totalParts);
        session.setUploadId(uploadId);
        session.setStatus(UploadSessionStatus.INITIATED);
        session.setUploaderId(authAccount.accountId());
        session.setUploaderType(authAccount.accountType());
        session.setExpiresAt(expiresAt);

        // 持久化会话记录并在落库失败时静默中止远端分片任务
        try {
            fileUploadSessionMapper.insert(session);
        } catch (RuntimeException ex) {
            multipartSessionSupport.abortRemoteQuietly(session);
            throw ex;
        }

        log.info(
                "已初始化分片上传会话: sessionId={}, uploaderId={}, contentType={}, fileSize={}, partSize={}, totalParts={}, objectKey={}",
                session.getId(), authAccount.accountId(), fileType.getMimeType(), request.fileSize(), partSize,
                totalParts, objectKey);
        return InitMultipartUploadVO.of(session);
    }

    /**
     * 批量为指定分片上传会话生成分片预签名上传链接
     *
     * @param sessionId   分片上传会话标识
     * @param request     分片预签名申请请求参数
     * @param authAccount 当前认证账号信息
     * @return 分片预签名上传链接视图对象列表
     */
    public List<PresignedPartVO> presignParts(Long sessionId, PresignMultipartPartsRequest request,
            AuthAccount authAccount) {
        // 校验单次请求申请的分片数量是否超出上限
        int maxPerRequest = fileProperties.multipart().maxPresignPartsPerRequest();
        if (request.partNumbers().size() > maxPerRequest) {
            throw new BusinessException(FileApiCode.FILE_PART_INVALID, "单次最多申请 " + maxPerRequest + " 个分片上传链接");
        }

        // 获取有效会话并对申请的分片编号去重
        FileUploadSession session = requireActiveSession(sessionId, authAccount);
        List<Integer> distinctPartNumbers = request.partNumbers().stream().distinct().toList();

        // 先全量校验分片编号范围，避免越界前产生无效签名
        for (Integer partNumber : distinctPartNumbers) {
            if (partNumber < 1 || partNumber > session.getTotalParts()) {
                throw new BusinessException(FileApiCode.FILE_PART_INVALID, "分片编号超出有效范围: " + partNumber);
            }
        }

        // 批量生成分片预签名上传链接
        List<PresignedPartVO> presignedPartVOList = new ArrayList<>(distinctPartNumbers.size());
        for (Integer partNumber : distinctPartNumbers) {
            PresignedPartResult result = multipartStorageService.presignUploadPart(
                    session.getBucket(),
                    session.getObjectKey(),
                    session.getUploadId(),
                    partNumber);
            presignedPartVOList.add(PresignedPartVO.of(result));
        }
        return presignedPartVOList;
    }

    /**
     * 查询指定分片上传会话已上传的分片列表
     *
     * @param sessionId   分片上传会话标识
     * @param authAccount 当前认证账号信息
     * @return 包含会话信息与已上传分片列表的视图对象
     */
    public MultipartSessionPartsVO listParts(Long sessionId, AuthAccount authAccount) {
        // 校验并获取有效的分片上传会话
        FileUploadSession session = requireActiveSession(sessionId, authAccount);
        // 从对象存储查询该会话已上传的分片元数据
        List<UploadedPartMeta> uploadedPartMetas = multipartStorageService.listParts(
                session.getBucket(),
                session.getObjectKey(),
                session.getUploadId()).orElse(null);

        // 远端上传会话不存在时补查目标对象：已合并则保留会话供重试确认，未合并才收敛为已过期
        if (uploadedPartMetas == null) {
            if (objectStorageService.headObject(session.getBucket(), session.getObjectKey()).isPresent()) {
                log.warn("远端分片会话已不存在但目标对象已合并，保留会话等待重试合片确认: sessionId={}, bucket={}, objectKey={}",
                        sessionId, session.getBucket(), session.getObjectKey());
                throw new BusinessException(FileApiCode.FILE_INVALID_STATUS, "分片对象已合并待确认，请直接重试合片确认");
            }
            multipartSessionSupport.expireSession(session, false);
            throw new BusinessException(FileApiCode.FILE_UPLOAD_EXPIRED);
        }

        return MultipartSessionPartsVO.of(session, uploadedPartMetas);
    }

    /**
     * 中止分片上传会话并清理对象存储侧的未完成分片
     *
     * @param sessionId   分片上传会话标识
     * @param authAccount 当前认证账号信息
     */
    public void abortUpload(Long sessionId, AuthAccount authAccount) {
        // 校验会话存在性及当前账号的归属权
        FileUploadSession session = multipartSessionSupport.requireOwnedSession(sessionId, authAccount);
        // 会话已处于中止状态时直接幂等返回
        if (session.getStatus() == UploadSessionStatus.ABORTED) {
            log.debug("分片上传会话已中止，幂等返回: sessionId={}", sessionId);
            return;
        }

        // 校验会话是否处于允许中止的已初始化状态
        if (session.getStatus() != UploadSessionStatus.INITIATED) {
            log.warn("当前分片上传会话状态不允许中止: sessionId={}, status={}", sessionId, session.getStatus());
            throw new BusinessException(FileApiCode.FILE_INVALID_STATUS);
        }

        // 调用对象存储服务中止远端分片上传任务
        multipartStorageService.abortMultipartUpload(
                session.getBucket(),
                session.getObjectKey(),
                session.getUploadId());
        // 将本地会话状态 CAS 更新为已中止
        int updated = multipartSessionSupport.markTerminalStatus(
                sessionId,
                UploadSessionStatus.ABORTED,
                TimeUtils.utcNow());
        if (updated > 0) {
            log.info("已中止分片上传会话: sessionId={}, uploaderId={}, objectKey={}", sessionId, authAccount.accountId(),
                    session.getObjectKey());
            return;
        }

        // 更新未生效时回查最新状态以处理并发中止场景
        FileUploadSession latest = fileUploadSessionMapper.selectById(sessionId);
        if (latest != null && latest.getStatus() == UploadSessionStatus.ABORTED) {
            log.debug("并发中止分片上传会话已完成，幂等返回: sessionId={}", sessionId);
            return;
        }

        throw new BusinessException(FileApiCode.FILE_INVALID_STATUS);
    }

    private FileUploadSession requireActiveSession(Long sessionId, AuthAccount authAccount) {
        FileUploadSession session = multipartSessionSupport.requireOwnedSession(sessionId, authAccount);
        if (session.getStatus() == UploadSessionStatus.EXPIRED) {
            throw new BusinessException(FileApiCode.FILE_UPLOAD_EXPIRED);
        }

        if (session.getStatus() != UploadSessionStatus.INITIATED) {
            log.warn("当前分片上传会话状态不允许操作: sessionId={}, status={}", sessionId, session.getStatus());
            throw new BusinessException(FileApiCode.FILE_INVALID_STATUS);
        }

        if (session.isExpired(TimeUtils.utcNow())) {
            multipartSessionSupport.expireSession(session, true);
            throw new BusinessException(FileApiCode.FILE_UPLOAD_EXPIRED);
        }
        return session;
    }
}
