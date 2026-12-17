package org.example.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.util.List;

/**
 * 多股票回测请求
 *
 * ⚠️ 单位约定：
 *   - stopLoss 为负数或 0，如 -5 表示跌 5% 止损
 *   - takeProfit 为正数或 0，如 10 表示涨 10% 止盈
 */
public class MultiBacktestRequest {
    private List<String> codes;
    private String startDate;
    private String endDate;

    // 多因子组合
    private List<String> strategyTypes;  // 例如 ["MA_CROSS", "RSI"]
    private String combinationMode;      // "AND" 或 "OR"

    // 仓位与风控
    private double positionRatio;        // 单次投入比例 0~1

    /** 止损（负数或 0），如 -5 表示跌 5% 止损 */
    @Max(value = 0, message = "stopLoss 必须 <= 0（止损为负数）")
    private double stopLoss;

    /** 止盈（正数或 0），如 10 表示涨 10% 止盈 */
    @Min(value = 0, message = "takeProfit 必须 >= 0（止盈为正数）")
    private double takeProfit;

    private double initialCapital;

    // ===== 大盘趋势过滤器 =====
    private boolean enableMarketFilter = false;      // 是否启用
    /** 大盘指数代码，默认沪深300。⚠️ 需带 sh 前缀，因为 history 表里存的是 sh000300 */
    private String marketIndexCode = "sh000300";

    // ===== 交易成本参数（用户可动态调整） =====
    private Double commissionRate = 0.0003;   // 手续费率，默认 0.03%
    private Double slippage = 0.001;          // 滑点，默认 0.1%
    private Double stampTax = 0.001;          // 印花税率（仅卖出），默认 0.1%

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

    public List<String> getStrategyTypes() {
        return strategyTypes;
    }

    public void setStrategyTypes(List<String> strategyTypes) {
        this.strategyTypes = strategyTypes;
    }

    public String getCombinationMode() {
        return combinationMode;
    }

    public void setCombinationMode(String combinationMode) {
        this.combinationMode = combinationMode;
    }

    public double getPositionRatio() {
        return positionRatio;
    }

    public void setPositionRatio(double positionRatio) {
        this.positionRatio = positionRatio;
    }

    public double getStopLoss() {
        return stopLoss;
    }

    public void setStopLoss(double stopLoss) {
        this.stopLoss = stopLoss;
    }

    public double getTakeProfit() {
        return takeProfit;
    }

    public void setTakeProfit(double takeProfit) {
        this.takeProfit = takeProfit;
    }

    public double getInitialCapital() {
        return initialCapital;
    }

    public void setInitialCapital(double initialCapital) {
        this.initialCapital = initialCapital;
    }

    // ===== 大盘过滤器 getter/setter =====
    public boolean isEnableMarketFilter() {
        return enableMarketFilter;
    }

    public void setEnableMarketFilter(boolean enableMarketFilter) {
        this.enableMarketFilter = enableMarketFilter;
    }

    public String getMarketIndexCode() {
        return marketIndexCode;
    }

    public void setMarketIndexCode(String marketIndexCode) {
        this.marketIndexCode = marketIndexCode;
    }

    // ===== 交易成本 getter/setter（加空值兜底） =====
    public Double getCommissionRate() {
        return commissionRate == null ? 0.0003 : commissionRate;
    }

    public void setCommissionRate(Double commissionRate) {
        this.commissionRate = commissionRate;
    }

    public Double getSlippage() {
        return slippage == null ? 0.001 : slippage;
    }

    public void setSlippage(Double slippage) {
        this.slippage = slippage;
    }

    public Double getStampTax() {
        return stampTax == null ? 0.001 : stampTax;
    }

    public void setStampTax(Double stampTax) {
        this.stampTax = stampTax;
    }
}