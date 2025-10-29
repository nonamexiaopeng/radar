package com.radar.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class MWRDataRequest {
    private String stationId;

    private String startTime;

    private String endTime;

    private Integer minHeight;

    private Integer maxHeight;
}