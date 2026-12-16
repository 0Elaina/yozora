package com.nep.yozora.file.job.mapper;

import java.time.OffsetDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.file.job.model.entity.FileProcessJob;

/**
 * 文件异步处理任务持久层接口
 */
@Mapper
public interface FileProcessJobMapper extends BaseMapper<FileProcessJob> {

    /**
     * 原子抢占待处理任务并返回最新任务快照（基于 PostgreSQL UPDATE ... RETURNING 单次往返）
     * 仅当任务处于 PENDING 且未逻辑删除时切换为 PROCESSING、累加尝试次数并回写开始时间
     *
     * @param id  任务主键 ID
     * @param now 当前 UTC 时间
     * @return 抢占成功返回更新后的任务记录；已被其他消费者抢占、非待处理或已删除时返回 null
     */
    FileProcessJob claimForProcessing(
            @Param("id") Long id,
            @Param("now") OffsetDateTime now);

    /**
     * 批量将超时卡死的处理中任务原子收敛为失败终态并返回实际更新的任务摘要
     *
     * @param deadline     开始时间早于该截止阈值的任务视为卡死
     * @param errorMessage 失败摘要文案
     * @param now          当前 UTC 时间
     * @param limit        单次最大恢复条数
     * @return 实际被标记为失败的任务列表（含 id、jobType、sourceFileId）
     */
    List<FileProcessJob> failStaleProcessingJobs(
            @Param("deadline") OffsetDateTime deadline,
            @Param("errorMessage") String errorMessage,
            @Param("now") OffsetDateTime now,
            @Param("limit") int limit);
}
