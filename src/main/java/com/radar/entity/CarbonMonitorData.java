package com.radar.entity;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.LinkedHashMap;
import java.util.Map;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class CarbonMonitorData {
    // 固定字段
    private String stationCode;
    
    // 动态数据字段 - 使用Map存储CSV中的列名和值
    private Map<String, Object> data = new LinkedHashMap<>();

    @JsonProperty("站号")
    public String getStationCode() {
        return stationCode;
    }


    @JsonProperty("监测数据")
    public Map<String, Object> getData() {
        return data;
    }

    // 添加数据项
    public void addDataItem(String key, Object value) {
        if (key != null && value != null && !value.toString().trim().isEmpty()) {
            this.data.put(key, value);
        }
    }
}