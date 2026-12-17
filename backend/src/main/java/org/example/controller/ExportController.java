package org.example.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.example.model.HistoryData;
import org.example.repository.HistoryDataRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.PrintWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Map;

@Tag(name = "导出", description = "历史行情和股票列表 CSV 导出")
@RestController
@RequestMapping("/api/export")
public class ExportController {

    @Autowired
    private HistoryDataRepository historyDataRepository;

    @Operation(
            summary = "导出历史行情 CSV",
            description = "数据源：history。按股票代码和日期范围查询；输出 CSV 文件流。导出使用 history 原始字段，不做前复权，也不做接口层单位转换。"
    )
    @GetMapping("/history/{code}")
    public void exportHistory(@PathVariable String code,
                              @RequestParam String startDate,
                              @RequestParam String endDate,
                              HttpServletResponse response) throws IOException {
        List<HistoryData> data = historyDataRepository.findByCodeAndDateRange(code, startDate, endDate);

        response.setContentType("text/csv;charset=UTF-8");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Content-Disposition",
                "attachment;filename=" + code + "_history_" +
                        new SimpleDateFormat("yyyyMMdd").format(new Date()) + ".csv");

        PrintWriter writer = response.getWriter();
        writer.println("日期,开盘,收盘,最高,最低,成交量,换手率,成交额");
        for (HistoryData d : data) {
            writer.printf("%s,%s,%s,%s,%s,%s,%s,%s%n",
                    escape(d.getDate()),
                    fmt(d.getOpen()),
                    fmt(d.getClose()),
                    fmt(d.getHigh()),
                    fmt(d.getLow()),
                    fmtInt(d.getVolume()),
                    fmt(d.getTurnover()),
                    fmtInt(d.getAmount())
            );
        }
        writer.flush();
    }

    @Operation(
            summary = "导出股票列表 CSV",
            description = "请求体传入股票列表；接口按传入字段输出 CSV，不查询数据库。适合导出当前榜单或选股结果。"
    )
    @PostMapping("/stocks")
    public void exportStocks(@RequestBody List<Map<String, Object>> stocks,
                             HttpServletResponse response) throws IOException {
        response.setContentType("text/csv;charset=UTF-8");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Content-Disposition",
                "attachment;filename=stocks_" +
                        new SimpleDateFormat("yyyyMMdd").format(new Date()) + ".csv");

        PrintWriter writer = response.getWriter();
        writer.println("代码,名称,最新价,涨跌幅,振幅,换手率,量比,成交额");
        for (Map<String, Object> s : stocks) {
            writer.printf("%s,%s,%s,%s,%s,%s,%s,%s%n",
                    escape(str(s.get("code"))),
                    escape(str(s.get("name"))),
                    fmtObj(s.get("latestPrice")),
                    fmtObj(s.get("changePercent")),
                    fmtObj(s.get("amplitude")),
                    fmtObj(s.get("turnover")),
                    fmtObj(s.get("volumeRatio")),
                    fmtObj(s.get("amount"))
            );
        }
        writer.flush();
    }

    // ===== 转义 =====

    private String escape(String s) {
        if (s == null) return "";
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    /**
     * 🆕 Double → 字符串（保留 2 位小数），null 返回空
     */
    private String fmt(Double v) {
        return v == null ? "" : String.format("%.2f", v);
    }

    /**
     * 🆕 Double → 整数字符串（保留 0 位小数），null 返回空
     */
    private String fmtInt(Double v) {
        return v == null ? "" : String.format("%.0f", v);
    }

    private String fmtObj(Object v) {
        if (v == null) return "";
        if (v instanceof Number n) return String.format("%.2f", n.doubleValue());
        try {
            return String.format("%.2f", Double.parseDouble(v.toString()));
        } catch (Exception e) {
            return escape(v.toString());
        }
    }

    private String str(Object v) {
        return v == null ? "" : v.toString();
    }
}
