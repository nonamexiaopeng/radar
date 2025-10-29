package com.radar.util;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;

@Slf4j
@Component
public class RadarFileStorageUtil {

    @Value("${file.storage.base-path}")
    private String baseStoragePath;

    private static final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 保存数据为JSON文件并返回Web访问路径
     */
    public <T> String saveDataAsJsonFile(T data, String productType, String stationId, 
                                       String startTime, String endTime) throws Exception {
        // 创建产品特定的存储目录
        String productPath = baseStoragePath + "/" + productType.toLowerCase();
        File directory = new File(productPath);
        if (!directory.exists()) {
            boolean created = directory.mkdirs();
            log.info("创建{}目录: {} -> {}", productType, productPath, created);
        }

        // 生成文件名
        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
        String fileName = String.format("%s_%s_%s_%s_%s.json",
                productType.toLowerCase(),
                stationId != null ? stationId : "all",
                formatTimeForFilename(startTime),
                formatTimeForFilename(endTime),
                timestamp);

        File jsonFile = new File(directory, fileName);

        // 使用Jackson写入JSON数据
        objectMapper.writerWithDefaultPrettyPrinter().writeValue(jsonFile, data);

        log.info("{} JSON文件保存到: {}", productType, jsonFile.getAbsolutePath());
        log.info("文件大小: {} bytes", jsonFile.length());

        // 返回Web访问路径
        return "download/" + productType.toLowerCase() + "/" + fileName;
    }

    /**
     * 格式化时间用于文件名
     */
    private String formatTimeForFilename(String timeStr) {
        if (timeStr == null || "all".equals(timeStr)) {
            return "all";
        }
        // 移除所有非数字字符
        return timeStr.replaceAll("[^0-9]", "");
    }

    /**
     * 获取基础存储路径
     */
    public String getBaseStoragePath() {
        return baseStoragePath;
    }
}