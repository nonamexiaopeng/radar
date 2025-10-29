package com.radar.service;


import com.radar.entity.Result;
import com.radar.response.CloudRadarDataResponse;
import com.radar.util.RadarFileStorageUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class CloudRadarParserService {

    @Value("${radar.data-directory}")
    private String cloudRadarBaseDirectory;

    @Autowired
    private RadarFileStorageUtil fileStorageUtil;

    public Result<String> parseCloudRadarFiles(String siteCode, String dateTime) {
        log.info("=== 开始解析云雷达基数据文件 ===");
        log.info("站号: {}, 时间: {} (北京时间)", siteCode, dateTime);
        log.info("基础目录: {}", cloudRadarBaseDirectory);

        try {
            // 1. 解析前端传入的北京时间
            LocalDateTime beijingTime = parseBeijingTime(dateTime);
            if (beijingTime == null) {
                return Result.error("时间格式错误，请使用 yyyy-MM-dd HH:mm 格式");
            }

            // 2. 转换为世界时间 (减8小时)
            LocalDateTime utcTime = beijingTime.minusHours(8);
            log.info("时间转换: 北京时间 {} -> 世界时间 {}", beijingTime, utcTime);

            // 3. 构建文件路径
            String filePath = buildFilePath(beijingTime, siteCode);
            log.info("查找文件路径: {}", filePath);

            File directory = new File(filePath);
            if (!directory.exists() || !directory.isDirectory()) {
                log.error("文件目录不存在: {}", filePath);
                return Result.error("文件目录不存在: " + filePath);
            }

            // 4. 查找匹配的文件
            String targetTimePattern = utcTime.format(DateTimeFormatter.ofPattern("yyyyMMddHHmm"));
            log.info("目标文件名时间模式: {}", targetTimePattern);

            File[] binFiles = directory.listFiles((dir, name) ->
                    name.toLowerCase().endsWith(".bin") &&
                            name.contains("_" + siteCode + "_") &&
                            name.contains(targetTimePattern)
            );

            if (binFiles == null || binFiles.length == 0) {
                log.warn("未找到匹配的.bin文件，目标时间: {}", targetTimePattern);
                // 列出目录中所有文件用于调试
                File[] allFiles = directory.listFiles((dir, name) -> name.toLowerCase().endsWith(".bin"));
                if (allFiles != null && allFiles.length > 0) {
                    log.info("目录中所有.bin文件:");
                    for (File f : allFiles) {
                        log.info("  - {}", f.getName());
                    }
                }
                return Result.error("未找到匹配的云雷达基数据文件");
            }

            File targetFile = binFiles[0];
            log.info("找到匹配文件: {}", targetFile.getName());

            // 5. 解析文件
            Map<String, Object> parsedData = parseCloudRadarFile(targetFile);
            CloudRadarDataResponse response = convertToResponse(parsedData);

            // 6. 保存为JSON文件并返回路径
            String fileUrl = saveCloudRadarDataToJson(response, siteCode, dateTime, targetFile.getName());

            log.info("=== 云雷达文件解析完成，文件路径: {} ===", fileUrl);
            return Result.success(fileUrl);

        } catch (Exception e) {
            log.error("解析云雷达文件时发生错误: {}", e.getMessage(), e);
            return Result.error("解析云雷达文件时发生错误: " + e.getMessage());
        }
    }

    /**
     * 保存云雷达数据为JSON文件
     */
    private String saveCloudRadarDataToJson(CloudRadarDataResponse data, String stationId,
                                            String dateTime, String sourceFileName) throws Exception {
        // 构建完整数据对象，包含元信息
        Map<String, Object> resultData = new HashMap<>();
        resultData.put("metadata", createCloudRadarMetadata(stationId, dateTime, data, sourceFileName));
        resultData.put("radarData", data);

        // 使用工具类保存文件
        return fileStorageUtil.saveDataAsJsonFile(
                resultData,
                "CLOUDRADAR",  // 产品类型为CLOUDRADAR
                stationId,
                dateTime,
                dateTime  // 开始时间和结束时间相同
        );
    }

    /**
     * 创建云雷达产品元数据
     */
    private Map<String, Object> createCloudRadarMetadata(String stationId, String dateTime,
                                                         CloudRadarDataResponse data, String sourceFileName) {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("productType", "CLOUDRADAR");
        metadata.put("stationId", stationId);
        metadata.put("dateTime", dateTime);
        metadata.put("sourceFile", sourceFileName);
        metadata.put("description", "云雷达基数据");
        metadata.put("dataSource", "云雷达站点");
        metadata.put("timeFormat", "北京时间(yyyy-MM-dd HH:mm)");
        metadata.put("dataType", "雷达基数据");
        metadata.put("radialCount", data.getRadialCount());
        metadata.put("momentTypes", data.getMomentTypes());
        metadata.put("cutNumber", data.getCutNumber());
        metadata.put("scanType", data.getScanType());
        metadata.put("siteName", data.getSiteName());
        metadata.put("latitude", data.getLatitude());
        metadata.put("longitude", data.getLongitude());
        metadata.put("frequency", data.getFrequency());
        metadata.put("wavelength", data.getWavelength());
        return metadata;
    }

    // 以下原有方法保持不变，只需要将System.out改为log...

    private Map<String, Object> parseCloudRadarFile(File file) {
        log.info("=== 开始解析云雷达基数据文件: {} ===", file.getName());
        Map<String, Object> resultData = new HashMap<>();

        try (FileInputStream fis = new FileInputStream(file);
             DataInputStream dis = new DataInputStream(fis)) {

            byte[] fileData = new byte[fis.available()];
            dis.readFully(fileData);
            ByteBuffer buffer = ByteBuffer.wrap(fileData);
            buffer.order(ByteOrder.LITTLE_ENDIAN);

            log.info("文件总大小: {} 字节", fileData.length);

            // ==================== 1. 公共数据块解析 ====================
            log.info("=== 开始解析公共数据块 ===");

            // 1.1 通用头块 (32字节)
            log.info("--- 通用头块 (32字节) ---");
            Map<String, Object> genericHeader = parseGenericHeader(buffer);
            resultData.put("generic_header", genericHeader);

            // 1.2 站点配置块 (72字节)
            log.info("--- 站点配置块 (72字节) ---");
            Map<String, Object> siteConfig = parseSiteConfiguration(buffer);
            resultData.put("site_config", siteConfig);

            // 1.3 雷达配置块 (152字节)
            log.info("--- 雷达配置块 (152字节) ---");
            Map<String, Object> radarConfig = parseRadarConfiguration(buffer);
            resultData.put("radar_config", radarConfig);

            // 1.4 任务配置块 (256字节)
            log.info("--- 任务配置块 (256字节) ---");
            Map<String, Object> taskConfig = parseTaskConfiguration(buffer);
            resultData.put("task_config", taskConfig);

            // 获取扫描层数
            int cutNumber = (int) taskConfig.get("cut_number");
            log.info("扫描层数: {}", cutNumber);

            // 1.5 扫描配置块 (256字节 × N)
            log.info("--- 扫描配置块 ({}层 × 256字节) ---", cutNumber);
            List<Map<String, Object>> cutConfigs = new ArrayList<>();
            for (int i = 0; i < cutNumber; i++) {
                log.info("扫描层 #{}:", i + 1);
                Map<String, Object> cutConfig = parseCutConfiguration(buffer);
                cutConfigs.add(cutConfig);
            }
            resultData.put("cut_configs", cutConfigs);

            // ==================== 2. 径向数据块解析 ====================
            log.info("=== 开始解析径向数据块 ===");
            List<Map<String, Object>> radialBlocks = new ArrayList<>();

            // 循环读取径向数据，直到文件结束
            while (buffer.remaining() > 0) {
                log.info("--- 径向 #{} ---", radialBlocks.size() + 1);

                // 检查是否还有足够的数据读取径向头
                if (buffer.remaining() < 64) {
                    log.info("剩余数据不足64字节，停止读取径向数据");
                    break;
                }

                Map<String, Object> radialBlock = parseRadialBlock(buffer);
                if (radialBlock != null) {
                    radialBlocks.add(radialBlock);
                } else {
                    log.info("径向数据解析失败，停止读取");
                    break;
                }
            }

            resultData.put("radial_blocks", radialBlocks);
            log.info("总共解析了 {} 个径向数据块", radialBlocks.size());

            log.info("=== 云雷达文件解析完成: {} ===", file.getName());

        } catch (Exception e) {
            log.error("解析云雷达文件失败: {}", file.getName(), e);
            throw new RuntimeException("解析云雷达文件失败: " + file.getName(), e);
        }

        return resultData;
    }







    // ==================== 解析各个块的方法 ====================

    private Map<String, Object> parseGenericHeader(ByteBuffer buffer) {
        Map<String, Object> header = new HashMap<>();

        int magicNumber = buffer.getInt();
        header.put("magic_number", String.format("0x%08X", magicNumber));
        System.out.printf("魔术字: 0x%08X %s%n", magicNumber,
            magicNumber == 0x4D545352 ? "(正确)" : "(错误!)");

        short majorVersion = buffer.getShort();
        short minorVersion = buffer.getShort();
        header.put("major_version", majorVersion);
        header.put("minor_version", minorVersion);
        System.out.printf("版本号: %d.%d%n", majorVersion, minorVersion);

        int genericType = buffer.getInt();
        header.put("generic_type", genericType);
        String[] typeNames = {"未知", "基数据", "气象产品", "谱数据", "状态文件", "标定文件"};
        String typeName = genericType >= 0 && genericType < typeNames.length ?
            typeNames[genericType] : "未知";
        System.out.printf("文件类型: %d (%s)%n", genericType, typeName);

        // 跳过保留字段 (20字节)
        byte[] reserved = new byte[20];
        buffer.get(reserved);
        header.put("reserved", reserved);

        return header;
    }

    private Map<String, Object> parseSiteConfiguration(ByteBuffer buffer) {
        Map<String, Object> config = new HashMap<>();

        // 站号 (8字节)
        byte[] siteCodeBytes = new byte[8];
        buffer.get(siteCodeBytes);
        String siteCode = new String(siteCodeBytes).trim();
        config.put("site_code", siteCode);
        System.out.printf("站号: '%s'%n", siteCode);

        // 站点名称 (24字节)
        byte[] siteNameBytes = new byte[24];
        buffer.get(siteNameBytes);
        String siteName = new String(siteNameBytes, StandardCharsets.UTF_8).trim();
        config.put("site_name", siteName);
        System.out.printf("站点名称: '%s'%n", siteName);

        // 经纬度
        float latitude = buffer.getFloat();
        float longitude = buffer.getFloat();
        config.put("latitude", latitude);
        config.put("longitude", longitude);
        System.out.printf("纬度: %.6f°%n", latitude);
        System.out.printf("经度: %.6f°%n", longitude);

        // 天线高度和地面高度
        float antennaHeight = buffer.getFloat();
        float groundHeight = buffer.getFloat();
        config.put("antenna_height", antennaHeight);
        config.put("ground_height", groundHeight);
        System.out.printf("天线高度: %.2f米%n", antennaHeight);
        System.out.printf("地面高度: %.2f米%n", groundHeight);

        // 定北角
        float amendNorth = buffer.getFloat();
        config.put("amend_north", amendNorth);
        System.out.printf("定北角: %.3f°%n", amendNorth);

        // RDA版本号
        short rdaVersion = buffer.getShort();
        config.put("rda_version", rdaVersion);
        System.out.printf("RDA版本号: %d%n", rdaVersion);

        // 雷达类型
        short radarType = buffer.getShort();
        config.put("radar_type", radarType);
        System.out.printf("雷达类型: %d%n", radarType);

        // 厂商编号 (6字节)
        byte[] manufacturerBytes = new byte[6];
        buffer.get(manufacturerBytes);
        String manufacturer = new String(manufacturerBytes).trim();
        config.put("manufacturer", manufacturer);
        System.out.printf("厂商编号: '%s'%n", manufacturer);

        // 跳过保留字段 (10字节)
        byte[] reserved = new byte[10];
        buffer.get(reserved);
        config.put("reserved", reserved);

        return config;
    }

    private Map<String, Object> parseRadarConfiguration(ByteBuffer buffer) {
        Map<String, Object> config = new HashMap<>();

        float frequency = buffer.getFloat();
        config.put("frequency", frequency);
        System.out.printf("工作频率: %.2f MHz%n", frequency);

        float wavelength = buffer.getFloat();
        config.put("wavelength", wavelength);
        System.out.printf("发射信号波长: %.3f 米%n", wavelength);

        float beamWidthHori = buffer.getFloat();
        float beamWidthVert = buffer.getFloat();
        config.put("beam_width_horizontal", beamWidthHori);
        config.put("beam_width_vertical", beamWidthVert);
        System.out.printf("波束宽度: 水平=%.2f°, 垂直=%.2f°%n", beamWidthHori, beamWidthVert);

        float transmitterPower = buffer.getFloat();
        config.put("transmitter_power", transmitterPower);
        System.out.printf("发射机峰值功率: %.2f dBm%n", transmitterPower);

        float antennaGain = buffer.getFloat();
        config.put("antenna_gain", antennaGain);
        System.out.printf("天线增益: %.2f dB%n", antennaGain);

        float totalLoss = buffer.getFloat();
        config.put("total_loss", totalLoss);
        System.out.printf("收发总损耗: %.2f dB%n", totalLoss);

        float receiverGain = buffer.getFloat();
        config.put("receiver_gain", receiverGain);
        System.out.printf("接收机增益: %.2f dB%n", receiverGain);

        float firstSideLobe = buffer.getFloat();
        config.put("first_side_lobe", firstSideLobe);
        System.out.printf("第一旁瓣: %.2f dB%n", firstSideLobe);

        float receiverDynamicRange = buffer.getFloat();
        config.put("receiver_dynamic_range", receiverDynamicRange);
        System.out.printf("接收机线性动态范围: %.2f dB%n", receiverDynamicRange);

        float receiverSensitivity = buffer.getFloat();
        config.put("receiver_sensitivity", receiverSensitivity);
        System.out.printf("接收机灵敏度: %.2f dBm%n", receiverSensitivity);

        float bandWidth = buffer.getFloat();
        config.put("band_width", bandWidth);
        System.out.printf("发射波形带宽: %.2f MHz%n", bandWidth);

        int maxExploreRange = buffer.getInt();
        config.put("max_explore_range", maxExploreRange);
        System.out.printf("最大探测距离: %d 米%n", maxExploreRange);

        short distanceSolution = buffer.getShort();
        config.put("distance_solution", distanceSolution);
        System.out.printf("距离分辨力: %d 米%n", distanceSolution);

        short polarizationType = buffer.getShort();
        config.put("polarization_type", polarizationType);
        String[] polarizationTypes = {"未知", "单发单收", "单发双收", "双发双收"};
        String polarizationName = polarizationType >= 0 && polarizationType < polarizationTypes.length ?
            polarizationTypes[polarizationType] : "未知";
        System.out.printf("偏振类型: %d (%s)%n", polarizationType, polarizationName);

        // 跳过保留字段 (96字节)
        byte[] reserved = new byte[96];
        buffer.get(reserved);
        config.put("reserved", reserved);

        return config;
    }

    private Map<String, Object> parseTaskConfiguration(ByteBuffer buffer) {
        Map<String, Object> config = new HashMap<>();

        // 任务名称 (16字节)
        byte[] taskNameBytes = new byte[16];
        buffer.get(taskNameBytes);
        String taskName = new String(taskNameBytes).trim();
        config.put("task_name", taskName);
        System.out.printf("任务名称: '%s'%n", taskName);

        // 任务描述 (96字节)
        byte[] taskDescBytes = new byte[96];
        buffer.get(taskDescBytes);
        String taskDescription = new String(taskDescBytes).trim();
        config.put("task_description", taskDescription);
        if (!taskDescription.isEmpty()) {
            System.out.printf("任务描述: '%s'%n", taskDescription);
        }

        short polarizationWay = buffer.getShort();
        config.put("polarization_way", polarizationWay);
        System.out.printf("极化方式: %d%n", polarizationWay);

        short scanType = buffer.getShort();
        config.put("scan_type", scanType);
        String[] scanTypes = {"体扫VOL", "单层PPI", "单层RHI", "单层扇扫", "扇体扫", "多层sRHI", "手工扫描", "垂直扫描THI"};
        String scanTypeName = scanType >= 0 && scanType < scanTypes.length ? scanTypes[scanType] : "未知";
        System.out.printf("扫描任务类型: %d (%s)%n", scanType, scanTypeName);

        // 脉冲宽度 (4个)
        int[] pulseWidths = new int[4];
        for (int i = 0; i < 4; i++) {
            pulseWidths[i] = buffer.getInt();
            System.out.printf("脉冲宽度%d: %d 纳秒%n", i + 1, pulseWidths[i]);
        }
        config.put("pulse_widths", pulseWidths);

        long scanStartTime = buffer.getLong() & 0xFFFFFFFFL;
        config.put("scan_start_time", scanStartTime);
        System.out.printf("扫描开始时间: %d (UTC秒)%n", scanStartTime);

        int cutNumber = buffer.getInt();
        config.put("cut_number", cutNumber);
        System.out.printf("扫描层数: %d%n", cutNumber);

        // 跳过剩余字段...
        byte[] remaining = new byte[256 - (16 + 96 + 2 + 2 + 4*4 + 8 + 4)];
        buffer.get(remaining);

        return config;
    }

    private Map<String, Object> parseCutConfiguration(ByteBuffer buffer) {
        Map<String, Object> config = new HashMap<>();

        short processMode = buffer.getShort();
        config.put("process_mode", processMode);
        System.out.printf("  处理模式: %d%n", processMode);

        short waveForm = buffer.getShort();
        config.put("wave_form", waveForm);
        System.out.printf("  波形类别: %d%n", waveForm);

        // PRF值 (4个)
        float[] prfs = new float[4];
        for (int i = 0; i < 4; i++) {
            prfs[i] = buffer.getFloat();
            if (prfs[i] > 0) {
                System.out.printf("  脉冲重复频率%d: %.1f Hz%n", i + 1, prfs[i]);
            }
        }
        config.put("prfs", prfs);

        short prfMode = buffer.getShort();
        config.put("prf_mode", prfMode);
        System.out.printf("  重频模式: %d%n", prfMode);

        short pulseWidthMode = buffer.getShort();
        config.put("pulse_width_mode", pulseWidthMode);
        System.out.printf("  脉宽组合模式: %d%n", pulseWidthMode);

        float azimuth = buffer.getFloat();
        float elevation = buffer.getFloat();
        config.put("azimuth", azimuth);
        config.put("elevation", elevation);
        System.out.printf("  方位角: %.2f°, 俯仰角: %.2f°%n", azimuth, elevation);

        // 跳过剩余字段...
        byte[] remaining = new byte[256 - (2 + 2 + 4*4 + 2 + 2 + 4 + 4)];
        buffer.get(remaining);

        return config;
    }

    private Map<String, Object> parseRadialBlock(ByteBuffer buffer) {
        Map<String, Object> radial = new HashMap<>();

        // 径向头块 (64字节)
        short radialState = buffer.getShort();
        radial.put("radial_state", radialState);
        String[] states = {"仰角开始", "中间数据", "仰角结束", "体扫开始", "体扫结束", "RHI开始", "RHI结束"};
        String stateName = radialState >= 0 && radialState < states.length ? states[radialState] : "未知";
        System.out.printf("  径向数据状态: %d (%s)%n", radialState, stateName);

        short spotBlank = buffer.getShort();
        radial.put("spot_blank", spotBlank);
        System.out.printf("  消隐标志: %d%n", spotBlank);

        int sequenceNumber = buffer.getShort() & 0xFFFF;
        radial.put("sequence_number", sequenceNumber);
        System.out.printf("  序号: %d%n", sequenceNumber);

        int radialNumber = buffer.getShort() & 0xFFFF;
        radial.put("radial_number", radialNumber);
        System.out.printf("  径向数: %d%n", radialNumber);

        int momentNumber = buffer.getShort() & 0xFFFF;
        radial.put("moment_number", momentNumber);
        System.out.printf("  数据类别数量: %d%n", momentNumber);

        int elevationNumber = buffer.getShort() & 0xFFFF;
        radial.put("elevation_number", elevationNumber);
        System.out.printf("  仰角编号: %d%n", elevationNumber);

        float azimuth = buffer.getFloat();
        float elevation = buffer.getFloat();
        radial.put("azimuth", azimuth);
        radial.put("elevation", elevation);
        System.out.printf("  方位角: %.2f°, 仰角: %.2f°%n", azimuth, elevation);

        long seconds = buffer.getLong() & 0xFFFFFFFFL;
        int microseconds = buffer.getInt();
        radial.put("seconds", seconds);
        radial.put("microseconds", microseconds);
        System.out.printf("  采集时间: %d秒 %d微秒%n", seconds, microseconds);

        int dataLength = buffer.getInt();
        radial.put("data_length", dataLength);
        System.out.printf("  数据长度: %d字节%n", dataLength);

        // 跳过剩余字段 (2 + 2 + 24 = 28字节)
        byte[] radialRemaining = new byte[28];
        buffer.get(radialRemaining);
        System.out.println("跳过秒，最大FFT点数，保留字段");

        // 解析径向数据块
        List<Map<String, Object>> momentData = new ArrayList<>();
        for (int i = 0; i < momentNumber; i++) {
            System.out.printf("    数据类型 #%d:%n", i + 1);
            Map<String, Object> moment = parseMomentData(buffer);
            if (moment != null) {
                momentData.add(moment);
            } else {
                break;
            }
        }
        radial.put("moment_data", momentData);

        return radial;
    }

    private Map<String, Object> parseMomentData(ByteBuffer buffer) {
        if (buffer.remaining() < 32) {
            System.out.printf("      剩余数据不足32字节，无法解析径向数据头%n");
            return null;
        }

        Map<String, Object> moment = new HashMap<>();

        int dataType = buffer.getShort() & 0xFFFF;
        moment.put("data_type", dataType);
        String dataTypeName = getDataTypeName(dataType);
        moment.put("data_type_name", dataTypeName);
        System.out.printf("      数据类型: %d (%s)%n", dataType, dataTypeName);

        int scale = buffer.getShort() & 0xFFFF;
        moment.put("scale", scale);
        System.out.printf("      比例: %d%n", scale);

        int offset = buffer.getShort() & 0xFFFF;
        moment.put("offset", offset);
        System.out.printf("      偏移: %d%n", offset);

        int binBytes = buffer.getShort() & 0xFFFF;
        moment.put("bin_bytes", binBytes);
        System.out.printf("      库字节: %d%n", binBytes);

        int binNumber = buffer.getShort() & 0xFFFF;
        moment.put("bin_number", binNumber);
        System.out.printf("      库数: %d%n", binNumber);

        short flags = buffer.getShort();
        moment.put("flags", flags);

        int dataLength = buffer.getInt();
        moment.put("data_length", dataLength);
        System.out.printf("      数据长度: %d字节%n", dataLength);

        // 跳过保留字段 (16字节)
        byte[] reserved = new byte[16];
        buffer.get(reserved);

        // 设置数据单位信息
        String unit = getDataUnit(dataType);
        String description = getDataDescription(dataType);
        moment.put("unit", unit);
        moment.put("description", description);

        // 读取并解析实际数据
        if (dataLength > 0 && buffer.remaining() >= dataLength) {
            byte[] rawData = new byte[dataLength];
            buffer.get(rawData);

            // 不再存储原始数据，只存储解码后的数据
            List<Float> decodedData = decodeMomentData(rawData, binBytes, scale, offset, binNumber);
            moment.put("data", decodedData);  // 直接命名为data，表示这是主要数据

            System.out.printf("      解析出 %d 个数据点，单位: %s%n", decodedData.size(), unit);

            // 打印统计信息
            if (!decodedData.isEmpty()) {
                printDataStatistics(decodedData, dataTypeName);
            }
        } else {
            System.out.printf("      数据长度无效或剩余数据不足%n");
            moment.put("data", new ArrayList<Float>());
        }

        return moment;
    }

    /**
     * 解码径向数据
     */
    private List<Float> decodeMomentData(byte[] rawData, int binBytes, int scale, int offset, int binNumber) {
        List<Float> decodedData = new ArrayList<>();
        ByteBuffer dataBuffer = ByteBuffer.wrap(rawData);
        dataBuffer.order(ByteOrder.LITTLE_ENDIAN);

        try {
            for (int i = 0; i < binNumber; i++) {
                int encodedValue;

                if (binBytes == 1) {
                    // 1字节数据
                    encodedValue = dataBuffer.get() & 0xFF;
                } else if (binBytes == 2) {
                    // 2字节数据
                    encodedValue = dataBuffer.getShort() & 0xFFFF;
                } else {
                    System.out.printf("      不支持的库字节数: %d%n", binBytes);
                    break;
                }

                // 解码数据：实际值 = (编码值 - Offset) / Scale
                if (encodedValue <= 1) {
                    System.out.printf("无效数据: %d, ", encodedValue);
                    // 0: 无效数据, 1: 保留
                    decodedData.add(Float.NaN);
                } else {
                    float value = (encodedValue - offset) / (float) scale;
                    System.out.printf("解码数据: %.2f ", value);
                    decodedData.add(value);
                }
            }
        } catch (Exception e) {
            System.out.printf("      数据解码错误: %s%n", e.getMessage());
        }

        return decodedData;
    }


    /**
     * 打印数据统计信息
     */
    private void printDataStatistics(List<Float> data, String dataTypeName) {
        int validCount = 0;
        int nanCount = 0;
        float min = Float.MAX_VALUE;
        float max = Float.MIN_VALUE;

        for (Float value : data) {
            if (value.isNaN()) {
                nanCount++;
            } else {
                validCount++;
                if (value < min) min = value;
                if (value > max) max = value;
            }
        }

        System.out.printf("      有效数据: %d, 无效数据: %d", validCount, nanCount);
        if (validCount > 0) {
            System.out.printf(", 范围: %.2f ~ %.2f", min, max);
        }
        System.out.printf("%n");
    }

    // ==================== 辅助方法 ====================

    private LocalDateTime parseBeijingTime(String dateTime) {
        try {
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
            return LocalDateTime.parse(dateTime, formatter);
        } catch (DateTimeParseException e) {
            log.error("时间解析失败: {}, 错误: {}", dateTime, e.getMessage());
            return null;
        }
    }

    private String buildFilePath(LocalDateTime beijingTime, String siteCode) {
        String year = beijingTime.format(DateTimeFormatter.ofPattern("yyyy"));
        String yearMonth = beijingTime.format(DateTimeFormatter.ofPattern("yyyyMM"));
        String yearMonthDay = beijingTime.format(DateTimeFormatter.ofPattern("yyyyMMdd"));

        String filePath = String.format("%s/%s/%s/%s",
                cloudRadarBaseDirectory, year, yearMonthDay, siteCode);

        log.info("构建文件路径: {} -> {}/{}/{}",
                cloudRadarBaseDirectory, year, yearMonthDay, siteCode);

        return filePath;
    }

    private CloudRadarDataResponse convertToResponse(Map<String, Object> parsedData) {
        log.info("=== 开始转换数据为响应格式 ===");

        CloudRadarDataResponse response = new CloudRadarDataResponse();

        try {
            // 提取站点配置信息
            Map<String, Object> siteConfig = (Map<String, Object>) parsedData.get("site_config");
            Map<String, Object> radarConfig = (Map<String, Object>) parsedData.get("radar_config");
            Map<String, Object> taskConfig = (Map<String, Object>) parsedData.get("task_config");
            List<Map<String, Object>> radialBlocks = (List<Map<String, Object>>) parsedData.get("radial_blocks");

            log.info("开始设置站点信息...");

            // 设置站点信息
            response.setSiteCode((String) siteConfig.get("site_code"));
            response.setSiteName((String) siteConfig.get("site_name"));

            // Float 转 Double
            response.setLatitude(((Float) siteConfig.get("latitude")).doubleValue());
            response.setLongitude(((Float) siteConfig.get("longitude")).doubleValue());
            response.setAntennaHeight(((Float) siteConfig.get("antenna_height")).doubleValue());
            response.setGroundHeight(((Float) siteConfig.get("ground_height")).doubleValue());

            log.info("站点信息设置完成: {}, 纬度: {:.6f}, 经度: {:.6f}",
                    response.getSiteCode(), response.getLatitude(), response.getLongitude());

            log.info("开始设置雷达配置信息...");

            // 设置雷达配置信息
            response.setFrequency(((Float) radarConfig.get("frequency")).doubleValue());
            response.setWavelength(((Float) radarConfig.get("wavelength")).doubleValue());
            response.setBeamWidthHorizontal(((Float) radarConfig.get("beam_width_horizontal")).doubleValue());
            response.setBeamWidthVertical(((Float) radarConfig.get("beam_width_vertical")).doubleValue());
            response.setTransmitterPower(((Float) radarConfig.get("transmitter_power")).doubleValue());
            response.setAntennaGain(((Float) radarConfig.get("antenna_gain")).doubleValue());

            log.info("雷达配置信息设置完成: 频率={:.2f} MHz, 波长={:.3f} 米",
                    response.getFrequency(), response.getWavelength());

            log.info("开始设置任务信息...");

            // 设置任务信息 - 修复 Short 转 Integer 问题
            response.setTaskName((String) taskConfig.get("task_name"));

            // 修复：Short 转 Integer
            Object scanTypeObj = taskConfig.get("scan_type");
            if (scanTypeObj instanceof Short) {
                response.setScanType(((Short) scanTypeObj).intValue());
            } else {
                response.setScanType((Integer) scanTypeObj);
            }

            Object cutNumberObj = taskConfig.get("cut_number");
            if (cutNumberObj instanceof Short) {
                response.setCutNumber(((Short) cutNumberObj).intValue());
            } else {
                response.setCutNumber((Integer) cutNumberObj);
            }

            Long scanStartTime = (Long) taskConfig.get("scan_start_time");
            if (scanStartTime != null) {
                response.setScanStartTime("UTC: " + scanStartTime + "秒");
            }

            log.info("任务信息设置完成: 任务名称={}, 扫描类型={}, 层数={}",
                    response.getTaskName(), response.getScanType(), response.getCutNumber());

            log.info("开始设置径向数据信息...");

            // 设置径向数据信息 - 同样修复 Short 转 Integer 问题
            response.setRadialCount(radialBlocks.size());
            if (!radialBlocks.isEmpty()) {
                Object momentNumberObj = radialBlocks.get(0).get("moment_number");
                if (momentNumberObj instanceof Short) {
                    response.setMomentTypes(((Short) momentNumberObj).intValue());
                } else {
                    response.setMomentTypes((Integer) momentNumberObj);
                }
            }

            // 设置径向数据
            response.setRadialData(radialBlocks);

            log.info("径向数据信息设置完成: 径向数={}, 数据类型数={}",
                    response.getRadialCount(), response.getMomentTypes());

            // 设置配置信息
            Map<String, Object> configInfo = new HashMap<>();
            configInfo.put("generic_header", parsedData.get("generic_header"));
            configInfo.put("radar_config", radarConfig);
            configInfo.put("cut_configs", parsedData.get("cut_configs"));
            response.setConfigInfo(configInfo);

            response.setExpInfo("成功解析云雷达基数据，包含" + radialBlocks.size() + "个径向数据");

            log.info("数据转换完成，径向数据块数: {}", radialBlocks.size());
            log.info("=== 数据转换完成 ===");

        } catch (Exception e) {
            log.error("数据转换失败: {}", e.getMessage(), e);
            throw new RuntimeException("数据转换失败", e);
        }

        return response;
    }

    // 其他辅助方法保持不变...
    private String getDataTypeName(int dataType) {
        switch (dataType) {
            // 通道1基础数据
            case 1:  return "通道1反射率因子";
            case 2:  return "通道1径向速度";
            case 3:  return "通道1速度谱宽";
            case 4:  return "通道1信噪比";
            case 5:  return "通道1功率谱";
            case 6:  return "通道1订正后反射率";

            // 通道2基础数据
            case 17: return "通道2反射率因子";
            case 18: return "通道2径向速度";
            case 19: return "通道2速度谱宽";
            case 20: return "通道2信噪比";
            case 21: return "通道2功率谱";
            case 22: return "通道2订正后反射率";

            // 双偏振产品
            case 33: return "差分反射率";
            case 34: return "退偏振比";
            case 35: return "协相关系数";
            case 36: return "差分相移";
            case 37: return "差分相移率";

            // 微物理参数
            case 38: return "有效粒子半径";
            case 39: return "垂直累积液态水含量";
            case 40: return "双偏振相态分类";

            // 质量控制产品
            case 41: return "信号质量指数";
            case 42: return "杂波相位一致性";
            case 43: return "杂波标志";
            case 44: return "杂波可能性";

            // 高级产品
            case 45: return "融化层识别产品";
            case 46: return "大气折射率常数";
            case 47: return "单位时间降雨强度";
            case 48: return "单位体积数浓度";
            case 49: return "液态水含量";
            case 50: return "冰相水凝物含量";
            case 51: return "过冷水识别";

            default: return "未知数据类型 - 参考表2-7数据类型掩码定义";
        }
    }

    private String getDataUnit(int dataType) {
        switch (dataType) {
            case 1: case 6: case 17: case 22: return "dBZ";
            case 4: case 20: case 33: case 34: return "dB";
            case 2: case 18: case 3: case 19: return "m/s";
            case 37: return "°/km";
            case 38: return "μm";
            case 39: return "kg/m²";
            case 47: return "mm/h";
            case 49: case 50: return "g/m³";
            default: return "未知";
        }
    }

    private String getDataDescription(int dataType) {
        switch (dataType) {
            // 通道1基础数据
            case 1:  return "Z1 - 通道1反射率因子，云和降水粒子后向散射强度，单位dBZ";
            case 2:  return "V1 - 通道1径向速度，粒子沿雷达径向运动速度，单位m/s";
            case 3:  return "W1 - 通道1速度谱宽，速度分布离散程度，反映湍流强度，单位m/s";
            case 4:  return "SNR1 - 通道1信噪比，信号质量指标，单位dB";
            case 5:  return "FFT1 - 通道1功率谱，原始频谱数据";
            case 6:  return "Zc1 - 通道1订正后反射率，经过衰减订正的反射率，单位dBZ";

            // 通道2基础数据
            case 17: return "Z2 - 通道2反射率因子，垂直偏振反射率，单位dBZ";
            case 18: return "V2 - 通道2径向速度，垂直偏振径向速度，单位m/s";
            case 19: return "W2 - 通道2速度谱宽，垂直偏振速度谱宽，单位m/s";
            case 20: return "SNR2 - 通道2信噪比，垂直偏振信号质量，单位dB";
            case 21: return "FFT2 - 通道2功率谱，垂直偏振原始频谱数据";
            case 22: return "Zc2 - 通道2订正后反射率，垂直偏振订正反射率，单位dBZ";

            // 双偏振产品
            case 33: return "ZDR - 差分反射率，水平与垂直反射率差值，识别粒子形状，单位dB";
            case 34: return "LDR - 退偏振比，交叉偏振信号与同偏振信号比值，识别非球形粒子，单位dB";
            case 35: return "CC - 协相关系数，双通道信号相关性，数据质量指标，范围0-1";
            case 36: return "ΦDP - 差分相移，双通道相位差值，单位度";
            case 37: return "KDP - 差分相移率，单位距离差分相移变化，用于降水估测，单位°/km";

            // 微物理参数
            case 38: return "Re - 有效粒子半径，云粒子平均半径，单位μm";
            case 39: return "VIL - 垂直累积液态水含量，单位kg/m²";
            case 40: return "HCL - 双偏振相态分类，水凝物类型识别";

            // 质量控制产品
            case 41: return "SQI - 信号质量指数，数据可靠性指标";
            case 42: return "CPA - 杂波相位一致性，地物杂波识别标志";
            case 43: return "CF - 杂波标志，地物杂波存在标志";
            case 44: return "CP - 杂波可能性，地物杂波概率估计";

            // 高级产品
            case 45: return "零度层亮带，融化层识别产品";
            case 46: return "大气折射率常数，湍流强度指标";
            case 47: return "瞬时降雨率，单位时间降雨强度，单位mm/h";
            case 48: return "单位体积数浓度，粒子浓度分布";
            case 49: return "云水含量，液态水含量，单位g/m³";
            case 50: return "云冰含量，冰相水凝物含量，单位g/m³";
            case 51: return "过冷水识别，航空危险天气预警产品";

            default: return "未知数据类型 - 参考表2-7数据类型掩码定义";
        }
    }
}