package com.nep.yozora.user.model.dto;

import com.nep.yozora.common.core.request.PageQuery;
import com.nep.yozora.user.api.model.enums.AccountStatus;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 管理端普通用户分页查询参数
 */
@Getter
@Setter
public class UserPageQuery extends PageQuery {
    private AccountStatus status;

    @Size(max = 100, message = "关键词长度不能超过 100 个字符")
    private String keyword;
}
