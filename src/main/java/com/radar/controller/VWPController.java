package com.radar.controller;

import com.radar.response.VWPResponse;
import com.radar.service.VWPService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/radar")
// TODO 将下面一行注释掉
@Tag(name = "雷达", description = "雷达数据处理相关接口")
@CrossOrigin(origins = "*", maxAge = 3600) // 添加这个注解

public class VWPController {

    @Autowired
    private VWPService VWPService;

    /**
     * 解析雷达数据接口 - 返回格式与示例一致
     */
    @GetMapping("/VWPParser")
    // TODO 将下面两行注释掉
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "成功获取雷达数据"),
            @ApiResponse(responseCode = "400", description = "参数错误"),
            @ApiResponse(responseCode = "500", description = "服务器内部错误")
    })
    @Operation(
            summary = "风廓线雷达"
    )
    public VWPResponse parseVWP(
            @Parameter(
                    description = "开始时间 (格式: yyyy-MM-dd HH:mm)",
                    example = "2025-10-16 06:20",
                    required = false
            )
            @RequestParam(required = false) String startTime,

            @Parameter(
                    description = "结束时间 (格式: yyyy-MM-dd HH:mm)",
                    example = "2025-10-16 10:30",
                    required = false
            )
            @RequestParam(required = false) String endTime,

            @Parameter(
                    description = "最小高度值(米)",
                    example = "100",
                    required = false
            )
            @RequestParam(required = false) Integer minHeight,

            @Parameter(
                    description = "最大高度值(米)",
                    example = "4000",
                    required = false
            )
            @RequestParam(required = false) Integer maxHeight,

            @Parameter(
                    description = "雷达站点ID",
                    example = "Z9475",
                    required = false
            )
            @RequestParam(required = false) String stationId) {

        return VWPService.parseRadarData(startTime, endTime, minHeight, maxHeight, stationId);    }


}