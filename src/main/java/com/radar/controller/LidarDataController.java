package com.radar.controller;

import com.radar.entity.LidarDataItem;
import com.radar.response.LidarProcessResponse;
import com.radar.service.LidarDataService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

@RestController
@RequestMapping("/api/radar")
@Tag(name = "激光雷达", description = "激光雷达数据处理相关接口")
@CrossOrigin(origins = "*", maxAge = 3600)
public class LidarDataController {

    @Autowired
    private LidarDataService lidarDataService;

    /**
     * 处理激光雷达数据接口
     */
    @GetMapping("/LidarDataParser")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "成功处理激光雷达数据"),
            @ApiResponse(responseCode = "400", description = "参数错误"),
            @ApiResponse(responseCode = "500", description = "服务器内部错误")
    })
    @Operation(summary = "激光雷达数据处理")
    public LidarProcessResponse processLidarData(
            @Parameter(description = "开始时间 (格式: yyyyMMddHHmmss)", example = "20251021230000")
            @RequestParam String startTime,

            @Parameter(description = "结束时间 (格式: yyyyMMddHHmmss)", example = "20251022020000")
            @RequestParam String endTime,

            @Parameter(description = "雷达站点ID", example = "52267")
            @RequestParam String stationId,

            @Parameter(description = "数据要素类型", example = "355退偏振比")
            @RequestParam String element) {

        try {
            // 1. 验证请求参数
            if (stationId == null || stationId.trim().isEmpty()) {
                return createErrorResponse(400, "站点ID不能为空");
            }

            if (startTime == null || startTime.trim().isEmpty()) {
                return createErrorResponse(400, "开始时间不能为空");
            }

            if (endTime == null || endTime.trim().isEmpty()) {
                return createErrorResponse(400, "结束时间不能为空");
            }

            if (element == null || element.trim().isEmpty()) {
                return createErrorResponse(400, "数据要素类型不能为空");
            }

            // 验证时间格式
            if (!isValidTimeFormat(startTime) || !isValidTimeFormat(endTime)) {
                return createErrorResponse(400, "时间格式必须为yyyyMMddHHmmss");
            }

            System.out.printf("处理激光雷达数据 - 站号: %s, 开始时间: %s, 结束时间: %s, 要素: %s%n",
                    stationId, startTime, endTime, element);

            // 2. 调用Service处理数据并直接获取文件路径
            String filePath = lidarDataService.processLidarData(stationId, startTime, endTime);

            if (filePath == null) {
                return createErrorResponse(500, "未找到匹配的雷达数据或处理失败");
            }

            // 3. 返回成功响应
            System.out.printf("激光雷达数据处理完成，生成文件: %s%n", filePath);
            return createSuccessResponse(filePath);

        } catch (Exception e) {
            System.err.printf("处理激光雷达数据时发生错误: %s%n", e.getMessage());
            e.printStackTrace();
            return createErrorResponse(500, "处理激光雷达数据时发生错误: " + e.getMessage());
        }
    }

    /**
     * 验证时间格式
     */
    private boolean isValidTimeFormat(String time) {
        return time != null && time.matches("\\d{14}");
    }

    /**
     * 创建成功响应
     */
    private LidarProcessResponse createSuccessResponse(String filePath) {
        LidarProcessResponse response = new LidarProcessResponse();
        response.setCode(200);
        response.setMsg("数据文件已生成");

        // 创建LidarDataItem列表
        List<LidarDataItem> dataItems = new ArrayList<>();
        LidarDataItem item = new LidarDataItem();

        // 直接从文件路径中提取文件名，使用WebConfig中配置的路径格式
        String fileName = filePath.substring(filePath.lastIndexOf(java.io.File.separator) + 1);
        item.setFullPath("download/lidar/" + fileName);

        dataItems.add(item);
        response.setData(dataItems);

        // 设置空的stats
        response.setStats(new HashMap<>());

        return response;
    }

    /**
     * 创建错误响应
     */
    private LidarProcessResponse createErrorResponse(int code, String message) {
        LidarProcessResponse response = new LidarProcessResponse();
        response.setCode(code);
        response.setMsg(message);
        response.setData(new ArrayList<>());
        response.setStats(new HashMap<>());
        return response;
    }
}