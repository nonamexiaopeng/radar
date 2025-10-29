package com.radar.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data // 用lombok简化get/set，也可手动生成
@Schema(description = "THP雷达数据请求参数")
public class THPRequest {
    @Schema(description = "雷达站号（如Z9475）", example = "Z9475", required = true)
    private String siteCode;

    @Schema(description = "时间（格式：yyyy-MM-dd HH:mm）", example = "2025-10-16 08:00", required = true)
    private String dateTime;
}