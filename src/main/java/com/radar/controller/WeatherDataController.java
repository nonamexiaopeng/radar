package com.radar.controller;

import com.radar.response.WeatherDataResponse;
import com.radar.service.WeatherDataService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/radar")
@CrossOrigin(origins = "*") // 允许跨域访问
@Tag(name = "雨滴谱")
public class WeatherDataController {
    
    private final WeatherDataService weatherDataService;
    
    public WeatherDataController(WeatherDataService weatherDataService) {
        this.weatherDataService = weatherDataService;
    }
    
    /**
     * 获取降水数据 - GET方式
     */
    @GetMapping("/PrecipitationParser")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "成功处理雨滴谱数据"),
            @ApiResponse(responseCode = "400", description = "参数错误"),
            @ApiResponse(responseCode = "500", description = "服务器内部错误")
    })
    @Operation(summary = "雨滴谱数据")
    public WeatherDataResponse getPrecipitationData(
            @RequestParam(defaultValue = "20251023000000") String times,
            @RequestParam(defaultValue = "Province,Cnty,Station_Name,Country,Town_code,Station_levl,D_SOURCE_ID,COUNTRYCODE,V_ACODE_4SEARCH,REGIONCODE,NetCode,City,Town,Admin_Code_CHN,Station_Id_C,Lat,Lon,Alti,DATA_ID,Datetime,IYMDHM,RYMDHM,UPDATE_TIME,Year,Mon,Day,Hour,REP_CORR_ID") String elements,
            @RequestParam(required = false) String staLevels,
            @RequestParam(required = false) String eleValueRanges,
            @RequestParam(required = false) String orderBy) {
        
        Map<String, String> params = new HashMap<>();
        params.put("times", times);
        params.put("elements", elements);
        
        if (staLevels != null) params.put("staLevels", staLevels);
        if (eleValueRanges != null) params.put("eleValueRanges", eleValueRanges);
        if (orderBy != null) params.put("orderBy", orderBy);
        
        return weatherDataService.fetchWeatherData(params);
    }
}