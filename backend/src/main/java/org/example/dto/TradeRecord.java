package org.example.dto;

public class TradeRecord {
    private String buyDate;
    private String sellDate;
    private double buyPrice;
    private double sellPrice;
    private double profitPercent;
    private int holdingDays;

    // getters and setters
    public String getBuyDate() { return buyDate; }
    public void setBuyDate(String buyDate) { this.buyDate = buyDate; }
    public String getSellDate() { return sellDate; }
    public void setSellDate(String sellDate) { this.sellDate = sellDate; }
    public double getBuyPrice() { return buyPrice; }
    public void setBuyPrice(double buyPrice) { this.buyPrice = buyPrice; }
    public double getSellPrice() { return sellPrice; }
    public void setSellPrice(double sellPrice) { this.sellPrice = sellPrice; }
    public double getProfitPercent() { return profitPercent; }
    public void setProfitPercent(double profitPercent) { this.profitPercent = profitPercent; }
    public int getHoldingDays() { return holdingDays; }
    public void setHoldingDays(int holdingDays) { this.holdingDays = holdingDays; }
}