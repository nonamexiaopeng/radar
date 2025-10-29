package com.radar.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "SRM雷达数据请求参数")
public class SRMRequest {
    @Schema(description = "雷达站号（如Z9475）", example = "Z9475", required = true)
    private String siteCode;

    @Schema(description = "时间（格式：yyyy-MM-dd HH:mm）", example = "2025-10-16 08:00", required = true)
    private String dateTime;
}