package com.nep.yozora.file.asset.mapper;

import java.time.OffsetDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.file.asset.model.entity.FileObject;

@Mapper
public interface FileObjectMapper extends BaseMapper<FileObject> {

    /**
     * 按主键升序加行级排他锁批量查询文件记录（用于并发认领防死锁与互斥校验）
     *
     * @param ids 去重后的文件主键 ID 列表
     * @return 加锁后的文件对象列表
     */
    List<FileObject> selectByIdsForUpdate(@Param("ids") List<Long> ids);

    /**
     * 批量将已超过上传有效期的文件记录更新为过期状态
     *
     * @param now   当前时间
     * @param limit 单次最大处理条数
     * @return 更新成功的记录数
     */
    int expireTimeoutUploads(
            @Param("now") OffsetDateTime now,
            @Param("limit") int limit);

    /**
     * 批量逻辑删除超过宽限期仍未被业务认领的可用文件（与认领操作保持条件更新互斥）
     *
     * @param deadline 未认领超时截止时间
     * @param now      当前时间
     * @param limit    单次最大处理条数
     * @return 更新成功的记录数
     */
    int softDeleteUnboundFiles(
            @Param("deadline") OffsetDateTime deadline,
            @Param("now") OffsetDateTime now,
            @Param("limit") int limit);

}
