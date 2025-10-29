package com.radar.response;


import com.radar.entity.LidarDataItem;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.util.List;
import java.util.Map;

@Data
@Schema(description = "激光雷达处理响应对象")
public class LidarProcessResponse {

    @Schema(description = "状态码", example = "200")
    private Integer code;

    @Schema(description = "状态消息", example = "数据文件已生成")
    private String msg;

    @Schema(description = "激光雷达数据列表")
    private List<LidarDataItem> data;

    @Schema(description = "统计信息")
    private Map<String, Object> stats;
}