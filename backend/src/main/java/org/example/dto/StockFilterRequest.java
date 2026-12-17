package org.example.dto;

public class StockFilterRequest {
    // 技术面参数
    private Double minTurnover;
    private Double minVolumeRatio;
    private Double minAmount;
    private Double minChangePercent;
    private Double minAmplitude;
    private Double minMarketCap;
    private String sortBy;
    private String sortOrder;

    // 财务指标参数
    private Double minRoe;
    private Double minGrossMargin;
    private Double maxDebtToAssets;

    /**
     * 🆕 返回条数上限
     *   - 默认 100
     *   - 最大 6000（对应全市场股票数）
     */
    private Integer limit;

    // ----- 技术面 getter/setter -----
    public Double getMinTurnover() { return minTurnover; }
    public void setMinTurnover(Double minTurnover) { this.minTurnover = minTurnover; }

    public Double getMinVolumeRatio() { return minVolumeRatio; }
    public void setMinVolumeRatio(Double minVolumeRatio) { this.minVolumeRatio = minVolumeRatio; }

    public Double getMinAmount() { return minAmount; }
    public void setMinAmount(Double minAmount) { this.minAmount = minAmount; }

    public Double getMinChangePercent() { return minChangePercent; }
    public void setMinChangePercent(Double minChangePercent) { this.minChangePercent = minChangePercent; }

    public Double getMinAmplitude() { return minAmplitude; }
    public void setMinAmplitude(Double minAmplitude) { this.minAmplitude = minAmplitude; }

    public Double getMinMarketCap() { return minMarketCap; }
    public void setMinMarketCap(Double minMarketCap) { this.minMarketCap = minMarketCap; }

    public String getSortBy() { return sortBy; }
    public void setSortBy(String sortBy) { this.sortBy = sortBy; }

    public String getSortOrder() { return sortOrder; }
    public void setSortOrder(String sortOrder) { this.sortOrder = sortOrder; }

    // ----- 财务指标 getter/setter -----
    public Double getMinRoe() { return minRoe; }
    public void setMinRoe(Double minRoe) { this.minRoe = minRoe; }

    public Double getMinGrossMargin() { return minGrossMargin; }
    public void setMinGrossMargin(Double minGrossMargin) { this.minGrossMargin = minGrossMargin; }

    public Double getMaxDebtToAssets() { return maxDebtToAssets; }
    public void setMaxDebtToAssets(Double maxDebtToAssets) { this.maxDebtToAssets = maxDebtToAssets; }

    // ----- 🆕 limit getter/setter -----
    public Integer getLimit() { return limit; }
    public void setLimit(Integer limit) { this.limit = limit; }
}