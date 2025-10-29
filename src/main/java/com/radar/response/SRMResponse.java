package com.radar.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.util.List;

@Data
@Schema(description = "SRM雷达数据处理响应")
public class SRMResponse {
    @Schema(description = "处理是否成功", example = "true")
    private boolean success;

    @Schema(description = "处理结果消息", example = "SRM雷达数据处理成功")
    private String message;

    @Schema(description = "生成的雷达图像路径列表")
    private List<String> imagePaths;
}