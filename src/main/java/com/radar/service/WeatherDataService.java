package com.radar.service;

import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.radar.response.WeatherDataResponse;
import com.radar.util.Cma;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.*;

@Service
public class WeatherDataService {
    
    private final Cma cmadaas;

    @Value("${file.storage.raindrop-path:C:/zhwy/json/raindrop}")
    private String raindropStoragePath;

    private final ObjectMapper objectMapper = new ObjectMapper();

    // 使用@Value注解直接注入
    public WeatherDataService(
            @Value("${cma.ip-address}") String ipAddress,
            @Value("${cma.user-name}") String userName,
            @Value("${cma.pass-word}") String passWord) {
        this.cmadaas = new Cma(ipAddress, userName, passWord);
    }

    /**
     * 调用天擎接口获取数据并保存为JSON文件
     */
    public WeatherDataResponse fetchWeatherData(Map<String, String> requestParams) {
        Map<String, Object> result = new HashMap<>();
        
        try {
            // 设置固定参数
            Map<String, String> cmaParams = new HashMap<>();
            cmaParams.put("dataCode", "SURF_CHN_RAIN_DROP");
            cmaParams.put("interfaceId", "getSurfEleByTime");
            
            // 添加请求参数
            cmaParams.putAll(requestParams);
            
            // 确保必需参数存在
            if (!cmaParams.containsKey("elements")) {
                cmaParams.put("elements", "Province,Cnty,Station_Name,Country,Town_code,Station_levl,D_SOURCE_ID,COUNTRYCODE,V_ACODE_4SEARCH,REGIONCODE,NetCode,City,Town,Admin_Code_CHN,Station_Id_C,Lat,Lon,Alti,DATA_ID,Datetime,IYMDHM,RYMDHM,UPDATE_TIME,Year,Mon,Day,Hour,REP_CORR_ID");
            }
            
            // 调用天擎接口
            String url = cmadaas.getRestUrl(cmaParams);
            String jsonResponse = HttpUtil.get(url, 10000); // 10秒超时
            
            JSONObject jsonData = JSONUtil.parseObj(jsonResponse);
            
            // 保存数据为JSON文件
            List<WeatherDataResponse.FileInfo> fileInfos = saveDataAsJsonFile(jsonData, requestParams);
            
            return WeatherDataResponse.success("雨滴谱数据文件已生成", fileInfos);
            
        } catch (Exception e) {
            return WeatherDataResponse.error("获取雨滴谱数据失败: " + e.getMessage());
        }
    }

    /**
     * 将雨滴谱数据保存为JSON文件
     */
    private List<WeatherDataResponse.FileInfo> saveDataAsJsonFile(JSONObject weatherData, 
                                                                 Map<String, String> requestParams) {
        List<WeatherDataResponse.FileInfo> fileInfos = new ArrayList<>();
        
        try {
            // 确保存储目录存在
            File storageDir = new File(raindropStoragePath);
            if (!storageDir.exists()) {
                storageDir.mkdirs();
                System.out.println("创建雨滴谱数据存储目录: " + raindropStoragePath);
            }

            // 生成文件名
            String timestamp = new SimpleDateFormat("yyyyMMddHHmmss").format(new Date());
            String times = requestParams.getOrDefault("times", "unknown");
            String fileName = String.format("raindrop_%s_%s.json", 
                    times.replaceAll("[^0-9]", ""), 
                    timestamp);
            
            File jsonFile = new File(storageDir, fileName);

            // 将数据写入JSON文件
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(jsonFile, weatherData);

            // 构建相对路径
            String relativePath = "download/raindrop/" + fileName;
            fileInfos.add(new WeatherDataResponse.FileInfo(relativePath));

            System.out.println("雨滴谱数据已保存为JSON文件: " + jsonFile.getAbsolutePath());

        } catch (IOException e) {
            System.err.println("保存雨滴谱数据为JSON文件失败: " + e.getMessage());
            throw new RuntimeException("保存数据文件失败: " + e.getMessage());
        }

        return fileInfos;
    }
}