package com.nep.yozora.common.mq.constants;

public final class MqDeadLetterConstants {
    private MqDeadLetterConstants() {
    }

    public static final String DEAD_LETTER_EXCHANGE = "yozora.dlx";
    public static final String DEAD_LETTER_QUEUE_SUFFIX = ".dlq";
}
