package com.radar.controller;


import com.radar.entity.OHPDataItem;
import com.radar.response.OHPResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

import java.io.File;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/radar")
@Tag(name = "雷达", description = "雷达数据处理相关接口")
@CrossOrigin(origins = "*", maxAge = 3600)
public class SRMController {

    @Value("${image.root.directory}")
    private String imageRootDirectory;

    /**
     * 查询SRM雷达图片路径接口
     */
    @PostMapping("/SRMParser")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "成功获取雷达图片"),
            @ApiResponse(responseCode = "400", description = "参数错误"),
            @ApiResponse(responseCode = "500", description = "服务器内部错误")
    })
    @Operation(
            summary = "SRM雷达图片"
    )
    public OHPResponse getSRMImages(
            @Parameter(
                    description = "时间 (格式: yyyy-MM-dd HH:mm)",
                    example = "2025-10-16 09:31",
                    required = false
            )
            @RequestParam(required = false) String dateTime,

            @Parameter(
                    description = "雷达站点ID",
                    example = "Z9475",
                    required = false
            )
            @RequestParam(required = false) String stationId) {

        try {
            // 1. 验证请求参数
            if (stationId == null || stationId.trim().isEmpty()) {
                return createErrorResponse(400, "站号不能为空");
            }

            if (dateTime == null || dateTime.trim().isEmpty()) {
                return createErrorResponse(400, "时间不能为空");
            }

            System.out.printf("查询SRM图片 - 站号: %s, 时间: %s%n", stationId, dateTime);

            // 2. 解析前端传入的北京时间
            LocalDateTime beijingTime = parseBeijingTime(dateTime);
            if (beijingTime == null) {
                return createErrorResponse(400, "时间格式错误，请使用 yyyy-MM-dd HH:mm 格式");
            }

            // 3. 转换为世界时间 (减8小时)
            LocalDateTime utcTime = beijingTime.minusHours(8);
            System.out.printf("时间转换: 北京时间 %s -> 世界时间 %s%n", beijingTime, utcTime);

            // 4. 构建图片目录路径
            String imageDirectory = buildImageDirectory(beijingTime, stationId);
            System.out.printf("查找图片目录: %s%n", imageDirectory);

            // 5. 查找匹配的图片文件
            List<OHPDataItem> dataItems = findImageFiles(imageDirectory, stationId, utcTime);

            if (dataItems.isEmpty()) {
                return createErrorResponse(500, "未找到匹配的SRM图片文件");
            }

            // 6. 返回成功响应
            System.out.printf("SRM图片查询完成，找到 %d 张图片%n", dataItems.size());
            return createSuccessResponse(dataItems);

        } catch (Exception e) {
            System.err.printf("查询SRM图片时发生错误: %s%n", e.getMessage());
            e.printStackTrace();
            return createErrorResponse(500, "查询SRM图片时发生错误: " + e.getMessage());
        }
    }

    /**
     * 创建成功响应
     */
    private OHPResponse createSuccessResponse(List<OHPDataItem> dataItems) {
        OHPResponse response = new OHPResponse();
        response.setCode(200);
        response.setMsg("成功");
        response.setData(dataItems);
        response.setStats(new HashMap<>()); // 空stats对象

        return response;
    }

    /**
     * 创建错误响应
     */
    private OHPResponse createErrorResponse(int code, String message) {
        OHPResponse response = new OHPResponse();
        response.setCode(code);
        response.setMsg(message);
        response.setData(new ArrayList<>());
        response.setStats(new HashMap<>());
        return response;
    }

    /**
     * 解析前端传入的北京时间
     */
    private LocalDateTime parseBeijingTime(String dateTime) {
        try {
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
            return LocalDateTime.parse(dateTime, formatter);
        } catch (DateTimeParseException e) {
            System.out.printf("时间解析失败: %s, 错误: %s%n", dateTime, e.getMessage());
            return null;
        }
    }

    /**
     * 构建图片目录路径
     */
    private String buildImageDirectory(LocalDateTime beijingTime, String stationId) {
        String year = beijingTime.format(DateTimeFormatter.ofPattern("yyyy"));
        String yearMonthDay = beijingTime.format(DateTimeFormatter.ofPattern("yyyyMMdd"));

        String imageDir = String.format("%s/%s/%s/SRM/%s",
                imageRootDirectory, year, yearMonthDay, stationId);

        System.out.printf("构建图片目录: %s/%s/%s/SRM/%s%n",
                imageRootDirectory, year, yearMonthDay, stationId);

        return imageDir;
    }

    /**
     * 查找匹配的图片文件
     */
    private List<OHPDataItem> findImageFiles(String imageDirectory, String stationId, LocalDateTime utcTime) {
        List<OHPDataItem> dataItems = new ArrayList<>();

        File directory = new File(imageDirectory);
        if (!directory.exists() || !directory.isDirectory()) {
            System.out.printf("图片目录不存在: %s%n", imageDirectory);
            return dataItems;
        }

        // 构建目标时间模式 (世界时间)
        String targetDate = utcTime.format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        String targetTime = utcTime.format(DateTimeFormatter.ofPattern("HHmm"));

        System.out.printf("查找图片 - 日期: %s, 时间: %s (世界时间)%n", targetDate, targetTime);

        // 查找所有图片文件
        File[] imageFiles = directory.listFiles((dir, name) ->
                isImageFile(name) && name.contains(stationId) && name.contains(targetDate)
        );

        if (imageFiles == null || imageFiles.length == 0) {
            System.out.printf("目录中没有找到匹配的图片文件: %s%n", imageDirectory);
            return dataItems;
        }

        System.out.printf("找到 %d 个匹配的图片文件%n", imageFiles.length);

        // 精确匹配时间并收集文件路径
        for (File imageFile : imageFiles) {
            String fileName = imageFile.getName();

            // 从文件名中提取时间信息进行匹配 (使用世界时间)
            if (isTimeMatch(fileName, targetTime)) {
                // 使用WebConfig中配置的路径格式
                String fullPath = "download/ohp/" + imageFile.getName();

                // 创建OHPDataItem对象
                OHPDataItem item = new OHPDataItem();
                item.setFullPath(fullPath);
                dataItems.add(item);

                System.out.printf("找到匹配图片: %s%n", fullPath);
            }
        }

        return dataItems;
    }

    /**
     * 判断是否为图片文件
     */
    private boolean isImageFile(String fileName) {
        String lowerFileName = fileName.toLowerCase();
        return lowerFileName.endsWith(".png") ||
                lowerFileName.endsWith(".jpg") ||
                lowerFileName.endsWith(".jpeg") ||
                lowerFileName.endsWith(".gif");
    }

    /**
     * 检查文件名中的时间是否匹配
     */
    private boolean isTimeMatch(String fileName, String targetTime) {
        // SRM图片文件名中包含时间信息，如：Z9475_20251016_0130_SRM_reflectivity.png

        // 方法1: 直接包含时间
        if (fileName.contains("_" + targetTime + "_")) {
            return true;
        }

        // 方法2: 从文件名中提取时间部分进行匹配
        String[] parts = fileName.split("_");
        for (String part : parts) {
            if (part.length() == 4 && part.matches("\\d{4}")) {
                // 可能是时间部分 (HHmm)
                if (part.equals(targetTime)) {
                    return true;
                }
            }
        }

        // 方法3: 如果文件名中包含完整的时间戳
        if (fileName.contains(targetTime)) {
            return true;
        }

        return false;
    }
}