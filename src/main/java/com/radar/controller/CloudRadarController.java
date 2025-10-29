package com.radar.controller;


import com.radar.entity.Result;
import com.radar.service.CloudRadarParserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/radar")
@Tag(name = "云雷达", description = "云雷达基数据解析接口")
@CrossOrigin(origins = "*", maxAge = 3600)
public class CloudRadarController {

    @Autowired
    private CloudRadarParserService cloudRadarParserService;

    @GetMapping("/cloudRadarParse")
    @Operation(
            summary = "解析云雷达基数据文件",
            description = "根据站点ID和时间解析云雷达的原始基数据文件"
    )
    public Result<String> parseCloudRadarData(
            @Parameter(
                    description = "雷达站点ID",
                    example = "53463",
                    required = true
            )
            @RequestParam String stationId,
            @Parameter(
                    description = "时间(格式北京时间: yyyy-MM-dd HH:mm)",
                    example = "2025-10-23 08:00",
                    required = true
            )
            @RequestParam String dateTime) {

        return cloudRadarParserService.parseCloudRadarFiles(stationId, dateTime);
    }
}