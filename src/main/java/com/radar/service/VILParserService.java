package com.radar.service;


import com.radar.entity.Result;
import com.radar.response.VILDataResponse;
import com.radar.util.RadarFileStorageUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

@Slf4j
@Service
public class VILParserService {

    @Value("${radar.data-directory}")
    private String vilBaseDirectory;

    @Autowired
    private RadarFileStorageUtil fileStorageUtil;

    /**
     * 修改返回类型为文件路径
     */
    public Result<String> parseVILFiles(String siteCode, String dateTime) {
        log.info("开始解析VIL文件 - 站号: {}, 时间: {} (北京时间)", siteCode, dateTime);

        try {
            // 1. 解析前端传入的北京时间
            LocalDateTime beijingTime = parseBeijingTime(dateTime);
            if (beijingTime == null) {
                return Result.error("时间格式错误，请使用 yyyy-MM-dd HH:mm 格式");
            }

            // 2. 转换为世界时间 (减8小时)
            LocalDateTime utcTime = beijingTime.minusHours(8);
            log.info("时间转换: 北京时间 {} -> 世界时间 {}", beijingTime, utcTime);

            // 3. 构建完整的文件路径
            String filePath = buildFilePath(beijingTime, siteCode);
            log.info("查找文件路径: {}", filePath);

            File directory = new File(filePath);
            if (!directory.exists() || !directory.isDirectory()) {
                log.error("文件目录不存在: {}", filePath);
                return Result.error("文件目录不存在: " + filePath);
            }

            // 4. 构建目标文件名模式 (世界时间)
            String targetTimePattern = utcTime.format(DateTimeFormatter.ofPattern("yyyyMMddHHmm"));
            log.info("目标文件名时间模式: {}", targetTimePattern);

            // 5. 查找匹配的文件
            File targetFile = findTargetFile(directory, siteCode, targetTimePattern);
            if (targetFile == null) {
                return Result.error("未找到匹配的VIL文件，目标时间: " + targetTimePattern);
            }

            // 6. 解析匹配的文件
            log.info("开始解析文件: {}", targetFile.getName());
            Map<String, Object> parsedData = parseSingleVILFile(targetFile);
            VILDataResponse response = convertToResponse(parsedData);

            // 7. 保存为JSON文件并返回路径
            String fileUrl = saveVILDataToJson(response, siteCode, dateTime);

            log.info("VIL数据处理完成，文件路径: {}", fileUrl);
            return Result.success(fileUrl);

        } catch (Exception e) {
            log.error("解析VIL文件时发生错误: {}", e.getMessage(), e);
            return Result.error("解析VIL文件时发生错误: " + e.getMessage());
        }
    }

    /**
     * 保存VIL数据为JSON文件
     */
    private String saveVILDataToJson(VILDataResponse data, String stationId, String dateTime) throws Exception {
        // 构建完整数据对象，包含元信息
        Map<String, Object> resultData = new HashMap<>();
        resultData.put("metadata", createMetadata(stationId, dateTime));
        resultData.put("gridInfo", createGridInfo(data));
        resultData.put("data", data.getData());

        // 使用工具类保存文件
        return fileStorageUtil.saveDataAsJsonFile(
                resultData,
                "VIL",
                stationId,
                dateTime,
                dateTime  // 开始时间和结束时间相同
        );
    }

    /**
     * 创建元数据
     */
    private Map<String, Object> createMetadata(String stationId, String dateTime) {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("productType", "VIL");
        metadata.put("stationId", stationId);
        metadata.put("dateTime", dateTime);
        metadata.put("description", "垂直累计液态水含量数据");
        metadata.put("unit", "kg/m²");
        return metadata;
    }

    /**
     * 创建网格信息
     */
    private Map<String, Object> createGridInfo(VILDataResponse data) {
        Map<String, Object> gridInfo = new HashMap<>();
        gridInfo.put("ymin", data.getYmin());
        gridInfo.put("xmin", data.getXmin());
        gridInfo.put("xcell", data.getXcell());
        gridInfo.put("ymax", data.getYmax());
        gridInfo.put("xmax", data.getXmax());
        gridInfo.put("rows", data.getRows());
        gridInfo.put("ycell", data.getYcell());
        gridInfo.put("cols", data.getCols());
        gridInfo.put("expInfo", data.getExpInfo());
        return gridInfo;
    }

    /**
     * 查找目标文件
     */
    private File findTargetFile(File directory, String siteCode, String targetTimePattern) {
        File[] binFiles = directory.listFiles((dir, name) ->
                name.toLowerCase().endsWith(".bin") &&
                        name.contains("_" + siteCode + "_") &&
                        name.contains(targetTimePattern.substring(0, 8)) // 匹配年月日
        );

        if (binFiles == null || binFiles.length == 0) {
            log.warn("目录中没有找到匹配的.bin文件: {}", directory.getAbsolutePath());
            return null;
        }

        log.info("找到 {} 个匹配的.bin文件", binFiles.length);

        // 精确匹配文件名中的时间 (精确到分钟)
        for (File binFile : binFiles) {
            String fileName = binFile.getName();
            String[] parts = fileName.split("_");
            if (parts.length >= 5) {
                String fileTimeStr = parts[4]; // 20251016000047
                if (fileTimeStr.length() >= 12) {
                    String fileTimePattern = fileTimeStr.substring(0, 12); // yyyyMMddHHmm
                    log.info("文件 {} 中的时间: {}", fileName, fileTimePattern);

                    if (fileTimePattern.equals(targetTimePattern)) {
                        log.info("找到精确匹配的文件: {}", fileName);
                        return binFile;
                    }
                }
            }
        }

        log.warn("未找到时间精确匹配的文件，目标时间: {}", targetTimePattern);
        // 如果没有精确匹配，返回第一个文件（用于测试）
        if (binFiles.length > 0) {
            File firstFile = binFiles[0];
            log.info("使用第一个文件作为替代: {}", firstFile.getName());
            return firstFile;
        }

        return null;
    }


    /**
     * 解析前端传入的北京时间
     * @param dateTime 格式: "2025-10-16 09:31" (精确到分钟)
     * @return LocalDateTime对象
     */
    private LocalDateTime parseBeijingTime(String dateTime) {
        try {
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
            return LocalDateTime.parse(dateTime, formatter);
        } catch (DateTimeParseException e) {
            System.out.printf("时间解析失败: %s, 错误: %s%n", dateTime, e.getMessage());
            return null;
        }
    }

    private Map<String, Object> parseSingleVILFile(File file) {
        System.out.printf("=== 开始解析VIL文件: %s ===%n", file.getName());
        Map<String, Object> resultData = new HashMap<>();

        try (FileInputStream fis = new FileInputStream(file);
             DataInputStream dis = new DataInputStream(fis)) {

            byte[] fileData = new byte[fis.available()];
            dis.readFully(fileData);
            ByteBuffer buffer = ByteBuffer.wrap(fileData);
            buffer.order(ByteOrder.LITTLE_ENDIAN);

            System.out.printf("文件大小: %d 字节%n", fileData.length);

            // 跳过通用头块 (32字节)
            byte[] genericHeader = new byte[32];
            buffer.get(genericHeader);

            // 站点配置块 (128字节)
            byte[] siteConfig = new byte[128];
            buffer.get(siteConfig);
            ByteBuffer siteBuffer = ByteBuffer.wrap(siteConfig);
            siteBuffer.order(ByteOrder.LITTLE_ENDIAN);

            // 站号 (8字节)
            byte[] siteCodeBytes = new byte[8];
            siteBuffer.get(siteCodeBytes);
            String siteCode = new String(siteCodeBytes).trim();
            resultData.put("site_code", siteCode);
            System.out.printf("解析到站号: '%s'%n", siteCode);

            // 站点名称 (32字节)
            byte[] siteNameBytes = new byte[32];
            siteBuffer.get(siteNameBytes);
            String siteName = new String(siteNameBytes).trim();
            resultData.put("site_name", siteName);
            System.out.printf("解析到站点名称: '%s'%n", siteName);

            // 经纬度
            float latitude = siteBuffer.getFloat();
            float longitude = siteBuffer.getFloat();
            resultData.put("latitude", latitude);
            resultData.put("longitude", longitude);
            System.out.printf("纬度: %.5f°%n", latitude);
            System.out.printf("经度: %.5f°%n", longitude);

            // 天线高度和地面高度
            int antennaHeight = siteBuffer.getInt();
            int groundHeight = siteBuffer.getInt();
            resultData.put("antenna_height", antennaHeight);
            resultData.put("ground_height", groundHeight);
            System.out.printf("解析到高度: 天线高度=%d米, 地面高度=%d米%n", antennaHeight, groundHeight);

            // 工作频率
            float frequency = siteBuffer.getFloat();
            resultData.put("frequency", frequency);
            System.out.printf("工作频率: %.2f兆赫%n", frequency);

            // 波束宽度
            float beamWidthHori = siteBuffer.getFloat();
            float beamWidthVert = siteBuffer.getFloat();
            System.out.printf("水平波束宽度: %.2f度%n", beamWidthHori);
            System.out.printf("垂直波束宽度: %.2f度%n", beamWidthVert);
            resultData.put("beam_width_horizontal", beamWidthHori);
            resultData.put("beam_width_vertical", beamWidthVert);

            // RDA版本号
            int rdaVersion = siteBuffer.getInt();
            System.out.printf("RDA版本号: %d%n", rdaVersion);
            resultData.put("rda_version", rdaVersion);

            // 雷达类型
            short radarType = siteBuffer.getShort();
            System.out.printf("雷达类型: %d%n", radarType);
            resultData.put("radar_type", radarType);

            // 跳过剩余字节 (52字节)
            byte[] siteRemaining = new byte[52];
            siteBuffer.get(siteRemaining);

            // 公共数据块-任务配置块 (256字节)
            System.out.println("\n=== 任务配置块 ===");
            byte[] taskConfig = new byte[256];
            buffer.get(taskConfig);
            ByteBuffer taskBuffer = ByteBuffer.wrap(taskConfig);
            taskBuffer.order(ByteOrder.LITTLE_ENDIAN);

            // 任务名称 (32字节)
            byte[] taskNameBytes = new byte[32];
            taskBuffer.get(taskNameBytes);
            String taskName = new String(taskNameBytes).trim();
            resultData.put("task_name", taskName);
            System.out.printf("任务名称: '%s'%n", taskName);

            // 跳过任务描述 (128字节)
            byte[] taskDescriptionBytes = new byte[128];
            taskBuffer.get(taskDescriptionBytes);
            String taskDescription = new String(taskDescriptionBytes).trim();
            if (!taskDescription.isEmpty()) {
                System.out.printf("任务描述: '%s'%n", taskDescription);
                resultData.put("task_description", taskDescription);
            }

            // 极化方式
            int polarizationType = taskBuffer.getInt();
            resultData.put("polarization_type", polarizationType);
            System.out.printf("解析到极化方式: %d%n", polarizationType);

            // 扫描任务类型
            int scanType = taskBuffer.getInt();
            resultData.put("scan_type", scanType);
            System.out.printf("解析到扫描任务类型: %d%n", scanType);

            // 脉冲宽度
            int pulseWidth = taskBuffer.getInt();
            resultData.put("pulse_width", pulseWidth);
            System.out.printf("解析到脉冲宽度: %d纳秒%n", pulseWidth);

            // 扫描开始时间
            int scanStartTime = taskBuffer.getInt();
            System.out.printf("扫描开始时间: %d (UTC秒)%n", scanStartTime);
            LocalDateTime scanDateTime = convertUnixTimeToLocalDateTime(scanStartTime);
            if (scanDateTime != null) {
                System.out.printf("扫描开始时间: %s%n", scanDateTime);
                resultData.put("scan_start_time", scanDateTime);
            }

            // 扫描层数
            int cutNumber = taskBuffer.getInt();
            resultData.put("cut_number", cutNumber);
            System.out.printf("解析到扫描层数: %d%n", cutNumber);

            // 跳过剩余字节 (9*4 + 40 = 76字节)
            byte[] taskRemaining = new byte[76];
            taskBuffer.get(taskRemaining);

            // 公共数据块-扫描配置块
            System.out.printf("\n=== 扫描配置块 (%d层) ===%n", cutNumber);
            for (int i = 0; i < cutNumber; i++) {
                int processMode = buffer.getInt();
                System.out.printf("扫描层 #%d - 处理模式: %d%n", i + 1, processMode);

                // 跳过252字节
                byte[] cutRemaining = new byte[252];
                buffer.get(cutRemaining);
            }

            // 产品头信息 (128字节)
            System.out.println("\n=== 产品头信息块 ===");
            byte[] productHeader = new byte[128];
            buffer.get(productHeader);
            ByteBuffer productBuffer = ByteBuffer.wrap(productHeader);
            productBuffer.order(ByteOrder.LITTLE_ENDIAN);

            int productType = productBuffer.getInt();
            resultData.put("product_type", productType);
            System.out.printf("解析到产品类型: %d%n", productType);

            // 产品名称 (32字节)
            byte[] productNameBytes = new byte[32];
            productBuffer.get(productNameBytes);
            String productName = new String(productNameBytes).trim();
            resultData.put("product_name", productName);
            System.out.printf("解析到产品名称: '%s'%n", productName);

            // 产品生成时间
            int generationTime = productBuffer.getInt();
            System.out.printf("产品生成时间: %d (UTC秒)%n", generationTime);
            LocalDateTime generationDateTime = convertUnixTimeToLocalDateTime(generationTime);
            if (generationDateTime != null) {
                System.out.printf("产品生成时间: %s%n", generationDateTime);
                resultData.put("generation_time", generationDateTime);
            }

            // 扫描开始时间
            int productScanStartTime = productBuffer.getInt();
            System.out.printf("产品扫描开始时间: %d (UTC秒)%n", productScanStartTime);

            // 数据起始时间
            int dataStartTime = productBuffer.getInt();
            System.out.printf("数据起始时间: %d (UTC秒)%n", dataStartTime);

            // 数据结束时间
            int dataEndTime = productBuffer.getInt();
            System.out.printf("数据结束时间: %d (UTC秒)%n", dataEndTime);

            // 投影类型
            int projectionType = productBuffer.getInt();
            System.out.printf("投影类型: %d%n", projectionType);
            resultData.put("projection_type", projectionType);

            // 数据类型
            int dataType1 = productBuffer.getInt();
            int dataType2 = productBuffer.getInt();
            System.out.printf("数据类型#1: %d%n", dataType1);
            System.out.printf("数据类型#2: %d%n", dataType2);
            resultData.put("data_type1", dataType1);
            resultData.put("data_type2", dataType2);

            // 跳过保留字段 (64字节)
            byte[] reserved = new byte[64];
            productBuffer.get(reserved);

            // 产品参数块 (64字节) - VIL产品此块全为空
            System.out.println("\n=== 产品参数块 ===");
            byte[] productParam = new byte[64];
            buffer.get(productParam);
            System.out.println("VIL产品参数块: 64字节全为空");

            // 栅格头信息解析 (64字节)
            Map<String, Object> rasterHeader = parseRasterHeader(buffer);
            resultData.put("raster_header", rasterHeader);

            // 解析VIL数据
            List<List<Float>> vilData = parseVILData(buffer, rasterHeader);
            resultData.put("vil_data", vilData);

            System.out.printf("=== VIL文件解析完成: %s ===%n", file.getName());

        } catch (Exception e) {
            System.out.printf("解析VIL文件失败: %s%n", file.getName());
            e.printStackTrace();
            throw new RuntimeException("解析VIL文件失败: " + file.getName(), e);
        }

        return resultData;
    }

    private Map<String, Object> parseRasterHeader(ByteBuffer buffer) {
        System.out.println("--- 开始解析栅格头信息 ---");
        Map<String, Object> rasterHeader = new HashMap<>();

        int dataType = buffer.getInt();
        rasterHeader.put("data_type", dataType);
        System.out.printf("数据类型: %d%n", dataType);

        int scale = buffer.getInt();
        rasterHeader.put("scale", scale);
        System.out.printf("比例(Scale): %d%n", scale);

        int offset = buffer.getInt();
        rasterHeader.put("offset", offset);
        System.out.printf("偏移量(Offset): %d%n", offset);

        short binLength = buffer.getShort();
        rasterHeader.put("bin_length", binLength);
        System.out.printf("库长(Bin Length): %d 字节%n", binLength);

        short flags = buffer.getShort();
        rasterHeader.put("flags", flags);
        System.out.printf("标志位(Flags): %d%n", flags);

        int rowResolution = buffer.getInt();
        rasterHeader.put("row_resolution", rowResolution);
        System.out.printf("横轴分辨率: %d 米%n", rowResolution);

        int columnResolution = buffer.getInt();
        rasterHeader.put("column_resolution", columnResolution);
        System.out.printf("纵轴分辨率: %d 米%n", columnResolution);

        int rowSideLength = buffer.getInt();
        rasterHeader.put("row_side_length", rowSideLength);
        System.out.printf("横轴边长(行数): %d%n", rowSideLength);

        int columnSideLength = buffer.getInt();
        rasterHeader.put("column_side_length", columnSideLength);
        System.out.printf("纵轴边长(列数): %d%n", columnSideLength);

        // 跳过最大值、最小值等相关字段 (32字节)
        buffer.position(buffer.position() + 32);

        System.out.println("--- 栅格头信息解析完成 ---");
        return rasterHeader;
    }

    private List<List<Float>> parseVILData(ByteBuffer buffer, Map<String, Object> rasterHeader) throws IOException {
        System.out.println("--- 开始解析VIL栅格数据 ---");

        int rows = (int) rasterHeader.get("row_side_length");
        int cols = (int) rasterHeader.get("column_side_length");
        int scale = (int) rasterHeader.get("scale");
        int offset = (int) rasterHeader.get("offset");
        short binLength = (short) rasterHeader.get("bin_length");

        System.out.printf("栅格数据尺寸: %d x %d = %d 像素%n", rows, cols, rows * cols);
        System.out.printf("每个像素占: %d 字节%n", binLength);
        System.out.printf("使用的解码公式: 物理值 = (编码值 - %d) / %d%n", offset, scale);

        List<List<Float>> vilData = new ArrayList<>();
        int totalPixels = rows * cols;
        int zeroCount = 0;
        int fiveCount = 0;
        int otherCount = 0;

        for (int i = 0; i < rows; i++) {
            List<Float> rowData = new ArrayList<>();
            for (int j = 0; j < cols; j++) {
                int encodedValue;
                if (binLength == 1) {
                    encodedValue = buffer.get() & 0xFF;
                } else if (binLength == 2) {
                    encodedValue = buffer.getShort() & 0xFFFF;
                } else {
                    throw new IOException("不支持的库长: " + binLength);
                }

                if (encodedValue == 0) zeroCount++;
                else if (encodedValue == 5) fiveCount++;
                else otherCount++;

                float physicalValue;
                if (scale == 0) {
                    physicalValue = 0.0f;
                } else {
                    physicalValue = (encodedValue - offset) / (float) scale;
                }
                rowData.add(physicalValue);
            }
            vilData.add(rowData);
        }

        // 输出统计信息
        System.out.printf("\n=== 详细编码值统计 ===%n");
        System.out.printf("  0值: %d (%.4f%%)%n", zeroCount, zeroCount*100.0/totalPixels);
        System.out.printf("  5值: %d (%.4f%%)%n", fiveCount, fiveCount*100.0/totalPixels);
        System.out.printf("  其他值: %d (%.6f%%)%n", otherCount, otherCount*100.0/totalPixels);

        System.out.println("--- VIL栅格数据解析完成 ---");
        return vilData;
    }

    private VILDataResponse convertToResponse(Map<String, Object> parsedData) {
        System.out.println("开始转换数据为响应格式");

        VILDataResponse response = new VILDataResponse();

        try {
            // 获取基础数据
            float latitude = (float) parsedData.get("latitude");
            float longitude = (float) parsedData.get("longitude");
            Map<String, Object> rasterHeader = (Map<String, Object>) parsedData.get("raster_header");
            List<List<Float>> vilData = (List<List<Float>>) parsedData.get("vil_data");
            Object scanTimeObj = parsedData.get("scan_start_time");

            // 计算地理范围
            int rows = (int) rasterHeader.get("row_side_length");
            int cols = (int) rasterHeader.get("column_side_length");
            int rowResolution = (int) rasterHeader.get("row_resolution");
            int columnResolution = (int) rasterHeader.get("column_resolution");

            // 转换为度 (近似转换，1度≈111km)
            double ycell = rowResolution / 111000.0;
            double xcell = columnResolution / (111000.0 * Math.cos(Math.toRadians(latitude)));

            response.setYmin(latitude - (rows * ycell / 2));
            response.setYmax(latitude + (rows * ycell / 2));
            response.setXmin(longitude - (cols * xcell / 2));
            response.setXmax(longitude + (cols * xcell / 2));
            response.setXcell(xcell);
            response.setYcell(ycell);
            response.setRows(rows);
            response.setCols(cols);

            System.out.printf("计算地理范围: 纬度[%.5f ~ %.5f], 经度[%.5f ~ %.5f]%n",
                    response.getYmin(), response.getYmax(), response.getXmin(), response.getXmax());
            System.out.printf("分辨率: 经度方向=%.6f°, 纬度方向=%.6f°%n", xcell, ycell);
            System.out.printf("栅格尺寸: %d行 x %d列%n", rows, cols);

            // 转换二维数据为一维数组
            List<Float> flatData = new ArrayList<>();
            for (List<Float> row : vilData) {
                flatData.addAll(row);
            }
            response.setData(flatData);
            System.out.printf("数据转换完成: %d个数据点%n", flatData.size());

            // 设置扫描时间作为额外信息
            if (scanTimeObj != null) {
                String scanTimeStr = scanTimeObj.toString();
                response.setExpInfo("扫描开始时间: " + scanTimeStr);
                System.out.printf("设置扫描时间: %s%n", scanTimeStr);
            } else {
                response.setExpInfo("扫描时间信息缺失");
                System.out.println("警告: 扫描时间信息缺失");
            }

            System.out.println("数据转换完成");

        } catch (Exception e) {
            System.out.printf("数据转换失败: %s%n", e.getMessage());
            e.printStackTrace();
            throw new RuntimeException("数据转换失败", e);
        }

        return response;
    }

    private LocalDateTime convertUnixTimeToLocalDateTime(int unixTime) {
        try {
            return Instant.ofEpochSecond(unixTime)
                    .atZone(ZoneId.of("UTC"))
                    .toLocalDateTime();
        } catch (Exception e) {
            System.out.printf("时间转换失败: %d%n", unixTime);
            e.printStackTrace();
            return null;
        }
    }
    /**
     * 构建完整的文件路径
     * 格式: 基础目录/yyyy/yyyyMM/yyyyMMdd/VIL/站号/
     */
    private String buildFilePath(LocalDateTime beijingTime, String siteCode) {
        String year = beijingTime.format(DateTimeFormatter.ofPattern("yyyy"));
        String yearMonth = beijingTime.format(DateTimeFormatter.ofPattern("yyyyMM"));
        String yearMonthDay = beijingTime.format(DateTimeFormatter.ofPattern("yyyyMMdd"));

        String filePath = String.format("%s/%s/%s/%s/VIL/%s",
                vilBaseDirectory, year, yearMonth, yearMonthDay, siteCode);

        System.out.printf("构建文件路径: %s -> %s/%s/%s/VIL/%s%n",
                vilBaseDirectory, year, yearMonth, yearMonthDay, siteCode);

        return filePath;
    }
}