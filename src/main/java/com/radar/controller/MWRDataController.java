package com.radar.controller;


import com.radar.entity.Result;
import com.radar.service.MWRDataService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/radar")
@Tag(name = "雷达", description = "雷达数据处理相关接口")
@CrossOrigin(origins = "*", maxAge = 3600)
public class MWRDataController {

    @Autowired
    private MWRDataService mwrDataService;

    @GetMapping("/MWRParser")
    @Operation(summary = "微波辐射计")
    public Result<String> queryMWRData(
            @Parameter(description = "雷达站点ID", example = "53735")
            @RequestParam String stationId,
            @Parameter(description = "开始时间 (格式世界时间: yyyyMMddHHmm)", example = "202510190000")
            @RequestParam String startTime,
            @Parameter(description = "结束时间 (格式世界时间: yyyyMMddHHmm)", example = "202510200002")
            @RequestParam String endTime,
            @Parameter(description = "最小高度值(米)", example = "0")
            @RequestParam Integer minHeight,
            @Parameter(description = "最大高度值(米)", example = "10000")
            @RequestParam Integer maxHeight) {

        try {
            String heightRange = minHeight + "-" + maxHeight;
            System.out.printf("接收到微波辐射计数据查询请求: 站号=%s, 时间范围=%s 至 %s, 高度范围=%s%n",
                    stationId, startTime, endTime, heightRange);

            // 修改为返回文件路径
            return mwrDataService.getMWRData(stationId, startTime, endTime, heightRange);

        } catch (Exception e) {
            System.out.printf("处理数据查询时发生异常: %s%n", e.getMessage());
            return Result.error("数据查询失败: " + e.getMessage());
        }
    }
}