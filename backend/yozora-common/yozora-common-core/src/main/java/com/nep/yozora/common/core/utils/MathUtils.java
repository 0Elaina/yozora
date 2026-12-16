package com.nep.yozora.common.core.utils;

public final class MathUtils {

    private MathUtils() {
    }

    /**
     * 将整数按指定方向对齐至不小于最小下限的偶数
     * 按位与 ~1（即 -2）清除最低位二进制 1，向上对齐时奇数进位，向下对齐时奇数舍去
     *
     * @param value   待对齐整数
     * @param minEven 允许返回的最小偶数下限
     * @param roundUp 是否向上对齐，true 为向上对齐，false 为向下对齐
     * @return 对齐后的偶数结果
     */
    public static int alignEven(int value, int minEven, boolean roundUp) {
        // 校验最小下限必须为偶数
        if (minEven % 2 != 0) {
            throw new IllegalArgumentException("最小下限必须为偶数: " + minEven);
        }
        // 按指定方向清除最低位以对齐到相邻偶数
        int aligned = roundUp ? (value + 1) & ~1 : value & ~1;
        // 保证结果不小于最小偶数下限
        return Math.max(minEven, aligned);
    }
}
