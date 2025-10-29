package com.radar.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CRProductDataResponse {
    private Double ymin;
    private Double xmin;
    private Double xcell;
    private Double ymax;
    private List<Float> data;
    private Double xmax;
    private Integer rows;
    private Double ycell;
    private Integer cols;
    private String expInfo;
    private String resolution; // 分辨率
    private String productType = "CR"; // 产品类型标识
}