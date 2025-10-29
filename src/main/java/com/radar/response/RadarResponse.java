package com.radar.response;

import lombok.Data;

import java.util.Map;

@Data
public class RadarResponse {
    private String dataType;     // 数据类型（如 ROBS）
    private Map<String, Object> fields; // 数据字段（如 windd、bwindd 等）
    private String obsTime;      // 观测时间
    private String ocourTime;    // 发生时间
    private String radar;        // 雷达标识
    private String stationId;    // 站点编号
}