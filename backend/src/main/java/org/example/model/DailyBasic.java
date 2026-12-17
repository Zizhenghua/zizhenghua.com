package org.example.model;

import jakarta.persistence.*;
import lombok.Data;

@Entity
@Table(name = "daily_basic")
@IdClass(DailyBasicId.class)
@Data
public class DailyBasic {

    @Id
    @Column(name = "代码")
    private String code;

    @Id
    @Column(name = "日期")
    private String date;

    @Column(name = "pe")
    private Double pe;

    @Column(name = "pe_ttm")
    private Double peTtm;

    @Column(name = "pb")
    private Double pb;

    @Column(name = "ps")
    private Double ps;

    @Column(name = "total_mv")
    private Double totalMv;

    @Column(name = "circ_mv")
    private Double circMv;

    @Column(name = "update_time")
    private String updateTime;
}