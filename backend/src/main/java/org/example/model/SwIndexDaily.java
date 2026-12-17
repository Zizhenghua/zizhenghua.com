package org.example.model;

import jakarta.persistence.*;
import lombok.Data;

@Entity
@Table(name = "sw_index_daily")
@IdClass(SwIndexDailyId.class)
@Data
public class SwIndexDaily {

    @Id
    @Column(name = "代码")
    private String code;

    @Id
    @Column(name = "日期")
    private String date;

    @Column(name = "名称")
    private String name;

    @Column(name = "收盘价")
    private Double closePrice;

    @Column(name = "昨收价")
    private Double prevClose;

    @Column(name = "最高价")
    private Double high;

    @Column(name = "开盘价")
    private Double open;

    @Column(name = "最低价")
    private Double low;

    @Column(name = "成交量")
    private Double volume;

    @Column(name = "成交额")
    private Double amount;

    @Column(name = "涨跌幅")
    private Double changePercent;

    @Column(name = "update_time")
    private String updateTime;
}