package com.radar.response;

import lombok.Data;
import java.util.List;

@Data
public class RadarDataResponse {
    private Integer code;
    private String msg;
    private List<FileInfo> data;

    public RadarDataResponse(Integer code, String msg, List<FileInfo> data) {
        this.code = code;
        this.msg = msg;
        this.data = data;
    }

    public static RadarDataResponse success(String msg, List<FileInfo> data) {
        return new RadarDataResponse(200, msg, data);
    }

    public static RadarDataResponse error(String msg) {
        return new RadarDataResponse(500, msg, null);
    }

    @Data
    public static class FileInfo {
        private String fullPath;

        public FileInfo(String fullPath) {
            this.fullPath = fullPath;
        }
    }
}