package org.example.dto;

import org.example.service.backtest.TradeSimulator;

import java.util.List;

public class MultiBacktestResult {
    private List<SingleBacktestResult> results;
    private Summary summary;

    private List<String> dates;
    private List<Double> strategyValues;
    private List<Double> holdValues;
    private List<Double> benchmarkShValues;
    private List<Double> benchmarkZz500Values;

    public List<SingleBacktestResult> getResults() { return results; }
    public void setResults(List<SingleBacktestResult> results) { this.results = results; }
    public Summary getSummary() { return summary; }
    public void setSummary(Summary summary) { this.summary = summary; }

    public List<String> getDates() { return dates; }
    public void setDates(List<String> dates) { this.dates = dates; }
    public List<Double> getStrategyValues() { return strategyValues; }
    public void setStrategyValues(List<Double> strategyValues) { this.strategyValues = strategyValues; }
    public List<Double> getHoldValues() { return holdValues; }
    public void setHoldValues(List<Double> holdValues) { this.holdValues = holdValues; }
    public List<Double> getBenchmarkShValues() { return benchmarkShValues; }
    public void setBenchmarkShValues(List<Double> benchmarkShValues) { this.benchmarkShValues = benchmarkShValues; }
    public List<Double> getBenchmarkZz500Values() { return benchmarkZz500Values; }
    public void setBenchmarkZz500Values(List<Double> benchmarkZz500Values) { this.benchmarkZz500Values = benchmarkZz500Values; }

    public static class SingleBacktestResult {
        private String code;
        private String name;
        private double strategyReturn;
        private double holdReturn;
        private double cagr;
        private double maxDrawdown;
        private int tradeCount;
        private double winRate;

        private List<TradeRecord> trades;
        private List<TradeSimulator.SignalPoint> signals;

        // 🆕 风险调整指标
        private double sharpe;
        private double sortino;
        private double calmar;
        private double profitLossRatio;
        private double annualVolatility;
        private double downsideVolatility;

        public String getCode() { return code; }
        public void setCode(String code) { this.code = code; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public double getStrategyReturn() { return strategyReturn; }
        public void setStrategyReturn(double strategyReturn) { this.strategyReturn = strategyReturn; }
        public double getHoldReturn() { return holdReturn; }
        public void setHoldReturn(double holdReturn) { this.holdReturn = holdReturn; }
        public double getCagr() { return cagr; }
        public void setCagr(double cagr) { this.cagr = cagr; }
        public double getMaxDrawdown() { return maxDrawdown; }
        public void setMaxDrawdown(double maxDrawdown) { this.maxDrawdown = maxDrawdown; }
        public int getTradeCount() { return tradeCount; }
        public void setTradeCount(int tradeCount) { this.tradeCount = tradeCount; }
        public double getWinRate() { return winRate; }
        public void setWinRate(double winRate) { this.winRate = winRate; }

        public List<TradeRecord> getTrades() { return trades; }
        public void setTrades(List<TradeRecord> trades) { this.trades = trades; }

        public List<TradeSimulator.SignalPoint> getSignals() { return signals; }
        public void setSignals(List<TradeSimulator.SignalPoint> signals) { this.signals = signals; }

        public double getSharpe() { return sharpe; }
        public void setSharpe(double sharpe) { this.sharpe = sharpe; }
        public double getSortino() { return sortino; }
        public void setSortino(double sortino) { this.sortino = sortino; }
        public double getCalmar() { return calmar; }
        public void setCalmar(double calmar) { this.calmar = calmar; }
        public double getProfitLossRatio() { return profitLossRatio; }
        public void setProfitLossRatio(double profitLossRatio) { this.profitLossRatio = profitLossRatio; }
        public double getAnnualVolatility() { return annualVolatility; }
        public void setAnnualVolatility(double annualVolatility) { this.annualVolatility = annualVolatility; }
        public double getDownsideVolatility() { return downsideVolatility; }
        public void setDownsideVolatility(double downsideVolatility) { this.downsideVolatility = downsideVolatility; }
    }

    public static class Summary {
        private String bestStock;
        private double bestReturn;
        private String worstStock;
        private double worstReturn;
        private double avgReturn;
        private double avgWinRate;

        public String getBestStock() { return bestStock; }
        public void setBestStock(String bestStock) { this.bestStock = bestStock; }
        public double getBestReturn() { return bestReturn; }
        public void setBestReturn(double bestReturn) { this.bestReturn = bestReturn; }
        public String getWorstStock() { return worstStock; }
        public void setWorstStock(String worstStock) { this.worstStock = worstStock; }
        public double getWorstReturn() { return worstReturn; }
        public void setWorstReturn(double worstReturn) { this.worstReturn = worstReturn; }
        public double getAvgReturn() { return avgReturn; }
        public void setAvgReturn(double avgReturn) { this.avgReturn = avgReturn; }
        public double getAvgWinRate() { return avgWinRate; }
        public void setAvgWinRate(double avgWinRate) { this.avgWinRate = avgWinRate; }
    }
}