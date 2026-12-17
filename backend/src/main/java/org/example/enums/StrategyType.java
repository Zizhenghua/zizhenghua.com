package org.example.enums;

public enum StrategyType {
    MA_CROSS("均线金叉", "5日均线上穿20日均线买入，下穿卖出"),
    MACD("MACD金叉", "DIFF上穿DEA买入，下穿卖出"),
    RSI("RSI超卖超买", "RSI<30买入，>70卖出"),
    BOLLINGER("布林带", "触及下轨买入，触及上轨卖出"),
    KDJ("KDJ金叉", "K上穿D买入，K下穿D卖出"),
    VOLUME_BREAKOUT("放量突破", "成交量>5日均量*1.5且涨幅>3%买入");

    private final String name;
    private final String description;

    StrategyType(String name, String description) {
        this.name = name;
        this.description = description;
    }

    public String getName() { return name; }
    public String getDescription() { return description; }
}