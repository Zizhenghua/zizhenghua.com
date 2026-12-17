package org.example.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.Data;

/**
 * 复权因子
 *
 * 主键：(code, tradeDate)
 * tradeDate 格式与 history.date 一致：YYYY-MM-DD
 */
@Entity
@Table(name = "adj_factor")
@IdClass(AdjFactorId.class)
@Data
public class AdjFactor {

    @Id
    @Column(name = "code")
    private String code;

    @Id
    @Column(name = "trade_date")
    private String tradeDate;

    @Column(name = "adj_factor")
    private Double adjFactor;
}
