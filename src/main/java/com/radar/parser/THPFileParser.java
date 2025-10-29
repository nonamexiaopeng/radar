package org.ohpthpsrm3.Parser;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class THPFileParser {

    // 添加ObjectMapper实例用于JSON序列化
    private static final ObjectMapper objectMapper = new ObjectMapper();

    public static String readFileJiangShui(String filePath) {
        Map<String, Object> dicData = new HashMap<>();

        try (FileInputStream fis = new FileInputStream(filePath);
             DataInputStream dis = new DataInputStream(fis)) {

            // 读取整个文件到字节数组
            byte[] fileData = new byte[fis.available()];
            dis.readFully(fileData);
            ByteBuffer buffer = ByteBuffer.wrap(fileData);
            buffer.order(ByteOrder.LITTLE_ENDIAN);

            System.out.println("=== 开始解析THP文件 ===");
            System.out.println("文件大小: " + fileData.length + " 字节");

            // 公共数据块-通用头块
            System.out.println("\n=== 通用头块 ===");
            byte[] genericHeader = new byte[32];
            buffer.get(genericHeader);

            // 解析魔术字
            int magicNumber = buffer.getInt(0);
            System.out.printf("魔术字: 0x%X", magicNumber);
            if (magicNumber == 0x4D545352) {
                System.out.println(" (匹配)");
            } else {
                System.out.println(" (不匹配)");
            }

            // 版本号
            short majorVersion = buffer.getShort(8);
            short minorVersion = buffer.getShort(10);
            System.out.printf("版本号: %d.%d%n", majorVersion, minorVersion);

            // 文件类型
            int genericType = buffer.getInt(12);
            String fileTypeDesc = genericType == 1 ? "基数据" : genericType == 2 ? "产品数据" : "未知";
            System.out.printf("文件类型: %d (%s)%n", genericType, fileTypeDesc);

            // 产品类型
            int productType = buffer.getInt(16);
            System.out.printf("产品类型: %d%n", productType);

            dicData.put("magic_number", String.format("0x%X", magicNumber));
            dicData.put("major_version", majorVersion);
            dicData.put("minor_version", minorVersion);
            dicData.put("generic_type", genericType);
            dicData.put("product_type", productType);

            // 公共数据块-站点配置块
            System.out.println("\n=== 站点配置块 ===");
            byte[] siteConfig = new byte[128];
            buffer.get(siteConfig);
            ByteBuffer siteBuffer = ByteBuffer.wrap(siteConfig);
            siteBuffer.order(ByteOrder.LITTLE_ENDIAN);

            // 站号 (8字节)
            byte[] siteCodeBytes = new byte[8];
            siteBuffer.get(siteCodeBytes);
            String siteCode = new String(siteCodeBytes).trim();
            System.out.printf("站号: '%s'%n", siteCode);
            dicData.put("site_code", siteCode);

            // 站点名称 (32字节)
            byte[] siteNameBytes = new byte[32];
            siteBuffer.get(siteNameBytes);
            String siteName = new String(siteNameBytes).trim();
            System.out.printf("站点名称: '%s'%n", siteName);
            dicData.put("site_name", siteName);

            // 经纬度
            float latitude = siteBuffer.getFloat();
            float longitude = siteBuffer.getFloat();
            System.out.printf("纬度: %.5f%n", latitude);
            System.out.printf("经度: %.5f%n", longitude);
            dicData.put("latitude", latitude);
            dicData.put("longitude", longitude);

            // 天线高度和地面高度
            int antennaHeight = siteBuffer.getInt();
            int groundHeight = siteBuffer.getInt();
            System.out.printf("天线高度: %d米%n", antennaHeight);
            System.out.printf("地面高度: %d米%n", groundHeight);
            dicData.put("antenna_height", antennaHeight);
            dicData.put("ground_height", groundHeight);

            // 工作频率
            float frequency = siteBuffer.getFloat();
            System.out.printf("工作频率: %.2f兆赫%n", frequency);
            dicData.put("frequency", frequency);

            // 波束宽度
            float beamWidthHori = siteBuffer.getFloat();
            float beamWidthVert = siteBuffer.getFloat();
            System.out.printf("水平波束宽度: %.2f度%n", beamWidthHori);
            System.out.printf("垂直波束宽度: %.2f度%n", beamWidthVert);
            dicData.put("beam_width_horizontal", beamWidthHori);
            dicData.put("beam_width_vertical", beamWidthVert);

            // RDA版本号
            int rdaVersion = siteBuffer.getInt();
            System.out.printf("RDA版本号: %d%n", rdaVersion);
            dicData.put("rda_version", rdaVersion);

            // 雷达类型
            short radarType = siteBuffer.getShort();
            System.out.printf("雷达类型: %d%n", radarType);
            dicData.put("radar_type", radarType);

            // 天线增益 (编码为实际的100倍)
            short antennaGain = siteBuffer.getShort();
            float actualAntennaGain = antennaGain / 100.0f;
            System.out.printf("天线增益: %.2f分贝%n", actualAntennaGain);
            dicData.put("antenna_gain", actualAntennaGain);

            // 发射馈线损耗
            short transmittingFeederLoss = siteBuffer.getShort();
            float actualTransmittingLoss = transmittingFeederLoss / 100.0f;
            System.out.printf("发射馈线损耗: %.2f分贝%n", actualTransmittingLoss);
            dicData.put("transmitting_feeder_loss", actualTransmittingLoss);

            // 接收馈线损耗
            short receivingFeederLoss = siteBuffer.getShort();
            float actualReceivingLoss = receivingFeederLoss / 100.0f;
            System.out.printf("接收馈线损耗: %.2f分贝%n", actualReceivingLoss);
            dicData.put("receiving_feeder_loss", actualReceivingLoss);

            // 公共数据块-任务配置块
            System.out.println("\n=== 任务配置块 ===");
            byte[] taskConfig = new byte[256];
            buffer.get(taskConfig);
            ByteBuffer taskBuffer = ByteBuffer.wrap(taskConfig);
            taskBuffer.order(ByteOrder.LITTLE_ENDIAN);

            // 任务名称 (32字节)
            byte[] taskNameBytes = new byte[32];
            taskBuffer.get(taskNameBytes);
            String taskName = new String(taskNameBytes).trim();
            System.out.printf("任务名称: '%s'%n", taskName);
            dicData.put("task_name", taskName);

            // 任务描述 (128字节)
            byte[] taskDescriptionBytes = new byte[128];
            taskBuffer.get(taskDescriptionBytes);
            String taskDescription = new String(taskDescriptionBytes).trim();
            if (!taskDescription.isEmpty()) {
                System.out.printf("任务描述: '%s'%n", taskDescription);
                dicData.put("task_description", taskDescription);
            }

            // 极化方式
            int polarizationType = taskBuffer.getInt();
            String polarizationDesc = getPolarizationDescription(polarizationType);
            System.out.printf("极化方式: %d (%s)%n", polarizationType, polarizationDesc);
            dicData.put("polarization_type", polarizationType);

            // 扫描任务类型
            int scanType = taskBuffer.getInt();
            String scanTypeDesc = getScanTypeDescription(scanType);
            System.out.printf("扫描任务类型: %d (%s)%n", scanType, scanTypeDesc);
            dicData.put("scan_type", scanType);

            // 脉冲宽度
            int pulseWidth = taskBuffer.getInt();
            System.out.printf("脉冲宽度: %d纳秒%n", pulseWidth);
            dicData.put("pulse_width", pulseWidth);

            // 扫描开始时间
            int scanStartTime = taskBuffer.getInt();
            System.out.printf("扫描开始时间: %d (UTC秒)%n", scanStartTime);
            LocalDateTime scanDateTime = convertUnixTimeToLocalDateTime(scanStartTime);
            if (scanDateTime != null) {
                System.out.printf("扫描开始时间: %s%n", scanDateTime);
                dicData.put("scan_start_time", scanDateTime.toString());
            }
            dicData.put("scan_start_time_seconds", scanStartTime);

            // 扫描层数
            int cutNumber = taskBuffer.getInt();
            System.out.printf("扫描层数: %d%n", cutNumber);
            dicData.put("cut_number", cutNumber);

            // 水平通道噪声
            float horizontalNoise = taskBuffer.getFloat();
            if (!isDefaultFloatValue(horizontalNoise)) {
                System.out.printf("水平通道噪声: %.2f分贝毫瓦%n", horizontalNoise);
                dicData.put("horizontal_noise", horizontalNoise);
            }

            // 垂直通道噪声
            float verticalNoise = taskBuffer.getFloat();
            if (!isDefaultFloatValue(verticalNoise)) {
                System.out.printf("垂直通道噪声: %.2f分贝毫瓦%n", verticalNoise);
                dicData.put("vertical_noise", verticalNoise);
            }

            // 水平通道标定值
            float horizontalCalibration = taskBuffer.getFloat();
            if (!isDefaultFloatValue(horizontalCalibration)) {
                System.out.printf("水平通道标定值: %.2f分贝%n", horizontalCalibration);
                dicData.put("horizontal_calibration", horizontalCalibration);
            }

            // 垂直通道标定值
            float verticalCalibration = taskBuffer.getFloat();
            if (!isDefaultFloatValue(verticalCalibration)) {
                System.out.printf("垂直通道标定值: %.2f分贝%n", verticalCalibration);
                dicData.put("vertical_calibration", verticalCalibration);
            }

            // 公共数据块-扫描配置块
            System.out.printf("%n=== 扫描配置块 (%d层) ===%n", cutNumber);
            List<Map<String, Object>> cutConfigs = new ArrayList<>();

            for (int i = 0; i < cutNumber; i++) {
                byte[] cutConfig = new byte[256];
                buffer.get(cutConfig);
                ByteBuffer cutBuffer = ByteBuffer.wrap(cutConfig);
                cutBuffer.order(ByteOrder.LITTLE_ENDIAN);

                Map<String, Object> cutData = new HashMap<>();
                System.out.printf("%n--- 扫描层 #%d ---%n", i + 1);

                // 处理模式
                int processMode = cutBuffer.getInt();
                String processModeDesc = getProcessModeDescription(processMode);
                System.out.printf("处理模式: %d (%s)%n", processMode, processModeDesc);
                cutData.put("process_mode", processMode);

                // 波形类别
                int waveForm = cutBuffer.getInt();
                String waveFormDesc = getWaveFormDescription(waveForm);
                System.out.printf("波形类别: %d (%s)%n", waveForm, waveFormDesc);
                cutData.put("wave_form", waveForm);

                // 脉冲重复频率
                float prf1 = cutBuffer.getFloat();
                float prf2 = cutBuffer.getFloat();
                System.out.printf("脉冲重复频率1: %.1f Hz%n", prf1);
                System.out.printf("脉冲重复频率2: %.1f Hz%n", prf2);
                cutData.put("prf1", prf1);
                cutData.put("prf2", prf2);

                // 速度退模频方法
                int dealiasingMode = cutBuffer.getInt();
                String dealiasingDesc = getDealiasingModeDescription(dealiasingMode);
                System.out.printf("速度退模频方法: %d (%s)%n", dealiasingMode, dealiasingDesc);
                cutData.put("dealiasing_mode", dealiasingMode);

                // 方位角和俯仰角
                float azimuth = cutBuffer.getFloat();
                float elevation = cutBuffer.getFloat();
                System.out.printf("方位角: %.2f度%n", azimuth);
                System.out.printf("俯仰角: %.2f度%n", elevation);
                cutData.put("azimuth", azimuth);
                cutData.put("elevation", elevation);

                cutConfigs.add(cutData);
            }

            dicData.put("cut_configurations", cutConfigs);

            // 解析产品头信息
            System.out.println("\n=== 产品头信息块 ===");
            byte[] productHeader = new byte[128];
            buffer.get(productHeader);
            ByteBuffer productBuffer = ByteBuffer.wrap(productHeader);
            productBuffer.order(ByteOrder.LITTLE_ENDIAN);

            int type = productBuffer.getInt();
            System.out.printf("产品类型: %d%n", type);
            dicData.put("product_header_type", type);

            // 产品名称
            byte[] productNameBytes = new byte[32];
            productBuffer.get(productNameBytes);
            String productName = new String(productNameBytes).trim();
            System.out.printf("产品名称: '%s'%n", productName);
            dicData.put("product_name", productName);

            // 产品生成时间
            int generationTime = productBuffer.getInt();
            System.out.printf("产品生成时间: %d (UTC秒)%n", generationTime);
            LocalDateTime generationDateTime = convertUnixTimeToLocalDateTime(generationTime);
            if (generationDateTime != null) {
                System.out.printf("产品生成时间: %s%n", generationDateTime);
                dicData.put("generation_time", generationDateTime.toString());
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
            String projectionDesc = getProjectionTypeDescription(projectionType);
            System.out.printf("投影类型: %d (%s)%n", projectionType, projectionDesc);
            dicData.put("projection_type", projectionType);

            // 数据类型
            int dataType1 = productBuffer.getInt();
            int dataType2 = productBuffer.getInt();
            System.out.printf("数据类型#1: %d%n", dataType1);
            System.out.printf("数据类型#2: %d%n", dataType2);
            dicData.put("data_type1", dataType1);
            dicData.put("data_type2", dataType2);

            // 产品参数块
            System.out.println("\n=== 产品参数块 ===");
            byte[] productParam = new byte[64];
            buffer.get(productParam);
            ByteBuffer paramBuffer = ByteBuffer.wrap(productParam);
            paramBuffer.order(ByteOrder.LITTLE_ENDIAN);

            // THP产品参数
            int baseProduct = paramBuffer.getInt();
            System.out.printf("输入产品类型: %d%n", baseProduct);
            dicData.put("base_product", baseProduct);

            int cappiHeight = paramBuffer.getInt();
            System.out.printf("CAPPI高度: %d米%n", cappiHeight);
            dicData.put("cappi_height", cappiHeight);

            int cappiFill = paramBuffer.getInt();
            System.out.printf("CAPPI填充: %s%n", cappiFill == 1 ? "是" : "否");
            dicData.put("cappi_fill", cappiFill);

            int rainGageAdjustment = paramBuffer.getInt();
            System.out.printf("雨量计修正: %s%n", rainGageAdjustment == 1 ? "是" : "否");
            dicData.put("rain_gage_adjustment", rainGageAdjustment);

            int hours = paramBuffer.getInt();
            System.out.printf("小时数: %d小时%n", hours);
            dicData.put("hours", hours);

            // 解析径向数据格式 (OHP) - 直接使用OHP逻辑，不再判断fileType
            System.out.println("\n=== OHP径向数据格式 ===");

            // 径向头信息块
            System.out.println("\n--- 径向头信息块 ---");
            int dataType = buffer.getInt();
            System.out.printf("数据类型: %d%n", dataType);
            dicData.put("radial_data_type", dataType);

            int scale = buffer.getInt();
            System.out.printf("数据编码比例: %d%n", scale);
            dicData.put("scale", scale);

            int offset = buffer.getInt();
            System.out.printf("数据编码偏移量: %d%n", offset);
            dicData.put("offset", offset);

            short byteLen = buffer.getShort();
            System.out.printf("库字节长度: %d%n", byteLen);
            dicData.put("byte_length", byteLen);

            short flags = buffer.getShort();
            System.out.printf("标志位: %d%n", flags);
            dicData.put("flags", flags);

            int resolution = buffer.getInt();
            System.out.printf("距离分辨率: %d米%n", resolution);
            dicData.put("resolution", resolution);

            int startJuLi = buffer.getInt();
            System.out.printf("起始距离: %d米%n", startJuLi);
            dicData.put("start_distance", startJuLi);

            int maxJuLi = buffer.getInt();
            System.out.printf("最大距离: %d米%n", maxJuLi);
            dicData.put("max_distance", maxJuLi);

            int jingXiangCount = buffer.getInt();
            System.out.printf("径向个数: %d%n", jingXiangCount);
            dicData.put("radial_count", jingXiangCount);

            int maxCode = buffer.getInt();
            System.out.printf("最大编码值: %d%n", maxCode);
            dicData.put("max_code", maxCode);

            int maxValueJuLi = buffer.getInt();
            System.out.printf("最大值距离: %d米%n", maxValueJuLi);
            dicData.put("max_value_distance", maxValueJuLi);

            float maxFangWeiJiao = buffer.getFloat();
            System.out.printf("最大值方位角: %.2f度%n", maxFangWeiJiao);
            dicData.put("max_azimuth", maxFangWeiJiao);

            int minCode = buffer.getInt();
            System.out.printf("最小编码值: %d%n", minCode);
            dicData.put("min_code", minCode);

            int minValueJuLi = buffer.getInt();
            System.out.printf("最小值距离: %d米%n", minValueJuLi);
            dicData.put("min_value_distance", minValueJuLi);

            float minFangWeiJiao = buffer.getFloat();
            System.out.printf("最小值方位角: %.2f度%n", minFangWeiJiao);
            dicData.put("min_azimuth", minFangWeiJiao);

            // 跳过保留字段
            byte[] reserved = new byte[8];
            buffer.get(reserved);

            // 径向数据块
            System.out.println("\n--- 径向数据块 ---");
            List<Map<String, Object>> radialDataList = new ArrayList<>();

            for (int i = 0; i < jingXiangCount; i++) {
                Map<String, Object> radialData = new HashMap<>();

                float startFangWeiJiao = buffer.getFloat();
                float jingXiangJiaoDuKuanDu = buffer.getFloat();
                int binCount = buffer.getInt();
                radialData.put("azimuth", startFangWeiJiao);
                radialData.put("angular_width", jingXiangJiaoDuKuanDu);
                radialData.put("bin_count", binCount);

                // 跳过保留字段
                byte[] radialReserved = new byte[20];
                buffer.get(radialReserved);

                // 读取距离库数据
                List<Double> binValues = new ArrayList<>();
                for (int j = 0; j < binCount; j++) {
                    double value = 9999.0; // 默认无效值

                    if (byteLen == 1) {
                        byte data = buffer.get();
                        int unsignedData = data & 0xFF;
                        if (unsignedData < 5) {
                            value = 9999.0; // 特殊编码值
                        } else {
                            value = (unsignedData - offset) * 1.0 / scale;
                        }
                    } else if (byteLen == 2) {
                        short data = buffer.getShort();
                        int unsignedData = data & 0xFFFF;
                        if (unsignedData < 5) {
                            value = 9999.0; // 特殊编码值
                        } else {
                            value = (unsignedData - offset) * 1.0 / scale;
                        }
                    }
                    binValues.add(value);
                }
                radialData.put("bin_values", binValues);
                radialDataList.add(radialData);
            }

            dicData.put("radial_data", radialDataList);

            // THP特有的QPE偏差数据块
            System.out.println("\n=== THP QPE偏差数据块 ===");
            List<Map<String, Object>> qpeBiasDataList = new ArrayList<>();
            // 读取持续小时数
            int continueHours = buffer.getInt();
            System.out.printf("持续小时数: %d小时%n", continueHours);
            dicData.put("continue_hours", continueHours);

            // 按小时重复读取QPE偏差数据
            for (int hour = 0; hour < continueHours; hour++) {
                Map<String, Object> qpeBiasData = new HashMap<>();

                // 扫描时间
                int scanTime = buffer.getInt();
                System.out.printf("小时 %d - 扫描时间: %d (UTC秒)%n", hour + 1, scanTime);
                LocalDateTime scanTimeDateTime = convertUnixTimeToLocalDateTime(scanTime);
                if (scanTimeDateTime != null) {
                    System.out.printf("小时 %d - 扫描时间: %s%n", hour + 1, scanTimeDateTime);
                    qpeBiasData.put("scan_time", scanTimeDateTime.toString());
                }
                qpeBiasData.put("scan_time_seconds", scanTime);

                // 平均偏差
                float meanBias = buffer.getFloat();
                System.out.printf("小时 %d - 平均偏差: %.3f%n", hour + 1, meanBias);
                qpeBiasData.put("mean_bias", meanBias);

                // 方差
                float errorVariance = buffer.getFloat();
                System.out.printf("小时 %d - 误差方差: %.3f%n", hour + 1, errorVariance);
                qpeBiasData.put("error_variance", errorVariance);

                // 产品校正
                int productAdjusted = buffer.getInt();
                System.out.printf("小时 %d - 产品校正: %s%n", hour + 1, productAdjusted == 1 ? "是" : "否");
                qpeBiasData.put("product_adjusted", productAdjusted == 1);

                qpeBiasDataList.add(qpeBiasData);
            }

            dicData.put("qpe_bias_data", qpeBiasDataList);

            System.out.println("\n=== THP文件解析完成 ===");

        } catch (IOException e) {
            e.printStackTrace();
            return null;
        }

        // 将Map转换为JSON字符串并直接返回
        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(dicData);
        } catch (JsonProcessingException e) {
            e.printStackTrace();
            return null;
        }
    }


    // 辅助方法
    private static String getPolarizationDescription(int type) {
        switch (type) {
            case 1: return "水平极化";
            case 2: return "垂直极化";
            case 3: return "水平/垂直同时";
            case 4: return "水平/垂直交替";
            default: return "未知";
        }
    }

    private static String getScanTypeDescription(int type) {
        switch (type) {
            case 0: return "体扫";
            case 1: return "单层PPI";
            case 2: return "单层RHI";
            case 3: return "单层扇扫";
            case 4: return "扇体扫";
            case 5: return "多层RHI";
            case 6: return "手工扫描";
            default: return "未知";
        }
    }

    private static String getProcessModeDescription(int mode) {
        switch (mode) {
            case 1: return "PPP";
            case 2: return "FFT";
            default: return "未知";
        }
    }

    private static String getWaveFormDescription(int form) {
        switch (form) {
            case 0: return "CS连续监测";
            case 1: return "CD连续多普勒";
            case 2: return "CDX多普勒扩展";
            case 3: return "Rx Test";
            case 4: return "BATCH批模式";
            case 5: return "Dual PRF双PRF";
            case 6: return "Staggered PRT参差PRT";
            default: return "未知";
        }
    }

    private static String getDealiasingModeDescription(int mode) {
        switch (mode) {
            case 1: return "单PRF";
            case 2: return "双PRF3:2模式";
            case 3: return "双PRF4:3模式";
            case 4: return "双PRF5:4模式";
            default: return "未知";
        }
    }

    private static String getProjectionTypeDescription(int type) {
        switch (type) {
            case 1: return "麦卡托投影";
            case 2: return "等距方位投影";
            case 13: return "兰勃特方位等积投影";
            default: return "未知";
        }
    }

    private static LocalDateTime convertUnixTimeToLocalDateTime(int unixTime) {
        try {
            return Instant.ofEpochSecond(unixTime)
                    .atZone(ZoneId.of("UTC"))
                    .toLocalDateTime();
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean isDefaultFloatValue(float value) {
        return Math.abs(value - (-999999.0f)) < 0.001f;
    }

}