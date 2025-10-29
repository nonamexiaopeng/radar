package com.radar.controller;


import com.radar.entity.Result;
import com.radar.service.VILParserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/radar")
@Tag(name = "雷达", description = "雷达数据处理相关接口")
@CrossOrigin(origins = "*", maxAge = 3600)
public class VILParserController {

    @Autowired
    private VILParserService vilParserService;

    @GetMapping("/VILParser")
    @Operation(summary = "垂直累计液态水含量VIL")
    public Result<String> parseVIL(
            @Parameter(description = "雷达站点ID", example = "Z9475", required = false)
            @RequestParam String stationId,
            @Parameter(description = "时间(格式北京时间: yyyy-MM-dd HH:mm)", example = "2025-10-16 08:00", required = false)
            @RequestParam String dateTime) {

        return vilParserService.parseVILFiles(stationId, dateTime);
    }
}