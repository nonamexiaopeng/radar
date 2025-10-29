package com.radar.response;

import lombok.Data;
import java.util.*;

@Data
public class RainfallDataResponse {
    private Integer code;
    private String msg;
    private List<Map<String, Object>> data;

    // 成功响应 - 返回数据
    public static RainfallDataResponse success(List<Map<String, Object>> data) {
        RainfallDataResponse response = new RainfallDataResponse();
        response.setCode(200);
        response.setMsg("成功获取雨量数据");
        response.setData(data);
        return response;
    }
    
    // 文件响应 - 返回文件路径
    public static RainfallDataResponse fileSuccess(String fullPath) {
        RainfallDataResponse response = new RainfallDataResponse();
        response.setCode(200);
        response.setMsg("数据文件已生成");
        
        // 只返回文件路径
        Map<String, Object> fileInfo = new HashMap<>();
        fileInfo.put("fullPath", fullPath);
        
        List<Map<String, Object>> dataList = new ArrayList<>();
        dataList.add(fileInfo);
        
        response.setData(dataList);
        return response;
    }
    
    // 错误响应
    public static RainfallDataResponse error(String message) {
        RainfallDataResponse response = new RainfallDataResponse();
        response.setCode(500);
        response.setMsg(message);
        response.setData(new ArrayList<>());
        return response;
    }
}