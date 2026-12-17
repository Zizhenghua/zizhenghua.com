package org.example.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 个股 PE/PB DTO
 *
 * ⚠️ 单位约定（对外 API 统一口径）：
 *   - pe / peTtm / pb / ps：倍数
 *   - totalMv / circMv：**亿元**
 *
 * 说明：
 *   数据库 daily_basic.total_mv 是万元（1598229 = 159.8 亿），
 *   在 StockController.getBasic 里通过 DtoConverter.wanToYi 转成亿元。
 *
 *   ⚠️ 不要直接改 DailyBasic 实体，那样会污染 JPA 一级缓存。
 */
@Schema(description = "个股估值指标（单位统一版）")
public class DailyBasicDto {

    @Schema(description = "股票代码", example = "600519")
    private String code;

    @Schema(description = "日期", example = "2026-08-27")
    private String date;

    @Schema(description = "市盈率", example = "19.62")
    private Double pe;

    @Schema(description = "市盈率（TTM）", example = "19.62")
    private Double peTtm;

    @Schema(description = "市净率", example = "6.43")
    private Double pb;

    @Schema(description = "市销率", example = "12.3")
    private Double ps;

    @Schema(description = "总市值（亿元，15982.29 = 1.6 万亿）", example = "15982.29")
    private Double totalMv;

    @Schema(description = "流通市值（亿元）", example = "15982.29")
    private Double circMv;

    // ===== getters and setters =====

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }

    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }

    public Double getPe() { return pe; }
    public void setPe(Double pe) { this.pe = pe; }

    public Double getPeTtm() { return peTtm; }
    public void setPeTtm(Double peTtm) { this.peTtm = peTtm; }

    public Double getPb() { return pb; }
    public void setPb(Double pb) { this.pb = pb; }

    public Double getPs() { return ps; }
    public void setPs(Double ps) { this.ps = ps; }

    public Double getTotalMv() { return totalMv; }
    public void setTotalMv(Double totalMv) { this.totalMv = totalMv; }

    public Double getCircMv() { return circMv; }
    public void setCircMv(Double circMv) { this.circMv = circMv; }
}