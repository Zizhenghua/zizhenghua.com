package org.example.util;

/**
 * DTO 单位转换工具
 *
 * 背景：
 *   数据库里同一个业务含义的字段，在不同表里的单位不一致。
 *   这个类负责把「数据库原始值」转成「API 统一口径」。
 *
 * 当前约定：
 *   - history.turnover          是小数（0.0061 = 0.61%）
 *   - realtime."换手率"         是百分数（0.61 = 0.61%）
 *   - daily_basic.total_mv      是万元（1598229 = 159.8 亿）
 *   - realtime."总市值"         是亿元（15982.29 = 1.6 万亿）
 *
 *   所有对外 API 统一：
 *     - turnover  → 百分数
 *     - marketCap → 亿元
 */
public final class DtoConverter {

    private DtoConverter() {
        // 工具类，禁止实例化
    }

    // ============================================================
    // turnover：小数 ↔ 百分数
    // ============================================================

    /**
     * 小数 → 百分数
     *
     * 用于 history.turnover 这类「小数形式」的比率字段。
     *
     * 示例：
     *   decimalToPct(0.0061) → 0.61
     *   decimalToPct(0.28)   → 28.0
     *   decimalToPct(null)   → null
     *   decimalToPct(NaN)    → null
     *
     * @param v 小数形式的比率（可为 null）
     * @return 百分数，null 或 NaN 返回 null
     */
    public static Double decimalToPct(Double v) {
        if (v == null || v.isNaN() || v.isInfinite()) {
            return null;
        }
        return v * 100.0;
    }

    /**
     * 百分数 → 百分数（原样返回，只做 null / NaN 清理）
     *
     * 用于 realtime."换手率" 这类「已经是百分数」的字段。
     * 存在这个方法的目的是：让 API 层的意图明确，
     * 看到这个方法就知道「这个字段已经是百分数，不需要转换」。
     *
     * @param v 百分数形式的值（可为 null）
     * @return 百分数，null 或 NaN 返回 null
     */
    public static Double pctAsIs(Double v) {
        if (v == null || v.isNaN() || v.isInfinite()) {
            return null;
        }
        return v;
    }

    // ============================================================
    // marketCap：万元 ↔ 亿元
    // ============================================================

    /**
     * 万元 → 亿元
     *
     * 用于 daily_basic.total_mv 这类「万元形式」的市值字段。
     *
     * 示例：
     *   wanToYi(1598229)   → 159.8229
     *   wanToYi(159822900) → 15982.29
     *   wanToYi(null)      → null
     *   wanToYi(NaN)       → null
     *
     * @param v 万元形式的市值（可为 null）
     * @return 亿元，null 或 NaN 返回 null
     */
    public static Double wanToYi(Double v) {
        if (v == null || v.isNaN() || v.isInfinite()) {
            return null;
        }
        return v / 10000.0;
    }

    /**
     * 亿元 → 亿元（原样返回，只做 null / NaN 清理）
     *
     * 用于 realtime."总市值" 这类「已经是亿元」的字段。
     * 存在这个方法的目的是：让 API 层的意图明确，
     * 看到这个方法就知道「这个字段已经是亿元，不需要转换」。
     *
     * @param v 亿元形式的值（可为 null）
     * @return 亿元，null 或 NaN 返回 null
     */
    public static Double yiAsIs(Double v) {
        if (v == null || v.isNaN() || v.isInfinite()) {
            return null;
        }
        return v;
    }
}