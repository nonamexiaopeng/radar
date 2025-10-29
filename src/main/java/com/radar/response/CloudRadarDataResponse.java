package com.radar.response;

import lombok.Data;
import java.util.List;
import java.util.Map;

@Data
public class CloudRadarDataResponse {
    // 站点信息
    private String siteCode;
    private String siteName;
    private Double latitude;
    private Double longitude;
    private Double antennaHeight;
    private Double groundHeight;

    // 雷达配置信息
    private Double frequency;
    private Double wavelength;
    private Double beamWidthHorizontal;
    private Double beamWidthVertical;
    private Double transmitterPower;
    private Double antennaGain;

    // 任务信息
    private String taskName;
    private Integer scanType;
    private Integer cutNumber;
    private String scanStartTime;

    // 径向数据信息
    private Integer radialCount;
    private Integer momentTypes;

    // 数据内容
    private List<Map<String, Object>> radialData;
    private Map<String, Object> configInfo;

    // 附加信息
    private String expInfo;
}