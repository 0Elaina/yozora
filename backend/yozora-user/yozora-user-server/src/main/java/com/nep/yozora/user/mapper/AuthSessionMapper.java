package com.nep.yozora.user.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.user.model.entity.AuthSession;

@Mapper
public interface AuthSessionMapper extends BaseMapper<AuthSession> {
}
