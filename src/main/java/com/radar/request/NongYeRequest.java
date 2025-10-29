package com.radar.request;

public class NongYeRequest {
    private String stationCode;
    private Integer year;
    private Integer month;

    // 构造函数、getter、setter
    public NongYeRequest() {}

    public NongYeRequest(String stationCode, Integer year, Integer month) {
        this.stationCode = stationCode;
        this.year = year;
        this.month = month;
    }

    public String getStationCode() { return stationCode; }
    public void setStationCode(String stationCode) { this.stationCode = stationCode; }

    public Integer getYear() { return year; }
    public void setYear(Integer year) { this.year = year; }

    public Integer getMonth() { return month; }
    public void setMonth(Integer month) { this.month = month; }
}