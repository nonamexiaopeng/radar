package com.radar.service;

import com.radar.request.RadarRequest;
import com.radar.response.RadarDataResponse;
import com.radar.response.RadarResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

@Service
public class RadarDataService {

    private static final Logger logger = LoggerFactory.getLogger(RadarDataService.class);

    @Autowired
    private ROBSService robsService;

    @Autowired
    private OOBSService OOBSService;

    @Value("${file.storage.radar-path:C:/zhwy/json/radar}")
    private String radarStoragePath;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 统一解析雷达观测数据并保存为JSON文件
     */
    public RadarDataResponse parseOBSData(String type, RadarRequest request) {
        logger.info("开始解析{}雷达数据，请求参数: stationId={}, startTime={}, endTime={}",
                type, request.getStationId(), request.getStartTime(), request.getEndTime());

        // 验证type参数
        if (!isValidType(type)) {
            String errorMsg = "数据类型参数不正确，应为 ROBS 或 OOBS，当前为: " + type;
            logger.error(errorMsg);
            return RadarDataResponse.error(errorMsg);
        }

        try {
            List<RadarResponse> radarData;
            if ("ROBS".equalsIgnoreCase(type)) {
                radarData = robsService.parseROBSData(request);
            } else if ("OOBS".equalsIgnoreCase(type)) {
                radarData = OOBSService.parseOOBSData(request);
            } else {
                return RadarDataResponse.error("不支持的数据类型: " + type);
            }

            // 保存数据为JSON文件
            List<RadarDataResponse.FileInfo> fileInfos = saveDataAsJsonFile(radarData, type, request);

            return RadarDataResponse.success("数据文件已生成", fileInfos);

        } catch (Exception e) {
            logger.error("解析{}雷达数据失败: {}", type, e.getMessage(), e);
            return RadarDataResponse.error("解析" + type + "数据失败: " + e.getMessage());
        }
    }

    /**
     * 将雷达数据保存为JSON文件
     */
    private List<RadarDataResponse.FileInfo> saveDataAsJsonFile(List<RadarResponse> radarData, 
                                                               String dataType, RadarRequest request) {
        List<RadarDataResponse.FileInfo> fileInfos = new ArrayList<>();
        
        try {
            // 确保存储目录存在
            File storageDir = new File(radarStoragePath);
            if (!storageDir.exists()) {
                storageDir.mkdirs();
                logger.info("创建雷达数据存储目录: {}", radarStoragePath);
            }

            // 生成文件名
            String timestamp = new SimpleDateFormat("yyyyMMddHHmmss").format(new Date());
            String fileName = String.format("radar_%s_%s_%s_%s_%s.json", 
                    dataType, request.getStationId(), 
                    request.getStartTime().substring(0, 8), 
                    request.getEndTime().substring(0, 8), 
                    timestamp);
            
            File jsonFile = new File(storageDir, fileName);

            // 将数据写入JSON文件
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(jsonFile, radarData);

            // 构建相对路径
            String relativePath = "download/radar/" + fileName;
            fileInfos.add(new RadarDataResponse.FileInfo(relativePath));

            logger.info("雷达数据已保存为JSON文件: {}, 数据记录数: {}", jsonFile.getAbsolutePath(), radarData.size());

        } catch (IOException e) {
            logger.error("保存雷达数据为JSON文件失败: {}", e.getMessage(), e);
            throw new RuntimeException("保存数据文件失败: " + e.getMessage());
        }

        return fileInfos;
    }

    /**
     * 验证数据类型参数
     */
    private boolean isValidType(String type) {
        return "ROBS".equalsIgnoreCase(type) || "OOBS".equalsIgnoreCase(type);
    }
}