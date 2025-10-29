package com.radar.response;

import lombok.Data;
import java.util.*;

@Data
public class NongYeResponse {
    private boolean success;
    private String message;
    private List<Map<String, Object>> data;
    
    public static NongYeResponse success(List<Map<String, Object>> data) {
        NongYeResponse response = new NongYeResponse();
        response.setSuccess(true);
        response.setMessage("成功获取农气数据");
        response.setData(data);
        return response;
    }
    
    // 新增：只返回完整路径的方法
    public static NongYeResponse fileSuccess(String fullPath) {
        NongYeResponse response = new NongYeResponse();
        response.setSuccess(true);
        response.setMessage("数据文件已生成");
        
        // 只返回完整路径
        Map<String, Object> fileInfo = new HashMap<>();
        fileInfo.put("fullPath", fullPath);
        
        List<Map<String, Object>> dataList = new ArrayList<>();
        dataList.add(fileInfo);
        
        response.setData(dataList);
        return response;
    }
    
    public static NongYeResponse error(String message) {
        NongYeResponse response = new NongYeResponse();
        response.setSuccess(false);
        response.setMessage(message);
        response.setData(null);
        return response;
    }
}