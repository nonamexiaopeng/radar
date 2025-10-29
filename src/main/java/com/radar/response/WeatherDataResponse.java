package com.radar.response;

import lombok.Data;
import java.util.List;

@Data
public class WeatherDataResponse {
    private Integer code;
    private String msg;
    private List<FileInfo> data;

    public WeatherDataResponse(Integer code, String msg, List<FileInfo> data) {
        this.code = code;
        this.msg = msg;
        this.data = data;
    }

    public static WeatherDataResponse success(String msg, List<FileInfo> data) {
        return new WeatherDataResponse(200, msg, data);
    }

    public static WeatherDataResponse error(String msg) {
        return new WeatherDataResponse(500, msg, null);
    }

    @Data
    public static class FileInfo {
        private String fullPath;

        public FileInfo(String fullPath) {
            this.fullPath = fullPath;
        }
    }
}