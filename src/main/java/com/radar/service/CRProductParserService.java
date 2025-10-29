package com.radar.service;


import com.radar.entity.Result;
import com.radar.response.CRProductDataResponse;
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class CRProductParserService {

    @Value("${radar.data-directory}")
    private String baseDirectory;

    @Autowired
    private RadarFileStorageUtil fileStorageUtil;

    /**
     * 解析CR产品文件 - 返回JSON文件路径
     */
    public Result<String> parseCRProductFiles(String siteCode, String dateTime) {
        log.info("开始解析CR产品文件 - 站号: {}, 时间: {} (北京时间)", siteCode, dateTime);
        log.info("CR产品基础目录: {}", baseDirectory);

        try {
            // 1. 解析前端传入的北京时间
            LocalDateTime beijingTime = parseBeijingTime(dateTime);
            if (beijingTime == null) {
                return Result.error("时间格式错误，请使用 yyyy-MM-dd HH:mm 格式");
            }

            // 2. 转换为世界时间
            LocalDateTime utcTime = beijingTime.minusHours(8);
            log.info("时间转换: 北京时间 {} -> 世界时间 {}", beijingTime, utcTime);

            // 3. 构建文件路径 (CR产品路径)
            String filePath = buildFilePath(beijingTime, siteCode);
            log.info("查找文件路径: {}", filePath);

            File directory = new File(filePath);
            if (!directory.exists() || !directory.isDirectory()) {
                log.error("文件目录不存在: {}", filePath);
                return Result.error("文件目录不存在: " + filePath);
            }

            // 4. 构建目标时间模式
            String targetDate = utcTime.format(DateTimeFormatter.ofPattern("yyyyMMdd"));
            String targetTimePattern = utcTime.format(DateTimeFormatter.ofPattern("yyyyMMddHHmm"));
            log.info("目标文件名时间模式: {}", targetTimePattern);

            // 5. 查找该时间点的CR产品文件
            File[] crProductFiles = directory.listFiles((dir, name) ->
                    name.toLowerCase().endsWith(".bin") &&
                            name.contains("_" + siteCode + "_") &&
                            name.contains(targetDate) &&
                            name.contains("_CR_")  // 确保是CR产品
            );

            if (crProductFiles == null || crProductFiles.length == 0) {
                log.warn("目录中没有找到CR产品文件: {}", filePath);
                return Result.error("目录中没有找到CR产品文件");
            }

            log.info("找到 {} 个CR产品文件", crProductFiles.length);

            // 6. 筛选出时间匹配的文件
            List<File> matchedFiles = new ArrayList<>();
            for (File file : crProductFiles) {
                String fileName = file.getName();
                String fileTime = extractTimeFromFileName(fileName);
                if (fileTime != null && fileTime.equals(targetTimePattern)) {
                    matchedFiles.add(file);
                    log.info("时间匹配的文件: {}", fileName);
                } else {
                    log.info("时间不匹配的文件: {} (文件时间: {})", fileName, fileTime);
                }
            }

            if (matchedFiles.isEmpty()) {
                log.warn("未找到时间精确匹配的CR产品文件，目标时间: {}", targetTimePattern);
                // 如果没有精确匹配，返回第一个文件用于测试
                if (crProductFiles.length > 0) {
                    log.info("使用第一个文件作为测试: {}", crProductFiles[0].getName());
                    matchedFiles.add(crProductFiles[0]);
                } else {
                    return Result.error("未找到时间精确匹配的CR产品文件");
                }
            }

            // 7. 解析所有匹配的文件
            List<CRProductDataResponse> resultList = new ArrayList<>();
            for (File file : matchedFiles) {
                try {
                    log.info("开始解析文件: {}", file.getName());
                    Map<String, Object> parsedData = parseSingleCRProductFile(file);
                    CRProductDataResponse response = convertToResponse(parsedData, file.getName());
                    resultList.add(response);
                    log.info("成功解析文件: {}", file.getName());
                } catch (Exception e) {
                    log.error("解析文件失败: {}, 错误: {}", file.getName(), e.getMessage(), e);
                }
            }

            if (resultList.isEmpty()) {
                return Result.error("所有CR产品文件解析失败");
            }

            // 8. 保存为JSON文件并返回路径
            String fileUrl = saveCRDataToJson(resultList, siteCode, dateTime);

            log.info("成功解析 {} 个CR产品数据文件，文件路径: {}", resultList.size(), fileUrl);
            return Result.success(fileUrl);

        } catch (Exception e) {
            log.error("解析CR产品文件时发生错误: {}", e.getMessage(), e);
            return Result.error("解析CR产品文件时发生错误: " + e.getMessage());
        }
    }

    /**
     * 保存CR数据为JSON文件
     */
    private String saveCRDataToJson(List<CRProductDataResponse> dataList, String stationId, String dateTime) throws Exception {
        // 构建完整数据对象，包含元信息和多个文件的数据
        Map<String, Object> resultData = new HashMap<>();
        resultData.put("metadata", createCRMetadata(stationId, dateTime, dataList.size()));
        resultData.put("files", dataList);

        // 使用工具类保存文件
        return fileStorageUtil.saveDataAsJsonFile(
                resultData,
                "CR",  // 产品类型为CR
                stationId,
                dateTime,
                dateTime  // 开始时间和结束时间相同
        );
    }

    /**
     * 创建CR产品元数据
     */
    private Map<String, Object> createCRMetadata(String stationId, String dateTime, int fileCount) {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("productType", "CR");
        metadata.put("stationId", stationId);
        metadata.put("dateTime", dateTime);
        metadata.put("processTime", new java.util.Date());
        metadata.put("fileCount", fileCount);
        metadata.put("description", "组合反射率数据");
        metadata.put("unit", "dBZ");
        metadata.put("dataType", "反射率因子");
        return metadata;
    }

    // 以下原有方法保持不变，只修改日志输出为log...

    private LocalDateTime parseBeijingTime(String dateTime) {
        try {
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
            return LocalDateTime.parse(dateTime, formatter);
        } catch (DateTimeParseException e) {
            log.error("时间解析失败: {}, 错误: {}", dateTime, e.getMessage());
            return null;
        }
    }

    private String extractTimeFromFileName(String fileName) {
        try {
            String[] parts = fileName.split("_");
            if (parts.length >= 5) {
                String timeStr = parts[4]; // 20251016000047
                if (timeStr.length() >= 12) {
                    return timeStr.substring(0, 12); // yyyyMMddHHmm
                }
            }
        } catch (Exception e) {
            log.error("从文件名提取时间失败: {}", fileName);
        }
        return null;
    }

    private String buildFilePath(LocalDateTime beijingTime, String siteCode) {
        String year = beijingTime.format(DateTimeFormatter.ofPattern("yyyy"));
        String yearMonth = beijingTime.format(DateTimeFormatter.ofPattern("yyyyMM"));
        String yearMonthDay = beijingTime.format(DateTimeFormatter.ofPattern("yyyyMMdd"));

        // CR产品的路径是: 基础目录/年/年月/年月日/CR/站号/
        String filePath = String.format("%s/%s/%s/%s/CR/%s",
                baseDirectory, year, yearMonth, yearMonthDay, siteCode);

        log.info("构建CR产品文件路径: {}/{}/{}/{}/CR/{}",
                baseDirectory, year, yearMonth, yearMonthDay, siteCode);

        return filePath;
    }



    /**
     * 解析单个CR产品文件
     */
    private Map<String, Object> parseSingleCRProductFile(File file) {
        System.out.printf("=== 开始解析CR产品文件: %s ===%n", file.getName());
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

            // 产品参数块 (64字节) - CR产品此块全为空
            System.out.println("\n=== 产品参数块 ===");
            byte[] productParam = new byte[64];
            buffer.get(productParam);
            System.out.println("CR产品参数块: 64字节全为空");

            // 栅格头信息解析 (64字节)
            Map<String, Object> rasterHeader = parseRasterHeader(buffer);
            resultData.put("raster_header", rasterHeader);
            // 解析CR数据
            List<List<Float>> CRData = parseCRData(buffer, rasterHeader);
            resultData.put("cr_data", CRData);

            // 添加调试信息
            System.out.printf("CR数据解析完成: %d行 x %d列, 存储到resultData%n",
                    CRData.size(), CRData.isEmpty() ? 0 : CRData.get(0).size());

            System.out.printf("=== CR文件解析完成: %s ===%n", file.getName());

        } catch (Exception e) {
            System.out.printf("解析CR文件失败: %s%n", file.getName());
            e.printStackTrace();
            throw new RuntimeException("解析CR文件失败: " + file.getName(), e);
        }

        return resultData;
    }

    /**
     * 解析栅格头信息
     */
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

    /**
     * 解析CR产品数据 (组合反射率数据)
     */
    private List<List<Float>> parseCRData(ByteBuffer buffer, Map<String, Object> rasterHeader) throws IOException {
        System.out.println("--- 开始解析CR产品栅格数据 ---");

        int rows = (int) rasterHeader.get("row_side_length");
        int cols = (int) rasterHeader.get("column_side_length");
        int scale = (int) rasterHeader.get("scale");
        int offset = (int) rasterHeader.get("offset");
        short binLength = (short) rasterHeader.get("bin_length");

        System.out.printf("CR数据栅格尺寸: %d x %d = %d 像素%n", rows, cols, rows * cols);
        System.out.printf("每个像素占: %d 字节%n", binLength);
        System.out.printf("使用的解码公式: 物理值 = (编码值 - %d) / %d%n", offset, scale);

        List<List<Float>> crData = new ArrayList<>();
        int totalPixels = rows * cols;
        int zeroCount = 0;
        int validCount = 0;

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

                if (encodedValue == 0) {
                    zeroCount++;
                } else {
                    validCount++;
                }

                float physicalValue;
                if (scale == 0) {
                    physicalValue = 0.0f;
                } else {
                    physicalValue = (encodedValue - offset) / (float) scale;
                }
                rowData.add(physicalValue);
            }
            crData.add(rowData);
        }

        // 输出统计信息
        System.out.printf("\n=== CR数据详细统计 ===%n");
        System.out.printf("  0值: %d (%.4f%%)%n", zeroCount, zeroCount*100.0/totalPixels);
        System.out.printf("  有效值: %d (%.4f%%)%n", validCount, validCount*100.0/totalPixels);
        System.out.printf("  总像素: %d%n", totalPixels);

        System.out.println("--- CR产品栅格数据解析完成 ---");
        return crData;
    }

    /**
     * 转换数据为响应格式
     */
    private CRProductDataResponse convertToResponse(Map<String, Object> parsedData, String fileName) {
        System.out.println("开始转换CR产品数据为响应格式");

        CRProductDataResponse response = new CRProductDataResponse();

        try {
            // 获取基础数据 - 添加null检查
            float latitude = (float) parsedData.get("latitude");
            float longitude = (float) parsedData.get("longitude");
            Map<String, Object> rasterHeader = (Map<String, Object>) parsedData.get("raster_header");
            List<List<Float>> crData = (List<List<Float>>) parsedData.get("cr_data");
            Object scanTimeObj = parsedData.get("scan_start_time");

            // 添加详细的null检查
            System.out.printf("数据检查 - 纬度: %.5f, 经度: %.5f%n", latitude, longitude);
            System.out.printf("数据检查 - rasterHeader: %s%n", rasterHeader != null ? "非空" : "为空");
            System.out.printf("数据检查 - crData: %s%n", crData != null ? "非空" : "为空");

            if (rasterHeader == null) {
                throw new RuntimeException("栅格头信息为空，无法计算地理范围");
            }

            if (crData == null) {
                throw new RuntimeException("CR数据为空，无法生成响应数据");
            }

            // 计算地理范围
            int rows = (int) rasterHeader.get("row_side_length");
            int cols = (int) rasterHeader.get("column_side_length");
            int rowResolution = (int) rasterHeader.get("row_resolution");
            int columnResolution = (int) rasterHeader.get("column_resolution");

            System.out.printf("栅格参数: %d行 x %d列, 分辨率: %d米 x %d米%n",
                    rows, cols, rowResolution, columnResolution);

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
            for (List<Float> row : crData) {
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

            System.out.println("CR产品数据转换完成");

        } catch (Exception e) {
            System.out.printf("CR产品数据转换失败: %s%n", e.getMessage());
            e.printStackTrace();
            throw new RuntimeException("CR产品数据转换失败: " + e.getMessage(), e);
        }

        return response;
    }
    /**
     * Unix时间戳转换为LocalDateTime
     */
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
}