package org.example.model;

import lombok.Data;
import java.io.Serializable;

@Data
public class FinIndicatorId implements Serializable {
    private String code;
    private String endDate;
}