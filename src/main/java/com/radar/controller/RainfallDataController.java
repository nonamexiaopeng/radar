package com.radar.controller;

import com.radar.request.RainfallDataRequest;
import com.radar.response.RainfallDataResponse;
import com.radar.service.RainfallDataService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/radar")
@Tag(name = "新型设备", description = "新型设备数据处理相关接口")
@CrossOrigin(origins = "*", maxAge = 3600) // 添加这个注解

public class RainfallDataController {

    @Autowired
    private RainfallDataService rainfallDataService;

    @GetMapping("/RainfallParser")
    // TODO 将下面两行注释掉
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "成功获取雷达数据"),
            @ApiResponse(responseCode = "400", description = "参数错误"),
            @ApiResponse(responseCode = "500", description = "服务器内部错误")
    })
    @Operation(
            summary = "城市雨量"
    )
    public RainfallDataResponse getRainfallDataByParams(
            @Parameter(description = "站号", example = "C1215", required = true)
            @RequestParam String stationId,

            @Parameter(description = "年份", example = "2023", required = true)
            @RequestParam Integer year,

            @Parameter(description = "月份", example = "6", required = true)
            @RequestParam Integer month)  {
        RainfallDataRequest request = new RainfallDataRequest(stationId, year, month);
        return rainfallDataService.getRainfallData(request);
    }
}