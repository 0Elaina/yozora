package com.nep.yozora.user.oauth.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.user.oauth.model.UserOAuthIdentity;

@Mapper
public interface UserOAuthIdentityMapper extends BaseMapper<UserOAuthIdentity> {
}
