package com.radar.response;



import com.radar.entity.OHPDataItem;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.util.List;
import java.util.Map;

@Data
@Schema(description = "雷达数据响应对象")
public class OHPResponse {

    @Schema(description = "状态码", example = "200")
    private Integer code;

    @Schema(description = "状态消息", example = "成功")
    private String msg;

    @Schema(description = "雷达数据列表")
    private List<OHPDataItem> data;

    @Schema(description = "统计信息")
    private Map<String, Object> stats;


}