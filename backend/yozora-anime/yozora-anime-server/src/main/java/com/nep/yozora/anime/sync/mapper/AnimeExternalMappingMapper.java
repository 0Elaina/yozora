package com.nep.yozora.anime.sync.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.anime.sync.model.entity.AnimeExternalMapping;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;

@Mapper
public interface AnimeExternalMappingMapper extends BaseMapper<AnimeExternalMapping> {

    /**
     * 行锁查询单条外部源映射记录（供同步写入事务校验映射未被解绑或换绑）
     */
    AnimeExternalMapping selectByIdForUpdate(@Param("id") Long id);

    /**
     * 同库联表筛选开启自动追更且所属番剧未删、仍处于未开播或连载中的映射记录，按最久未同步排序并限制批次
     */
    List<AnimeExternalMapping> selectScheduledSyncTargets(
            @Param("source") ExternalSource source,
            @Param("limit") int limit);
}
