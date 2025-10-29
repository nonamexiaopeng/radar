package com.radar.controller;

import com.radar.request.NongYeRequest;
import com.radar.response.NongYeResponse;
import com.radar.service.NongYeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/radar")
@Tag(name = "新型设备", description = "新型设备数据处理相关接口")
@CrossOrigin(origins = "*", maxAge = 3600) // 添加这个注解

public class NongYeDataController {

    @Autowired
    private NongYeService nongyeService;

    @GetMapping("/NongYeParser")
    @Operation(
            summary = "农气数据"
    )
    public NongYeResponse getNongyeDataByParams(
            @Parameter(description = "站号", example = "C9212", required = true)
            @RequestParam String stationId,

            @Parameter(description = "年份", example = "2023", required = true)
            @RequestParam Integer year,

            @Parameter(description = "月份", example = "6", required = true)
            @RequestParam Integer month) {
        NongYeRequest request = new NongYeRequest(stationId, year, month);
        return nongyeService.getNongyeData(request);
    }
}