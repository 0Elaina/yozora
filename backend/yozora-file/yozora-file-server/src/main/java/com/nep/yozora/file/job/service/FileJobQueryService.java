package com.nep.yozora.file.job.service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.common.mybatis.utils.PageUtils;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.api.model.dto.FileJobDTO;
import com.nep.yozora.file.api.model.dto.VideoHlsResultDTO;
import com.nep.yozora.file.asset.mapper.FileObjectMapper;
import com.nep.yozora.file.asset.model.entity.FileObject;
import com.nep.yozora.file.config.properties.FileProperties;
import com.nep.yozora.file.job.mapper.FileProcessJobMapper;
import com.nep.yozora.file.job.model.dto.FileJobQuery;
import com.nep.yozora.file.job.model.entity.FileProcessJob;
import com.nep.yozora.file.job.model.vo.FileJobDetailVO;
import com.nep.yozora.file.job.model.vo.FileJobResultVO;
import com.nep.yozora.file.job.model.vo.FileJobVO;
import com.nep.yozora.file.job.model.vo.VideoHlsResultVO;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class FileJobQueryService {
    private final FileProcessJobMapper fileProcessJobMapper;
    private final FileObjectMapper fileObjectMapper;
    private final FileProperties fileProperties;

    /**
     * 根据任务主键查询文件处理任务详情
     * 自动过滤已软删除的记录，任务不存在时抛出业务异常
     *
     * @param jobId 文件处理任务主键标识
     * @return 文件处理任务详情传输对象
     */
    public FileJobDTO getJob(Long jobId) {
        // 查询任务记录并校验是否有效且未被软删除
        FileProcessJob job = fileProcessJobMapper.selectById(jobId);
        if (job == null || job.getDeletedAt() != null) {
            throw new BusinessException(FileApiCode.FILE_JOB_NOT_FOUND);
        }
        return job.toDTO();
    }

    /**
     * 按任务主键列表批量查询未删除的文件处理任务
     * 自动去重并跳过不存在或已软删除的记录
     *
     * @param jobIds 文件处理任务主键列表
     * @return 文件处理任务传输对象列表
     */
    public List<FileJobDTO> batchGetJobs(List<Long> jobIds) {
        if (jobIds == null || jobIds.isEmpty()) {
            return List.of();
        }
        List<Long> distinctIds = jobIds.stream().distinct().toList();
        return fileProcessJobMapper.selectList(new LambdaQueryWrapper<FileProcessJob>()
                .in(FileProcessJob::getId, distinctIds)
                .isNull(FileProcessJob::getDeletedAt))
                .stream()
                .map(FileProcessJob::toDTO)
                .toList();
    }

    /**
     * 分页查询文件处理任务列表并关联填充源文件原始名称
     * 支持按任务状态、任务类型及源文件标识过滤，默认按创建时间与主键倒序排列
     *
     * @param query 分页及多条件查询参数
     * @return 包含源文件原始名称的任务分页视图结果
     */
    public PageResult<FileJobVO> pageJobs(FileJobQuery query) {
        // 组装未软删除任务的动态过滤条件及倒序排序规则
        LambdaQueryWrapper<FileProcessJob> wrapper = new LambdaQueryWrapper<FileProcessJob>()
                .isNull(FileProcessJob::getDeletedAt)
                .eq(query.getStatus() != null, FileProcessJob::getStatus, query.getStatus())
                .eq(query.getJobType() != null, FileProcessJob::getJobType, query.getJobType())
                .eq(query.getSourceFileId() != null, FileProcessJob::getSourceFileId, query.getSourceFileId())
                .orderByDesc(FileProcessJob::getCreatedAt)
                .orderByDesc(FileProcessJob::getId);

        // 执行分页查询获取当前页任务记录
        Page<FileProcessJob> page = fileProcessJobMapper.selectPage(PageUtils.toPage(query), wrapper);

        // 提取去重后的源文件主键集合以批量查询原始文件名
        List<Long> sourceFileIds = page.getRecords().stream()
                .map(FileProcessJob::getSourceFileId)
                .distinct()
                .toList();

        // 批量构建源文件主键到原始文件名的映射，避免循环查询数据库
        Map<Long, String> originalNameMap = sourceFileIds.isEmpty()
                ? Map.of()
                : fileObjectMapper.selectList(new LambdaQueryWrapper<FileObject>()
                        .select(FileObject::getId, FileObject::getOriginalName)
                        .in(FileObject::getId, sourceFileIds))
                        .stream()
                        .collect(Collectors.toMap(FileObject::getId, FileObject::getOriginalName));

        // 转换为分页视图对象并回填对应的源文件原始名称
        return PageUtils.of(page, job -> FileJobVO.of(
                job,
                originalNameMap.get(job.getSourceFileId())));
    }

    /**
     * 查询文件处理任务的完整详情视图
     * 校验任务有效性后补充源文件原始名称，并将结构化处理结果转换为前端展示视图
     *
     * @param jobId 文件处理任务主键标识
     * @return 包含源文件名称与处理结果视图的任务详情对象
     */
    public FileJobDetailVO getJobDetail(Long jobId) {
        // 查询任务记录并校验是否存在或已被软删除
        FileProcessJob job = fileProcessJobMapper.selectById(jobId);
        if (job == null || job.getDeletedAt() != null) {
            throw new BusinessException(FileApiCode.FILE_JOB_NOT_FOUND);
        }

        // 仅查询源文件原始名称字段以减少不必要的列读取
        FileObject sourceFile = fileObjectMapper.selectOne(new LambdaQueryWrapper<FileObject>()
                .select(FileObject::getOriginalName)
                .eq(FileObject::getId, job.getSourceFileId()));

        String sourceOriginalName = sourceFile != null ? sourceFile.getOriginalName() : null;

        // 按任务结果的具体类型映射为对应的前端展示视图对象
        FileJobResultVO resultVO = switch (job.getResult()) {
            case null -> null;
            case VideoHlsResultDTO hlsResult -> VideoHlsResultVO.of(
                    hlsResult,
                    fileProperties.storage());
        };

        // 组装并返回完整任务详情视图
        return FileJobDetailVO.of(job, sourceOriginalName, resultVO);
    }
}