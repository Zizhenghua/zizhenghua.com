package org.example.model;

import jakarta.persistence.*;
import lombok.Data;

@Entity
@Table(name = "fin_indicator")
@IdClass(FinIndicatorId.class)
@Data
public class FinIndicator {

    @Id
    @Column(name = "代码")
    private String code;

    @Id
    @Column(name = "end_date")
    private String endDate;

    @Column(name = "roe")
    private Double roe;

    @Column(name = "net_profit_margin")
    private Double netProfitMargin;

    @Column(name = "gross_profit_margin")
    private Double grossProfitMargin;

    @Column(name = "debt_to_assets")
    private Double debtToAssets;

    @Column(name = "revenue")
    private Double revenue;

    @Column(name = "net_profit")
    private Double netProfit;

    @Column(name = "eps")
    private Double eps;

    @Column(name = "bps")
    private Double bps;

    @Column(name = "operating_cash_per_share")
    private Double operatingCashPerShare;

    @Column(name = "cash_flow_to_net_profit_ratio")
    private Double cashFlowToNetProfitRatio;

    @Column(name = "cash_flow_to_debt_ratio")
    private Double cashFlowToDebtRatio;

    @Column(name = "cash_flow_ratio")
    private Double cashFlowRatio;

    @Column(name = "total_asset_turnover")
    private Double totalAssetTurnover;

    @Column(name = "inventory_turnover")
    private Double inventoryTurnover;

    @Column(name = "receivable_turnover")
    private Double receivableTurnover;

    @Column(name = "fixed_asset_turnover")
    private Double fixedAssetTurnover;

    @Column(name = "current_asset_turnover")
    private Double currentAssetTurnover;

    @Column(name = "operating_profit_margin")
    private Double operatingProfitMargin;

    @Column(name = "main_business_profit_margin")
    private Double mainBusinessProfitMargin;

    @Column(name = "core_eps")
    private Double coreEps;

    @Column(name = "cost_profit_margin")
    private Double costProfitMargin;

    @Column(name = "current_ratio")
    private Double currentRatio;

    @Column(name = "quick_ratio")
    private Double quickRatio;

    @Column(name = "equity_ratio")
    private Double equityRatio;

    @Column(name = "debt_to_equity_ratio")
    private Double debtToEquityRatio;

    @Column(name = "long_term_debt_ratio")
    private Double longTermDebtRatio;

    @Column(name = "capital_fix_ratio")
    private Double capitalFixRatio;

    @Column(name = "revenue_growth")
    private Double revenueGrowth;

    @Column(name = "net_profit_growth")
    private Double netProfitGrowth;

    @Column(name = "equity_growth")
    private Double equityGrowth;

    @Column(name = "asset_growth")
    private Double assetGrowth;

    @Column(name = "dividend_payout_ratio")
    private Double dividendPayoutRatio;

    @Column(name = "capital_reserve_per_share")
    private Double capitalReservePerShare;

    @Column(name = "retained_earnings_per_share")
    private Double retainedEarningsPerShare;

    @Column(name = "update_time")
    private String updateTime;
}