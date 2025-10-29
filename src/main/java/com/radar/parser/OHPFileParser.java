package com.radar.parser;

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

public class OHPFileParser {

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

            System.out.println("=== 开始解析OHP文件 ===");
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

            // OHP产品参数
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

            // 解析径向数据格式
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

//                    System.out.printf("径向 #%d: 起始方位角=%.2f°, 角度宽度=%.2f°, 库数=%d%n",
//                            i + 1, startFangWeiJiao, jingXiangJiaoDuKuanDu, binCount);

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

//                    // 每10个径向打印一次进度
//                    if ((i + 1) % 10 == 0) {
//                        System.out.printf("已解析 %d/%d 个径向数据...%n", i + 1, jingXiangCount);
//                    }
                }

                dicData.put("radial_data", radialDataList);

                // QPE偏差数据块和适配参数数据块
                System.out.println("\n--- QPE偏差数据块 ---");

                // QPE偏差数据块
                float pingJunPianCha = buffer.getFloat();
                float fangCha = buffer.getFloat();
                int chanPinJiaoZheng = buffer.getInt();

                System.out.printf("平均偏差: %.3f%n", pingJunPianCha);
                System.out.printf("误差方差: %.3f%n", fangCha);
                System.out.printf("产品校正: %s%n", chanPinJiaoZheng == 1 ? "是" : "否");

                dicData.put("mean_bias", pingJunPianCha);
                dicData.put("error_variance", fangCha);
                dicData.put("product_adjusted", chanPinJiaoZheng == 1);

                // 适配参数数据块
                System.out.println("\n--- 适配参数数据块 ---");
                Map<String, Object> adaptationParams = new HashMap<>();

                float MINTHRFL = buffer.getFloat();
                float MAXTHRFL = buffer.getFloat();
                float REFLECTLT = buffer.getFloat();
                int RNGTLTIN = buffer.getInt();
                int RNGTLTOUT = buffer.getInt();
                int MAXRNGBI = buffer.getInt();
                int MINARECHO = buffer.getInt();
                float MINREFLAA = buffer.getFloat();
                float MAXARPCT = buffer.getFloat();
                int CZM = buffer.getInt();
                float CZP = buffer.getFloat();
                float MINDBZRFL = buffer.getFloat();
                float MAXDBZRFL = buffer.getFloat();
                float MINRNGBI = buffer.getFloat();
                int MAXSPDSTM = buffer.getInt();
                float THRMXTDIF = buffer.getFloat();
                int MINARTIMC = buffer.getInt();
                float PRMTIMC1 = buffer.getFloat();
                float PRMTIMC2 = buffer.getFloat();
                int MXRATCHG = buffer.getInt();
                int RNGCUTOFF = buffer.getInt();
                float RNGCOEF1 = buffer.getFloat();
                float RNGCOEF2 = buffer.getFloat();
                float RNGCOEF3 = buffer.getFloat();
                float MINPRATE = buffer.getFloat();
                float MAXPRATE = buffer.getFloat();
                int TIMRESTRT = buffer.getInt();
                int MAXTIMINT = buffer.getInt();
                int MINTIMPD = buffer.getInt();
                int THOURLI = buffer.getInt();
                int ENTIMGAG = buffer.getInt();
                int MAXPRDVAL = buffer.getInt();
                int MAXHLYVAL = buffer.getInt();
                int TIMBIEST = buffer.getInt();
                int THRNSETS = buffer.getInt();
                float RESETBI = buffer.getFloat();
                float RESMSQER = buffer.getFloat();
                float MAXMSQER = buffer.getFloat();
                int THRTIMDIF = buffer.getInt();
                float MXTIMPROP = buffer.getFloat();
                float SYSNOISE = buffer.getFloat();
                float VARADJFAC = buffer.getFloat();
                float THGAGDISC = buffer.getFloat();
                int MAXGAGACC = buffer.getInt();
                float THRRGACUM = buffer.getFloat();

                // 打印适配参数
                System.out.printf("最小反射率门限: %.1f dBZ%n", MINTHRFL);
                System.out.printf("最大反射率门限: %.1f dBZ%n", MAXTHRFL);
                System.out.printf("反射率测试下限: %.1f dBZ%n", REFLECTLT);
                System.out.printf("内侧检测距离: %d km%n", RNGTLTIN);
                System.out.printf("外侧检测距离: %d km%n", RNGTLTOUT);
                System.out.printf("双层扫描最大距离: %d km%n", MAXRNGBI);
                System.out.printf("最小降水面积: %d km²%n", MINARECHO);
                System.out.printf("最小区域平均反射率: %.1f dBZ%n", MINREFLAA);
                System.out.printf("最大面积衰减比: %.1f%%%n", MAXARPCT);
                System.out.printf("降水率累积系数: %d%n", CZM);
                System.out.printf("降水率乘方系数: %.1f%n", CZP);

                // 存储适配参数
                adaptationParams.put("MINTHRFL", MINTHRFL);
                adaptationParams.put("MAXTHRFL", MAXTHRFL);
                adaptationParams.put("REFLECTLT", REFLECTLT);
                adaptationParams.put("RNGTLTIN", RNGTLTIN);
                adaptationParams.put("RNGTLTOUT", RNGTLTOUT);
                adaptationParams.put("MAXRNGBI", MAXRNGBI);
                adaptationParams.put("MINARECHO", MINARECHO);
                adaptationParams.put("MINREFLAA", MINREFLAA);
                adaptationParams.put("MAXARPCT", MAXARPCT);
                adaptationParams.put("CZM", CZM);
                adaptationParams.put("CZP", CZP);
                adaptationParams.put("MINDBZRFL", MINDBZRFL);
                adaptationParams.put("MAXDBZRFL", MAXDBZRFL);
                adaptationParams.put("MINRNGBI", MINRNGBI);
                adaptationParams.put("MAXSPDSTM", MAXSPDSTM);
                adaptationParams.put("THRMXTDIF", THRMXTDIF);
                adaptationParams.put("MINARTIMC", MINARTIMC);
                adaptationParams.put("PRMTIMC1", PRMTIMC1);
                adaptationParams.put("PRMTIMC2", PRMTIMC2);
                adaptationParams.put("MXRATCHG", MXRATCHG);
                adaptationParams.put("RNGCUTOFF", RNGCUTOFF);
                adaptationParams.put("RNGCOEF1", RNGCOEF1);
                adaptationParams.put("RNGCOEF2", RNGCOEF2);
                adaptationParams.put("RNGCOEF3", RNGCOEF3);
                adaptationParams.put("MINPRATE", MINPRATE);
                adaptationParams.put("MAXPRATE", MAXPRATE);
                adaptationParams.put("TIMRESTRT", TIMRESTRT);
                adaptationParams.put("MAXTIMINT", MAXTIMINT);
                adaptationParams.put("MINTIMPD", MINTIMPD);
                adaptationParams.put("THOURLI", THOURLI);
                adaptationParams.put("ENTIMGAG", ENTIMGAG);
                adaptationParams.put("MAXPRDVAL", MAXPRDVAL);
                adaptationParams.put("MAXHLYVAL", MAXHLYVAL);
                adaptationParams.put("TIMBIEST", TIMBIEST);
                adaptationParams.put("THRNSETS", THRNSETS);
                adaptationParams.put("RESETBI", RESETBI);
                adaptationParams.put("RESMSQER", RESMSQER);
                adaptationParams.put("MAXMSQER", MAXMSQER);
                adaptationParams.put("THRTIMDIF", THRTIMDIF);
                adaptationParams.put("MXTIMPROP", MXTIMPROP);
                adaptationParams.put("SYSNOISE", SYSNOISE);
                adaptationParams.put("VARADJFAC", VARADJFAC);
                adaptationParams.put("THGAGDISC", THGAGDISC);
                adaptationParams.put("MAXGAGACC", MAXGAGACC);
                adaptationParams.put("THRRGACUM", THRRGACUM);

                dicData.put("adaptation_parameters", adaptationParams);

                System.out.println("\n=== OHP文件解析完成 ===");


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

//    // 添加写入JSON文件的方法
//    public static void writeJsonToFile(String jsonContent, String outputFilePath) {
//        if (jsonContent == null || jsonContent.isEmpty()) {
//            System.out.println("JSON内容为空，无法写入文件");
//            return;
//        }
//
//        try (BufferedWriter writer = new BufferedWriter(new FileWriter(outputFilePath))) {
//            writer.write(jsonContent);
//            System.out.println("\nJSON文件已成功写入: " + outputFilePath);
//        } catch (IOException e) {
//            e.printStackTrace();
//            System.out.println("写入JSON文件失败: " + e.getMessage());
//        }
//    }

//    // 手动实现简单的JSON序列化
//    private static String convertToJson(Map<String, Object> data) {
//        StringBuilder json = new StringBuilder();
//        json.append("{\n");
//
//        int count = 0;
//        for (Map.Entry<String, Object> entry : data.entrySet()) {
//            if (count > 0) {
//                json.append(",\n");
//            }
//
//            json.append("  \"").append(entry.getKey()).append("\": ");
//            Object value = entry.getValue();
//
//            if (value == null) {
//                json.append("null");
//            } else if (value instanceof String) {
//                json.append("\"").append(escapeJsonString((String) value)).append("\"");
//            } else if (value instanceof Number || value instanceof Boolean) {
//                json.append(value);
//            } else if (value instanceof List) {
//                json.append(convertListToJson((List<?>) value));
//            } else if (value instanceof Map) {
//                json.append(convertToJson((Map<String, Object>) value));
//            } else {
//                json.append("\"").append(escapeJsonString(value.toString())).append("\"");
//            }
//
//            count++;
//        }
//
//        json.append("\n}");
//        return json.toString();
//    }

//    private static String convertListToJson(List<?> list) {
//        StringBuilder json = new StringBuilder();
//        json.append("[");
//
//        for (int i = 0; i < list.size(); i++) {
//            if (i > 0) {
//                json.append(", ");
//            }
//
//            Object item = list.get(i);
//            if (item instanceof String) {
//                json.append("\"").append(escapeJsonString((String) item)).append("\"");
//            } else if (item instanceof Number || item instanceof Boolean) {
//                json.append(item);
//            } else if (item instanceof List) {
//                json.append(convertListToJson((List<?>) item));
//            } else if (item instanceof Map) {
//                json.append(convertToJson((Map<String, Object>) item));
//            } else {
//                json.append("\"").append(escapeJsonString(item.toString())).append("\"");
//            }
//        }
//
//        json.append("]");
//        return json.toString();
//    }

//    private static String escapeJsonString(String str) {
//        return str.replace("\\", "\\\\")
//                .replace("\"", "\\\"")
//                .replace("\b", "\\b")
//                .replace("\f", "\\f")
//                .replace("\n", "\\n")
//                .replace("\r", "\\r")
//                .replace("\t", "\\t");
//    }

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

//    // 主方法用于测试
//    public static void main(String[] args) {
//        String filePath = "E:\\知网\\二进制文件解析\\Z9475\\Z9475\\OHP\\Z_RADR_I_Z9475_20251016004735_P_DOR_CB_OHP_150_200_NUL_FMT.bin";
//        String result = readFileJiangShui(filePath, "OHP");
//
//        System.out.println("\n=== 最终JSON输出 ===");
//        System.out.println(result);
//
//        // 指定输出文件路径并写入
//        String outputPath = "OHP004735.json";
//        writeJsonToFile(result, outputPath);
//    }
}