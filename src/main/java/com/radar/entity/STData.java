package com.radar.entity;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class STData {
    @JsonProperty("站号")
    private String stationCode;

    @JsonProperty("监测数据")
    private MonitorData monitorData = new MonitorData();

    @Data
    public static class MonitorData {
        @JsonProperty("观测时间")
        private String observationTime;

        @JsonProperty("创建时间")
        private String createTime;

        @JsonProperty("土壤数据扩展组")
        private SoilDataExtension soilDataExtension;
    }

    @Data
    public static class SoilDataExtension {
        @JsonProperty("dustDatas")
        private DustData[] dustDatas;
    }

    @Data
    public static class DustData {
        @JsonProperty("height")
        private Double height;

        @JsonProperty("w_1min")
        private Double w1min;

        @JsonProperty("w_1h")
        private Double w1h;

        @JsonProperty("w_1d")
        private Double w1d;

        @JsonProperty("w_total")
        private Double wTotal;
    }

    public void addDataItem(String key, String value) {
        if (key != null && value != null && !value.trim().isEmpty()) {
            switch (key) {
                case "观测时间":
                    this.monitorData.setObservationTime(value);
                    break;
                case "创建时间":
                    this.monitorData.setCreateTime(value);
                    break;
                case "土壤数据扩展组":
                    // 这个会在后续处理中设置
                    break;
                default:
                    // 其他字段可以放到扩展属性中
                    break;
            }
        }
    }

    public void setSoilDataExtension(SoilDataExtension soilDataExtension) {
        this.monitorData.setSoilDataExtension(soilDataExtension);
    }
}