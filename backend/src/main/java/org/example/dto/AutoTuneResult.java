package org.example.dto;

import java.util.List;

public class AutoTuneResult {
    private TuneResult best;
    private List<TuneResult> allResults;

    public TuneResult getBest() { return best; }
    public void setBest(TuneResult best) { this.best = best; }

    public List<TuneResult> getAllResults() { return allResults; }
    public void setAllResults(List<TuneResult> allResults) { this.allResults = allResults; }

    public static class TuneResult {
        private double stopLoss;
        private double takeProfit;
        private double strategyReturn;
        private double winRate;
        private double maxDrawdown;
        private int tradeCount;

        public double getStopLoss() { return stopLoss; }
        public void setStopLoss(double stopLoss) { this.stopLoss = stopLoss; }

        public double getTakeProfit() { return takeProfit; }
        public void setTakeProfit(double takeProfit) { this.takeProfit = takeProfit; }

        public double getStrategyReturn() { return strategyReturn; }
        public void setStrategyReturn(double strategyReturn) { this.strategyReturn = strategyReturn; }

        public double getWinRate() { return winRate; }
        public void setWinRate(double winRate) { this.winRate = winRate; }

        public double getMaxDrawdown() { return maxDrawdown; }
        public void setMaxDrawdown(double maxDrawdown) { this.maxDrawdown = maxDrawdown; }

        public int getTradeCount() { return tradeCount; }
        public void setTradeCount(int tradeCount) { this.tradeCount = tradeCount; }
    }
}