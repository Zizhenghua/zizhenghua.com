package org.example.model;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Entity
@Table(name = "stock_basic")
@Data
public class StockBasic {

    @Id
    @Column(name = "code", length = 10)
    private String code;

    @Column(name = "name", length = 30, nullable = false)
    private String name;

    @Column(name = "exchange", length = 2)
    private String exchange;

    @Column(name = "market", length = 10)
    private String market;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}