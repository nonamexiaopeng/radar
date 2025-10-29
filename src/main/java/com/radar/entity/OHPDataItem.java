package com.radar.entity;

import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;

@Data
@Schema(description = "雷达数据项")
public class OHPDataItem {

    @Schema(description = "完整路径", example = "download/vwp/vwp_all_all_all_20251027_161121.json")
    private String fullPath;
}