package com.radar.controller;

import com.radar.request.RadarRequest;
import com.radar.response.RadarDataResponse;
import com.radar.service.RadarDataService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/radar")
@Tag(name = "垂直观测数据", description = "垂直观测数据接口")
@CrossOrigin(origins = "*", maxAge = 3600)
public class RadarController {

    @Autowired
    private RadarDataService radarDataService;

    /**
     * 解析雷达观测数据 - 统一接口
     */
    @PostMapping("/OBSParser")
    @Operation(summary = "风廓线雷达")
    public RadarDataResponse parseOBS(
            @Parameter(description = "数据类型：ROBS(雷达观测) 或 OOBS(其他观测)", example = "ROBS", required = true)
            @RequestParam String type,
            
            @Parameter(description = "开始时间，格式：yyyyMMddHHmmss", example = "20251021230000", required = true)
            @RequestParam String startTime,
            
            @Parameter(description = "结束时间，格式：yyyyMMddHHmmss", example = "20251021233000", required = true)
            @RequestParam String endTime,
            
            @Parameter(description = "站点编号", example = "54234", required = true)
            @RequestParam String stationId,
            
            @Parameter(description = "时间间隔（分钟）", example = "10", required = false)
            @RequestParam(required = false) Integer interval) {
        
        RadarRequest request = new RadarRequest(stationId, startTime, endTime, interval);
        return radarDataService.parseOBSData(type, request);
    }
}