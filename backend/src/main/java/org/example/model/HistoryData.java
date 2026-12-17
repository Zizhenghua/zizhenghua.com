package org.example.model;

import jakarta.persistence.*;
import lombok.Data;

@Entity
@Table(name = "history")
@IdClass(HistoryDataId.class)
@Data
public class HistoryData {

    @Id
    @Column(name = "代码")
    private String code;

    @Id
    @Column(name = "date")
    private String date;

    @Column(name = "open")
    private Double open;

    @Column(name = "close")
    private Double close;

    @Column(name = "high")
    private Double high;

    @Column(name = "low")
    private Double low;

    @Column(name = "volume")
    private Double volume;

    @Column(name = "turnover")
    private Double turnover;

    @Column(name = "amount")
    private Double amount;
}