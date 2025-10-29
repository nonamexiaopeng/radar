package com.radar.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {
    
    @Value("${file.storage.vwp-path:C:/zhwy/json/vwp}")
    private String vwpStoragePath;
    
    @Value("${file.storage.nongye-path:C:/zhwy/json/nongye}")
    private String nongyeStoragePath;
    @Value("${lidar.binary.root-path}")
    private String lidarStoragePath;
    @Value("${file.storage.base-path}")
    private String baseStoragePath;
    @Value("${file.storage.rainfall-path:C:/zhwy/json/rainfall}")
    private String rainfallStoragePath;
    @Value("${file.storage.raindrop-path:C:/zhwy/json/raindrop}")
    private String raindropStoragePath;
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // 映射VWP文件目录
        registry.addResourceHandler("/download/vwp/**")
                .addResourceLocations("file:" + vwpStoragePath + "/");
        
        // 映射农气文件目录
        registry.addResourceHandler("/download/nongye/**")
                .addResourceLocations("file:" + nongyeStoragePath + "/");
        // 映射激光雷达文件目录
        registry.addResourceHandler("/download/lidar/**")
                .addResourceLocations("file:" + lidarStoragePath + "/");
// 映射VIL文件目录
        registry.addResourceHandler("/download/vil/**")
                .addResourceLocations("file:" + baseStoragePath + "/vil/");
        // 映射CR文件目录
        registry.addResourceHandler("/download/cr/**")
                .addResourceLocations("file:" + baseStoragePath + "/cr/");
        // 映射MWR文件目录
        registry.addResourceHandler("/download/mwr/**")
                .addResourceLocations("file:" + baseStoragePath + "/mwr/");
        // 映射CM文件目录 (碳监测)
        registry.addResourceHandler("/download/cm/**")
                .addResourceLocations("file:" + baseStoragePath + "/cm/");
        // 映射ST文件目录 (集沙仪)
        registry.addResourceHandler("/download/st/**")
                .addResourceLocations("file:" + baseStoragePath + "/st/");
        // 映射CLOUDRADAR文件目录 (云雷达)
        registry.addResourceHandler("/download/cloudradar/**")
                .addResourceLocations("file:" + baseStoragePath + "/cloudradar/");
// 映射雨量文件目录
        registry.addResourceHandler("/download/rainfall/**")
                .addResourceLocations("file:" + rainfallStoragePath + "/");
        // 映射雨滴谱文件目录
        registry.addResourceHandler("/download/raindrop/**")
                .addResourceLocations("file:" + raindropStoragePath + "/");
        // 添加日志输出
        System.out.println("雨滴谱静态资源映射: " + raindropStoragePath + " -> /download/raindrop/");
        System.out.println("VIL文件映射: " + baseStoragePath + "/vil/ -> /download/vil/");
        System.out.println("CR文件映射: " + baseStoragePath + "/cr/ -> /download/cr/");
        System.out.println("MWR文件映射: " + baseStoragePath + "/mwr/ -> /download/mwr/");
        System.out.println("CM文件映射: " + baseStoragePath + "/cm/ -> /download/cm/");
        System.out.println("ST文件映射: " + baseStoragePath + "/st/ -> /download/st/");
        System.out.println("CLOUDRADAR文件映射: " + baseStoragePath + "/cloudradar/ -> /download/cloudradar/");
        System.out.println("激光雷达静态资源映射: " + lidarStoragePath + " -> /download/lidar/");
        System.out.println("VWP静态资源映射: " + vwpStoragePath + " -> /download/vwp/");
        System.out.println("农气静态资源映射: " + nongyeStoragePath + " -> /download/nongye/");
        System.out.println("雨量静态资源映射: " + rainfallStoragePath + " -> /download/rainfall/");
    }
}