package org.example.dto;

import lombok.Data;

@Data
public class StockFactorScore {
    private String code;
    private String name;
    private double totalScore;
    private Double latestPrice;
    private Double changePercent;
    private Double roe;
    private Double grossProfitMargin;
    private Double debtToAssets;

    public StockFactorScore(String code, String name, double totalScore,
                            Double latestPrice, Double changePercent,
                            Double roe, Double grossProfitMargin, Double debtToAssets) {
        this.code = code;
        this.name = name;
        this.totalScore = totalScore;
        this.latestPrice = latestPrice;
        this.changePercent = changePercent;
        this.roe = roe;
        this.grossProfitMargin = grossProfitMargin;
        this.debtToAssets = debtToAssets;
    }
}