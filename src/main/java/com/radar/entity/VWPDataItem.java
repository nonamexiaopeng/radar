package com.radar.entity;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "雷达垂直风廓线数据点")
public class VWPDataItem {

    @Schema(description = "雷达站点ID", example = "Z9475")
    private String stationId;

    @Schema(description = "数据时间(yyyyMMddHHmmss)", example = "20241020093000")
    private String dDatetime;

    @Schema(description = "高度(米)", example = "1500")
    private Integer height;

    @Schema(description = "风向(度)", example = "270")
    private Float wd;

    @Schema(description = "风速(m/s)", example = "12.5")
    private Float wv;
}