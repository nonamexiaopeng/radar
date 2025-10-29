package com.radar.controller;


import com.radar.entity.CarbonMonitorData;
import com.radar.entity.Result;
import com.radar.service.CsvFileService;
import com.radar.util.RadarFileStorageUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/radar")
@Tag(name = "雷达", description = "雷达数据处理相关接口")
@CrossOrigin(origins = "*", maxAge = 3600)
public class CarbonMonitorController {

    @Value("${carbon.monitor.base-path}")
    private String basePath;

    @Autowired
    private CsvFileService csvFileService;

    @Autowired
    private RadarFileStorageUtil fileStorageUtil;

    @GetMapping(value = "/CMParser", produces = "application/json;charset=UTF-8")
    @Operation(summary = "本地碳监测数据")
    public Result<String> getCarbonMonitorData(
            @Parameter(description = "雷达站点ID", example = "C1176", required = false)
            @RequestParam String stationId,
            @Parameter(description = "时间(格式: yyyyMM)", example = "202306", required = false)
            @RequestParam String dateTime) {

        try {
            // 验证参数
            if (stationId == null || stationId.trim().isEmpty()) {
                return Result.error("站号参数不能为空");
            }
            if (dateTime == null || dateTime.length() != 6) {
                return Result.error("日期参数格式错误，应为yyyyMM格式");
            }

            // 构建完整目录路径
            String year = dateTime.substring(0, 4);
            String month = dateTime.substring(4, 6);
            String fullPath = csvFileService.buildFullPath(basePath, stationId, year, month);

            // 查找CSV文件
            String csvFilePath = csvFileService.findCsvFile(fullPath);
            if (csvFilePath == null) {
                return Result.error("在目录 " + fullPath + " 下未找到CSV文件");
            }

            // 读取并解析CSV文件
            List<CarbonMonitorData> dataList = csvFileService.readCsvFile(stationId, csvFilePath);

            if (dataList.isEmpty()) {
                return Result.error("CSV文件解析成功但未找到有效数据");
            }

            // 保存为JSON文件并返回路径
            String fileUrl = saveCarbonDataToJson(dataList, stationId, dateTime, csvFilePath);

            return Result.success(fileUrl);

        } catch (Exception e) {
            return Result.error("获取数据失败: " + e.getMessage());
        }
    }

    /**
     * 保存碳监测数据为JSON文件
     */
    private String saveCarbonDataToJson(List<CarbonMonitorData> dataList, String stationId,
                                        String dateTime, String csvFilePath) throws Exception {
        // 构建完整数据对象，包含元信息
        Map<String, Object> resultData = new HashMap<>();
        resultData.put("metadata", createCarbonMetadata(stationId, dateTime, dataList.size(), csvFilePath));
        resultData.put("data", dataList);

        // 使用工具类保存文件
        return fileStorageUtil.saveDataAsJsonFile(
                resultData,
                "CM",  // 产品类型为CM (Carbon Monitor)
                stationId,
                dateTime,
                dateTime  // 开始时间和结束时间相同
        );
    }

    /**
     * 创建碳监测产品元数据
     */
    private Map<String, Object> createCarbonMetadata(String stationId, String dateTime,
                                                     int recordCount, String csvFilePath) {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("productType", "CM");
        metadata.put("stationId", stationId);
        metadata.put("dateTime", dateTime);
        metadata.put("year", dateTime.substring(0, 4));
        metadata.put("month", dateTime.substring(4, 6));
        metadata.put("recordCount", recordCount);
        metadata.put("sourceFile", new File(csvFilePath).getName());
        metadata.put("description", "本地碳监测数据");
        metadata.put("dataSource", "碳监测站点");
        metadata.put("timeFormat", "年月(yyyyMM)");
        metadata.put("dataType", "环境监测数据");
        return metadata;
    }
}