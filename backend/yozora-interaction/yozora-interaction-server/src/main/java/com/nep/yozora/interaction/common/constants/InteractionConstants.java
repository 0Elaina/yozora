package com.nep.yozora.interaction.common.constants;

/**
 * 互动服务跨子域公共常量
 */
public final class InteractionConstants {

    private InteractionConstants() {
    }

    /** 下游内部批量查询接口单次最大 ID 数量（对齐 user/anime 内部查询契约） */
    public static final int INTERNAL_BATCH_QUERY_MAX_SIZE = 100;
}
