package com.radar.response;


import com.radar.entity.MWRProfileData;
import lombok.Data;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.ArrayList;
import java.util.List;

@Data
public class MWRDataResponse {
    @JsonProperty("success")
    private Boolean success;

    @JsonProperty("data")
    private List<MWRProfileData> data;

    @JsonProperty("msg")
    private String msg = "查询成功！";

    @JsonProperty("error")
    private String error = null;

    // 默认构造方法
    public MWRDataResponse() {
        this.success = false;
        this.msg = "";
        this.error = null;
        this.data = new ArrayList<>();
    }

}

