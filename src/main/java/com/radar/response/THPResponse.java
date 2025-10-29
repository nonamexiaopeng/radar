package com.radar.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.util.List;

@Data
@Schema(description = "THP雷达数据处理响应")
public class THPResponse {
    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public List<String> getImagePaths() {
        return imagePaths;
    }

    public void setImagePaths(List<String> imagePaths) {
        this.imagePaths = imagePaths;
    }

    @Schema(description = "处理是否成功", example = "true")
    private boolean success;

    @Schema(description = "处理结果消息", example = "THP雷达数据处理成功")
    private String message;

    @Schema(description = "生成的雷达图像路径列表")
    private List<String> imagePaths;
}