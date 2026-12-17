package org.example.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.Data;

/**
 * 每日涨跌停价格
 *
 * 主键：(code, tradeDate)
 * tradeDate 格式与 history.date 一致：YYYY-MM-DD
 */
@Entity
@Table(name = "stk_limit")
@IdClass(StkLimitId.class)
@Data
public class StkLimit {

    @Id
    @Column(name = "code")
    private String code;

    @Id
    @Column(name = "trade_date")
    private String tradeDate;

    @Column(name = "pre_close")
    private Double preClose;

    @Column(name = "up_limit")
    private Double upLimit;

    @Column(name = "down_limit")
    private Double downLimit;
}
