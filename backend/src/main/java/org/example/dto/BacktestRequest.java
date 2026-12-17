package org.example.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * 单股回测请求
 *
 * ⚠️ 单位约定：
 *   - stopLoss 为负数或 0，如 -5 表示跌 5% 止损
 *   - takeProfit 为正数或 0，如 10 表示涨 10% 止盈
 */
public class BacktestRequest {
    private String code;
    private String startDate;    // yyyy-MM-dd
    private String endDate;      // yyyy-MM-dd
    private double turnoverThreshold;   // 换手率阈值 (%)
    private double volumeFactor;        // 成交量大于5日均量倍数
    private double volumeRatioThreshold; // 量比阈值

    /** 止损（负数或 0），如 -5 表示跌 5% 止损 */
    @Max(value = 0, message = "stopLoss 必须 <= 0（止损为负数）")
    private double stopLoss;

    /** 止盈（正数或 0），如 10 表示涨 10% 止盈 */
    @Min(value = 0, message = "takeProfit 必须 >= 0（止盈为正数）")
    private double takeProfit;

    // ===== 🆕 大盘趋势过滤器 =====
    private boolean enableMarketFilter = false;      // 是否启用
    /** 大盘指数代码，默认沪深300。⚠️ 需带 sh 前缀，因为 history 表里存的是 sh000300 */
    private String marketIndexCode = "sh000300";

    // getters and setters
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getStartDate() { return startDate; }
    public void setStartDate(String startDate) { this.startDate = startDate; }
    public String getEndDate() { return endDate; }
    public void setEndDate(String endDate) { this.endDate = endDate; }
    public double getTurnoverThreshold() { return turnoverThreshold; }
    public void setTurnoverThreshold(double turnoverThreshold) { this.turnoverThreshold = turnoverThreshold; }
    public double getVolumeFactor() { return volumeFactor; }
    public void setVolumeFactor(double volumeFactor) { this.volumeFactor = volumeFactor; }
    public double getVolumeRatioThreshold() { return volumeRatioThreshold; }
    public void setVolumeRatioThreshold(double volumeRatioThreshold) { this.volumeRatioThreshold = volumeRatioThreshold; }
    public double getStopLoss() { return stopLoss; }
    public void setStopLoss(double stopLoss) { this.stopLoss = stopLoss; }
    public double getTakeProfit() { return takeProfit; }
    public void setTakeProfit(double takeProfit) { this.takeProfit = takeProfit; }

    // ===== 🆕 大盘过滤器 getter/setter =====
    public boolean isEnableMarketFilter() { return enableMarketFilter; }
    public void setEnableMarketFilter(boolean enableMarketFilter) { this.enableMarketFilter = enableMarketFilter; }
    public String getMarketIndexCode() { return marketIndexCode; }
    public void setMarketIndexCode(String marketIndexCode) { this.marketIndexCode = marketIndexCode; }
}