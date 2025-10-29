package com.radar.request;

import lombok.Data;

@Data
public class RadarRequest {
    private String startTime;    // 开始时间，格式：yyyyMMddHHmmss
    private String endTime;      // 结束时间，格式：yyyyMMddHHmmss
    private String stationId;    // 站点编号
    private Integer interval;    // 时间间隔（可选）


    public RadarRequest( String stationId,String startTime, String endTime, Integer interval) {
        this.startTime = startTime;
        this.endTime = endTime;
        this.stationId = stationId;
        this.interval = interval;
    }
}