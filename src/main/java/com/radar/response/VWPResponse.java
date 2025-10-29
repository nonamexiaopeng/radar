package com.radar.response;

import lombok.Data;
import java.util.*;

@Data
public class VWPResponse {
    private Integer code;
    private String msg;
    private List<Map<String, Object>> data;
    private Map<String, Object> stats;
    
    // 成功响应 - 返回数据
    public static VWPResponse success(List<Map<String, Object>> data, Map<String, Object> stats) {
        VWPResponse response = new VWPResponse();
        response.setCode(200);
        response.setMsg("成功获取雷达数据");
        response.setData(data);
        response.setStats(stats);
        return response;
    }
    
    // 文件响应 - 返回文件路径
    public static VWPResponse fileSuccess(String fullPath) {
        VWPResponse response = new VWPResponse();
        response.setCode(200);
        response.setMsg("数据文件已生成");
        
        // 只返回文件路径
        Map<String, Object> fileInfo = new HashMap<>();
        fileInfo.put("fullPath", fullPath);
        
        List<Map<String, Object>> dataList = new ArrayList<>();
        dataList.add(fileInfo);
        
        response.setData(dataList);
        response.setStats(new HashMap<>());
        return response;
    }
    
    // 错误响应
    public static VWPResponse error(String message) {
        VWPResponse response = new VWPResponse();
        response.setCode(500);
        response.setMsg(message);
        response.setData(new ArrayList<>());
        response.setStats(new HashMap<>());
        return response;
    }
}