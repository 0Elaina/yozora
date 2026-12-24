package com.nep.yozora.common.outbox.model;

/**
 * Outbox 事件投递状态
 */
public enum OutboxStatus {
    /**
     * 待投递（含重试等待）
     */
    PENDING,
    /**
     * 已获 Broker 确认投递成功
     */
    SENT,
    /**
     * 达到最大重试上限，进入死信滞留态
     */
    DEAD
}
