package com.nep.yozora.interaction.favorite.mapper;

import java.time.OffsetDateTime;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.interaction.favorite.model.entity.UserFavorite;

@Mapper
public interface UserFavoriteMapper extends BaseMapper<UserFavorite> {

    /**
     * 幂等插入用户番剧收藏记录，已存在时忽略冲突并返回 0
     *
     * @param id        雪花主键 ID
     * @param userId    用户 ID
     * @param animeId   番剧 ID
     * @param createdAt 收藏时间 (UTC)
     * @return 实际插入行数（1 表示新收藏，0 表示已收藏）
     */
    int insertIgnore(
            @Param("id") Long id,
            @Param("userId") Long userId,
            @Param("animeId") Long animeId,
            @Param("createdAt") OffsetDateTime createdAt);
}
