package com.radar.entity;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "激光雷达数据项")
public class LidarDataItem {

    @Schema(description = "完整路径", example = "download/lidar/20251021230000_20251022020000_52267.json")
    private String fullPath;
}