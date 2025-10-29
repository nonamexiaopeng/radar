package com.radar.entity;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class MWRProfileData {
    // 站点信息
    @JsonProperty("Station_Id_C")
    private String Station_Id_C;

    @JsonProperty("Lon")
    private String Lon;

    @JsonProperty("Lat")
    private String Lat;

    // 时间
    @JsonProperty("Datetime")
    private String Datetime;

    // 地面数据
    @JsonProperty("SUR_TEM")
    private String SUR_TEM;

    @JsonProperty("SUR_HUM")
    private String SUR_HUM;

    @JsonProperty("SUR_PRS")
    private String SUR_PRS;

    @JsonProperty("TIR")
    private String TIR;

    @JsonProperty("RAIN")
    private String RAIN;

    @JsonProperty("CLOUD_BASE")
    private String CLOUD_BASE;

    // 积分数据
    @JsonProperty("VINT")
    private String VINT;

    @JsonProperty("LQINT")
    private String LQINT;

    // 高度数组
    @JsonProperty("HEIGHT")
    private String HEIGHT;

    // 廓线数据
    @JsonProperty("HTAMB")
    private String HTAMB;  // 温度廓线

    @JsonProperty("HRH")
    private String HRH;    // 湿度廓线

    @JsonProperty("HVD")
    private String HVD;    // 水汽密度廓线

    @JsonProperty("HLQINT")
    private String HLQINT; // 液态水廓线
}