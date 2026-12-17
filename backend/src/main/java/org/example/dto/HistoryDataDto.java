package org.example.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 个股 K 线 DTO
 *
 * ⚠️ 单位约定（对外 API 统一口径）：
 *   - open / close / high / low：元
 *   - volume：股
 *   - amount：元
 *   - turnover：百分数（0.61 = 0.61%）
 *
 * 说明：
 *   数据库 history.turnover 是小数（0.0061 = 0.61%），
 *   在 StockController.getStockDetail 里通过 DtoConverter.decimalToPct 转成百分数。
 *
 *   ⚠️ 不要直接改 HistoryData 实体，那样会污染 JPA 一级缓存，
 *      并且会影响 MultiBacktestEngine 内部回测逻辑。
 */
@Schema(description = "个股 K 线数据（单位统一版）")
public class HistoryDataDto {

    @Schema(description = "股票代码", example = "600519")
    private String code;

    @Schema(description = "日期", example = "2024-01-02")
    private String date;

    @Schema(description = "开盘价（元）", example = "1680.00")
    private Double open;

    @Schema(description = "收盘价（元）", example = "1700.00")
    private Double close;

    @Schema(description = "最高价（元）", example = "1710.00")
    private Double high;

    @Schema(description = "最低价（元）", example = "1675.00")
    private Double low;

    @Schema(description = "成交量（股）", example = "2500000")
    private Double volume;

    @Schema(description = "换手率（百分数，0.61 = 0.61%）", example = "0.61")
    private Double turnover;

    @Schema(description = "成交额（元）", example = "4250000000")
    private Double amount;

    // ===== getters and setters =====

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }

    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }

    public Double getOpen() { return open; }
    public void setOpen(Double open) { this.open = open; }

    public Double getClose() { return close; }
    public void setClose(Double close) { this.close = close; }

    public Double getHigh() { return high; }
    public void setHigh(Double high) { this.high = high; }

    public Double getLow() { return low; }
    public void setLow(Double low) { this.low = low; }

    public Double getVolume() { return volume; }
    public void setVolume(Double volume) { this.volume = volume; }

    public Double getTurnover() { return turnover; }
    public void setTurnover(Double turnover) { this.turnover = turnover; }

    public Double getAmount() { return amount; }
    public void setAmount(Double amount) { this.amount = amount; }
}