package org.example.service.backtest;

public class Bar {
    public String date;
    public double open;
    public double close;
    public double high;
    public double low;
    public double volume;

    // 🆕 涨跌停/停牌处理
    public double prevClose = 0;        // 昨收价（用于判断涨跌停）
    public boolean isLimitUp = false;   // 是否涨停
    public boolean isLimitDown = false; // 是否跌停
    public boolean isSuspended = false; // 是否停牌
}