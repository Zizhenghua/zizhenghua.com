package org.example.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;

import java.util.List;

/**
 * 参数自动寻优请求
 *
 * ⚠️ 单位约定：
 *   - stopLoss 为负数或 0，如 -5 表示跌 5% 止损
 *   - takeProfit 为正数或 0，如 10 表示涨 10% 止盈
 */
public class AutoTuneRequest {
    private List<String> codes;
    private String startDate;
    private String endDate;
    private String strategyType;
    private double positionRatio;

    /** 止损下限（负数），如 -10 表示跌 10% */
    @Max(value = 0, message = "minStopLoss 必须 <= 0（止损为负数）")
    private double minStopLoss;

    /** 止损上限（负数或 0），如 0 表示不止损 */
    @Max(value = 0, message = "maxStopLoss 必须 <= 0（止损为负数）")
    private double maxStopLoss;

    /** 止损步长（正数） */
    @Positive(message = "stepStopLoss 必须 > 0")
    private double stepStopLoss;

    /** 止盈下限（正数或 0），如 0 表示不止盈 */
    @Min(value = 0, message = "minTakeProfit 必须 >= 0（止盈为正数）")
    private double minTakeProfit;

    /** 止盈上限（正数），如 20 表示涨 20% 止盈 */
    @Min(value = 0, message = "maxTakeProfit 必须 >= 0（止盈为正数）")
    private double maxTakeProfit;

    /** 止盈步长（正数） */
    @Positive(message = "stepTakeProfit 必须 > 0")
    private double stepTakeProfit;

    private String optimizeTarget;

    // ----- getters and setters -----
    public List<String> getCodes() {
        return codes;
    }

    public void setCodes(List<String> codes) {
        this.codes = codes;
    }

    public String getStartDate() {
        return startDate;
    }

    public void setStartDate(String startDate) {
        this.startDate = startDate;
    }

    public String getEndDate() {
        return endDate;
    }

    public void setEndDate(String endDate) {
        this.endDate = endDate;
    }

    public String getStrategyType() {
        return strategyType;
    }

    public void setStrategyType(String strategyType) {
        this.strategyType = strategyType;
    }

    public double getPositionRatio() {
        return positionRatio;
    }

    public void setPositionRatio(double positionRatio) {
        this.positionRatio = positionRatio;
    }

    public double getMinStopLoss() {
        return minStopLoss;
    }

    public void setMinStopLoss(double minStopLoss) {
        this.minStopLoss = minStopLoss;
    }

    public double getMaxStopLoss() {
        return maxStopLoss;
    }

    public void setMaxStopLoss(double maxStopLoss) {
        this.maxStopLoss = maxStopLoss;
    }

    public double getStepStopLoss() {
        return stepStopLoss;
    }

    public void setStepStopLoss(double stepStopLoss) {
        this.stepStopLoss = stepStopLoss;
    }

    public double getMinTakeProfit() {
        return minTakeProfit;
    }

    public void setMinTakeProfit(double minTakeProfit) {
        this.minTakeProfit = minTakeProfit;
    }

    public double getMaxTakeProfit() {
        return maxTakeProfit;
    }

    public void setMaxTakeProfit(double maxTakeProfit) {
        this.maxTakeProfit = maxTakeProfit;
    }

    public double getStepTakeProfit() {
        return stepTakeProfit;
    }

    public void setStepTakeProfit(double stepTakeProfit) {
        this.stepTakeProfit = stepTakeProfit;
    }

    public String getOptimizeTarget() {
        return optimizeTarget;
    }

    public void setOptimizeTarget(String optimizeTarget) {
        this.optimizeTarget = optimizeTarget;
    }
}