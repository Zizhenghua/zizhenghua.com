package org.example.model;

import jakarta.persistence.*;
import lombok.Data;

@Entity
@Table(name = "realtime")
@Data
public class StockRealtime {

    @Id
    @Column(name = "代码")
    private String code;

    @Column(name = "名称")
    private String name;

    @Column(name = "最新价")
    private Double latestPrice;

    @Column(name = "昨收价")
    private Double prevClose;

    @Column(name = "成交量")
    private Double volume;

    @Column(name = "成交额")
    private Double amount;

    @Column(name = "换手率")
    private Double turnover;

    @Column(name = "量比")
    private Double volumeRatio;

    @Column(name = "振幅")
    private Double amplitude;

    @Column(name = "总市值")
    private Double marketCap;

    @Column(name = "涨跌幅")
    private Double changePercent;

    @Column(name = "update_time")
    private String updateTime;
}