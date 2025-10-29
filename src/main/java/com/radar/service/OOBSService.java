package com.radar.service;

import com.radar.request.RadarRequest;
import com.radar.response.RadarResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.Pattern;

@Service
public class OOBSService {

    private static final Logger logger = LoggerFactory.getLogger(OOBSService.class);

    // 从配置文件读取读取雷达据根目录
    @Value("${radar.data.root}")
    private String radarDataRoot;

    // 时间格式
    private static final SimpleDateFormat TIME_FORMAT = new SimpleDateFormat("yyyyMMddHHmmss");
    private static final Pattern TIME_PATTERN = Pattern.compile("\\d{14}");

    /**
     * 解析ROBS雷达数据文件
     */
    public List<RadarResponse> parseRadarData(RadarRequest request) {
        return parseRadarDataByType(request, "ROBS");
    }

    /**
     * 解析OOBS雷达数据文件
     */
    public List<RadarResponse> parseOOBSData(RadarRequest request) {
        return parseRadarDataByType(request, "OOBS");
    }

    /**
     * 通用解析雷达数据文件方法
     */
    private List<RadarResponse> parseRadarDataByType(RadarRequest request, String dataType) {
        logger.info("开始解析{}雷达数据，请求参数: stationId={}, startTime={}, endTime={}",
                dataType, request.getStationId(), request.getStartTime(), request.getEndTime());

        // 1. 构建响应对象列表
        List<RadarResponse> responses = new ArrayList<>();

        try {
            // 2. 直接使用20251021090000这种格式，不进行时间格式转换
            String startTime = request.getStartTime(); // 格式：20251021090000
            String endTime = request.getEndTime();     // 格式：20251021093000

            logger.debug("验证时间格式: startTime={}, endTime={}", startTime, endTime);

            // 验证时间格式是否正确（14位数字）
            if (!isValidTimeFormat(startTime) || !isValidTimeFormat(endTime)) {
                String errorMsg = "时间格式不正确，应为14位数字格式：yyyyMMddHHmmss";
                logger.error(errorMsg);
                throw new IllegalArgumentException(errorMsg);
            }

            // 3. 获取所有需要搜索的日期目录
            String stationId = request.getStationId();
            logger.debug("开始构建日期目录列表，站点ID: {}", stationId);
            List<File> dateDirs = getAllDateDirs(stationId, startTime, endTime, dataType);

            if (dateDirs.isEmpty()) {
                logger.warn("未找到任何有效的{}日期目录", dataType);
            } else {
                logger.info("找到 {} 个{}日期目录需要搜索", dateDirs.size(), dataType);
            }

            // 4. 在所有日期目录中查找匹配的文件
            logger.debug("开始在 {} 个目录中搜索匹配的文件", dateDirs.size());
            List<File> matchingFiles = findAllMatchingFilesInAllDirs(dateDirs, stationId, startTime, endTime, dataType);
            if (matchingFiles.isEmpty()) {
                String errorMsg = String.format("未找到时间在 [%s] 到 [%s] 范围内的%s数据文件", startTime, endTime, dataType);
                logger.error(errorMsg);
                throw new FileNotFoundException(errorMsg);
            }

            logger.info("找到 {} 个匹配的{}数据文件", matchingFiles.size(), dataType);

            // 5. 解析所有匹配的文件
            int successCount = 0;
            for (File dataFile : matchingFiles) {
                try {
                    // 为每个文件创建新的响应对象和字段映射
                    RadarResponse response = new RadarResponse();
                    Map<String, Object> fields = new HashMap<>();

                    logger.debug("开始解析文件内容: {}", dataFile.getName());
                    if ("OOBS".equals(dataType)) {
                        parseOBSFileContent(dataFile, response, fields, startTime, endTime);
                    } else {
                        parseROBSFileContent(dataFile, response, fields, startTime, endTime);
                    }

                    responses.add(response);
                    successCount++;
                    logger.info("文件解析成功: {}, 数据行数: {}", dataFile.getName(), getDataCountFromFields(fields));

                } catch (Exception e) {
                    logger.error("解析文件 {} 失败: {}", dataFile.getName(), e.getMessage());
                    // 继续解析其他文件，不中断整个流程
                }
            }

            logger.info("{}雷达数据解析完成，成功解析 {} 个文件，失败 {} 个文件",
                    dataType, successCount, matchingFiles.size() - successCount);

        } catch (Exception e) {
            logger.error("解析{}雷达数据失败: {}", dataType, e.getMessage(), e);
            throw new RuntimeException("解析失败：" + e.getMessage());
        }

        return responses;
    }

    /**
     * 获取所有需要搜索的日期目录
     */
    private List<File> getAllDateDirs(String stationId, String startTime, String endTime, String dataType) {
        List<File> dateDirs = new ArrayList<>();

        try {
            // 解析开始时间和结束时间
            Date startDate = TIME_FORMAT.parse(startTime);
            Date endDate = TIME_FORMAT.parse(endTime);

            Calendar calendar = Calendar.getInstance();
            calendar.setTime(startDate);

            int dayCount = 0;
            // 遍历开始时间到结束时间之间的每一天
            while (!calendar.getTime().after(endDate)) {
                String currentDateStr = TIME_FORMAT.format(calendar.getTime()).substring(0, 8);
                String year = currentDateStr.substring(0, 4);

                String dateDirPath = radarDataRoot
                        + File.separator + stationId
                        + File.separator + dataType
                        + File.separator + year
                        + File.separator + currentDateStr;

                File dateDir = new File(dateDirPath);
                if (dateDir.exists() && dateDir.isDirectory()) {
                    dateDirs.add(dateDir);
                    logger.debug("找到有效{}日期目录: {}", dataType, dateDirPath);
                } else {
                    logger.debug("{}目录不存在或不是目录: {}", dataType, dateDirPath);
                }

                // 增加一天
                calendar.add(Calendar.DAY_OF_MONTH, 1);
                dayCount++;
            }

            logger.info("遍历了 {} 天，找到 {} 个有效{}目录", dayCount, dateDirs.size(), dataType);

        } catch (Exception e) {
            logger.error("构建{}日期目录列表失败: {}", dataType, e.getMessage(), e);
        }

        return dateDirs;
    }

    /**
     * 在所有日期目录中查找所有匹配的文件
     */
    private List<File> findAllMatchingFilesInAllDirs(List<File> dateDirs, String stationId,
                                                     String startTime, String endTime, String dataType) {
        List<File> matchingFiles = new ArrayList<>();
        int totalFilesChecked = 0;

        for (File dateDir : dateDirs) {
            logger.debug("在{}目录中搜索文件: {}", dataType, dateDir.getAbsolutePath());

            File[] files = dateDir.listFiles((dir, name) ->
                    name.startsWith("Z_RADA_I_" + stationId + "_") &&
                            name.endsWith(".TXT")
            );

            if (files == null || files.length == 0) {
                logger.debug("{}目录 {} 中没有找到匹配的文件", dataType, dateDir.getName());
                continue;
            }

            logger.debug("在{}目录 {} 中找到 {} 个候选文件", dataType, dateDir.getName(), files.length);
            totalFilesChecked += files.length;

            for (File file : files) {
                try {
                    logger.debug("检查{}文件: {}", dataType, file.getName());
                    String fileObsTime = parseObservationTimeFromFile(file, dataType);

                    if (fileObsTime != null) {
                        logger.debug("{}文件 {} 的观测时间: {}", dataType, file.getName(), fileObsTime);

                        if (isTimeInRange(fileObsTime, startTime, endTime)) {
                            logger.info("找到匹配的{}文件: {}, 观测时间: {}", dataType, file.getName(), fileObsTime);
                            matchingFiles.add(file);
                        } else {
                            logger.debug("{}文件 {} 的时间 {} 不在请求范围内", dataType, file.getName(), fileObsTime);
                        }
                    } else {
                        logger.warn("无法从{}文件 {} 解析观测时间", dataType, file.getName());
                    }
                } catch (Exception e) {
                    logger.warn("解析{}文件 {} 的时间失败: {}", dataType, file.getName(), e.getMessage());
                    continue;
                }
            }
        }

        logger.info("共检查 {} 个{}文件，找到 {} 个匹配的文件", totalFilesChecked, dataType, matchingFiles.size());
        return matchingFiles;
    }

    /**
     * 解析ROBS文件内容
     */
    private void parseROBSFileContent(File dataFile, RadarResponse response,
                                      Map<String, Object> fields, String startTime, String endTime) {
        // 存储数据的Map
        Map<String, String> hwinddMap = new HashMap<>();
        Map<String, String> hwindvMap = new HashMap<>();
        Map<String, String> vwindvMap = new HashMap<>();
        Map<String, String> hwinddqcMap = new HashMap<>();
        Map<String, String> hwindvqcMap = new HashMap<>();

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(dataFile), StandardCharsets.UTF_8))) {

            String line;
            int lineNum = 0;
            boolean isDataSection = false;
            String fileObsTime = ""; // 文件中的原始时间
            String dataType = "ROBS";
            int dataLineCount = 0;

            while ((line = reader.readLine()) != null) {
                lineNum++;
                line = line.trim();

                // 跳过空行
                if (line.isEmpty()) {
                    continue;
                }

                // 解析头部第一行
                if (lineNum == 1) {
                    response.setDataType("ROBS");
                    logger.debug("ROBS文件第一行: {}", line);
                    continue;
                }

                // 解析头部第二行（站点信息和时间）
                if (lineNum == 2) {
                    String[] parts = line.split("\\s+");
                    if (parts.length >= 6) {
                        // 站点ID（与请求参数一致）
                        response.setStationId(parts[0]);
                        // 文件中的原始观测时间
                        fileObsTime = parts[5];
                        // obsTime和ocourTime使用文件中的原始时间
                        response.setObsTime(fileObsTime);
                        response.setOcourTime(fileObsTime);
                        // 雷达标识固定为LC
                        response.setRadar("LC");

                        logger.debug("ROBS文件头部信息 - 站点ID: {}, 文件观测时间: {}", parts[0], fileObsTime);
                    }
                    continue;
                }

                // 标记数据段开始
                if (line.equals("ROBS")) {
                    isDataSection = true;
                    logger.debug("进入ROBS数据段");
                    continue;
                }

                // 数据段结束
                if (line.equals("NNNN")) {
                    logger.debug("ROBS数据段结束，共解析 {} 行数据", dataLineCount);
                    break;
                }

                // 解析数据段内容
                if (isDataSection) {
                    // 跳过无效数据行（含/////）
                    if (line.contains("/////")) {
                        logger.debug("跳过无效ROBS数据行: {}", line);
                        continue;
                    }

                    // 解析ROBS数据行
                    if (parseROBSDataLine(line, hwinddMap, hwindvMap, vwindvMap, hwinddqcMap, hwindvqcMap)) {
                        dataLineCount++;
                    }
                }
            }

            logger.info("ROBS文件解析完成，总行数: {}, 有效数据行数: {}", lineNum, dataLineCount);

            // 校验文件时间是否在请求范围内
            logger.debug("ROBS文件原始时间: {}", fileObsTime);

            if (!isTimeInRange(fileObsTime, startTime, endTime)) {
                String errorMsg = String.format("ROBS观测时间不在请求的时间范围内: 文件时间=%s, 请求范围=%s~%s",
                        fileObsTime, startTime, endTime);
                logger.error(errorMsg);
                throw new RuntimeException(errorMsg);
            }

            // 设置ROBS fields
            setROBSFields(fields, hwinddMap, hwindvMap, vwindvMap, hwinddqcMap, hwindvqcMap);
            response.setFields(fields);

            logger.debug("ROBS字段设置完成: hwindd={}条, hwindv={}条, vwindv={}条",
                    hwinddMap.size(), hwindvMap.size(), vwindvMap.size());

        } catch (Exception e) {
            logger.error("解析ROBS文件内容失败: {}", e.getMessage(), e);
            throw new RuntimeException("解析ROBS文件内容失败: " + e.getMessage());
        }
    }

    /**
     * 解析OOBS文件内容 - 现在返回与ROBS相同的参数结构
     */
    private void parseOBSFileContent(File dataFile, RadarResponse response,
                                     Map<String, Object> fields, String startTime, String endTime) {
        // 存储数据的Map - 使用与ROBS相同的字段名
        Map<String, String> hwinddMap = new HashMap<>();  // 水平风向
        Map<String, String> hwindvMap = new HashMap<>();  // 水平风速
        Map<String, String> vwindvMap = new HashMap<>();  // 垂直风速
        Map<String, String> hwinddqcMap = new HashMap<>(); // 水平风向质量标识
        Map<String, String> hwindvqcMap = new HashMap<>(); // 水平风速质量标识

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(dataFile), StandardCharsets.UTF_8))) {

            String line;
            int lineNum = 0;
            boolean isDataSection = false;
            String fileObsTime = ""; // 文件中的原始时间
            String dataType = "OOBS";
            int dataLineCount = 0;

            while ((line = reader.readLine()) != null) {
                lineNum++;
                line = line.trim();

                // 跳过空行
                if (line.isEmpty()) {
                    continue;
                }

                // 解析头部第一行
                if (lineNum == 1) {
                    response.setDataType("OOBS");
                    logger.debug("OOBS文件第一行: {}", line);
                    continue;
                }

                // 解析头部第二行（站点信息和时间）
                if (lineNum == 2) {
                    String[] parts = line.split("\\s+");
                    if (parts.length >= 6) {
                        // 站点ID（与请求参数一致）
                        response.setStationId(parts[0]);
                        // 文件中的原始观测时间
                        fileObsTime = parts[5];
                        // obsTime和ocourTime使用文件中的原始时间
                        response.setObsTime(fileObsTime);
                        response.setOcourTime(fileObsTime);
                        // 雷达标识固定为LC
                        response.setRadar("LC");

                        logger.debug("OOBS文件头部信息 - 站点ID: {}, 文件观测时间: {}", parts[0], fileObsTime);
                    }
                    continue;
                }

                // 标记数据段开始
                if (line.equals("OOBS")) {
                    isDataSection = true;
                    logger.debug("进入OOBS数据段");
                    continue;
                }

                // 数据段结束
                if (line.equals("NNNN")) {
                    logger.debug("OOBS数据段结束，共解析 {} 行数据", dataLineCount);
                    break;
                }

                // 解析数据段内容
                if (isDataSection) {
                    // 跳过无效数据行（含/////）
                    if (line.contains("/////")) {
                        logger.debug("跳过无效OOBS数据行: {}", line);
                        continue;
                    }

                    // 解析OOBS数据行 - 现在映射到ROBS字段名
                    if (parseOBSDataLine(line, hwinddMap, hwindvMap, vwindvMap, hwinddqcMap, hwindvqcMap)) {
                        dataLineCount++;
                    }
                }
            }

            logger.info("OOBS文件解析完成，总行数: {}, 有效数据行数: {}", lineNum, dataLineCount);

            // 校验文件时间是否在请求范围内
            logger.debug("OOBS文件原始时间: {}", fileObsTime);

            if (!isTimeInRange(fileObsTime, startTime, endTime)) {
                String errorMsg = String.format("OOBS观测时间不在请求的时间范围内: 文件时间=%s, 请求范围=%s~%s",
                        fileObsTime, startTime, endTime);
                logger.error(errorMsg);
                throw new RuntimeException(errorMsg);
            }

            // 设置OOBS fields - 使用与ROBS相同的字段名
            setOBSFields(fields, hwinddMap, hwindvMap, vwindvMap, hwinddqcMap, hwindvqcMap);
            response.setFields(fields);

            logger.debug("OOBS字段设置完成: hwindd={}条, hwindv={}条, vwindv={}条",
                    hwinddMap.size(), hwindvMap.size(), vwindvMap.size());

        } catch (Exception e) {
            logger.error("解析OOBS文件内容失败: {}", e.getMessage(), e);
            throw new RuntimeException("解析OOBS文件内容失败: " + e.getMessage());
        }
    }

    /**
     * 解析ROBS数据行
     */
    private boolean parseROBSDataLine(String line, Map<String, String> hwinddMap,
                                      Map<String, String> hwindvMap, Map<String, String> vwindvMap,
                                      Map<String, String> hwinddqcMap, Map<String, String> hwindvqcMap) {
        String[] dataParts = line.split("\\s+");
        if (dataParts.length < 4) {
            logger.warn("ROBS数据行格式异常，字段数不足: {}", line);
            return false;
        }

        try {
            String height = dataParts[0];
            String hwindd = dataParts[1];  // 水平风向
            String hwindv = dataParts[2];  // 水平风速
            String vwindv = dataParts[3];  // 垂直风速

            hwinddMap.put(height, hwindd);
            hwindvMap.put(height, hwindv);
            vwindvMap.put(height, vwindv);

            // 质量标识固定为0
            hwinddqcMap.put(height, "0");
            hwindvqcMap.put(height, "0");

            logger.trace("解析ROBS数据行成功 - 高度: {}, 水平风向: {}, 水平风速: {}, 垂直风速: {}",
                    height, hwindd, hwindv, vwindv);
            return true;

        } catch (Exception e) {
            logger.warn("解析ROBS数据行失败: {}", line);
            return false;
        }
    }

    /**
     * 解析OOBS数据行 - 现在映射到ROBS字段名
     */
    private boolean parseOBSDataLine(String line, Map<String, String> hwinddMap,
                                     Map<String, String> hwindvMap, Map<String, String> vwindvMap,
                                     Map<String, String> hwinddqcMap, Map<String, String> hwindvqcMap) {
        String[] dataParts = line.split("\\s+");
        if (dataParts.length < 3) {
            logger.warn("OOBS数据行格式异常，字段数不足: {}", line);
            return false;
        }

        try {
            String height = dataParts[0];
            String windd = dataParts[1];  // 风向 -> 映射为水平风向 hwindd
            String winds = dataParts[2];  // 风速 -> 映射为水平风速 hwindv

            // OOBS数据映射到ROBS字段名
            hwinddMap.put(height, windd);   // windd -> hwindd
            hwindvMap.put(height, winds);   // winds -> hwindv
            // OOBS没有垂直风速数据，设置为空字符串
            vwindvMap.put(height, "");

            // 质量标识固定为0
            hwinddqcMap.put(height, "0");
            hwindvqcMap.put(height, "0");

            logger.trace("解析OOBS数据行成功 - 高度: {}, 水平风向: {}, 水平风速: {}",
                    height, windd, winds);
            return true;

        } catch (Exception e) {
            logger.warn("解析OOBS数据行失败: {}", line);
            return false;
        }
    }

    /**
     * 设置ROBS fields
     */
    private void setROBSFields(Map<String, Object> fields, Map<String, String> hwinddMap,
                               Map<String, String> hwindvMap, Map<String, String> vwindvMap,
                               Map<String, String> hwinddqcMap, Map<String, String> hwindvqcMap) {
        fields.put("hwindd", mapToJsonString(hwinddMap));
        fields.put("hwindv", mapToJsonString(hwindvMap));
        fields.put("vwindv", mapToJsonString(vwindvMap));
        fields.put("hwinddqc", mapToJsonString(hwinddqcMap));
        fields.put("hwindvqc", mapToJsonString(hwindvqcMap));

        logger.debug("ROBS Fields设置完成，各字段数据量: hwindd={}, hwindv={}, vwindv={}",
                hwinddMap.size(), hwindvMap.size(), vwindvMap.size());
    }

    /**
     * 设置OOBS fields - 现在使用与ROBS相同的字段名
     */
    private void setOBSFields(Map<String, Object> fields, Map<String, String> hwinddMap,
                              Map<String, String> hwindvMap, Map<String, String> vwindvMap,
                              Map<String, String> hwinddqcMap, Map<String, String> hwindvqcMap) {
        // 使用与ROBS完全相同的字段名
        fields.put("hwindd", mapToJsonString(hwinddMap));
        fields.put("hwindv", mapToJsonString(hwindvMap));
        fields.put("vwindv", mapToJsonString(vwindvMap));
        fields.put("hwinddqc", mapToJsonString(hwinddqcMap));
        fields.put("hwindvqc", mapToJsonString(hwindvqcMap));

        logger.debug("OOBS Fields设置完成，各字段数据量: hwindd={}, hwindv={}, vwindv={}",
                hwinddMap.size(), hwindvMap.size(), vwindvMap.size());
    }

    /**
     * 从文件中解析观测时间
     */
    private String parseObservationTimeFromFile(File file, String dataType) {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {

            String line;
            int lineNum = 0;

            while ((line = reader.readLine()) != null) {
                lineNum++;
                line = line.trim();

                if (line.isEmpty()) {
                    continue;
                }

                if (lineNum == 1) {
                    continue;
                }

                if (lineNum == 2) {
                    String[] parts = line.split("\\s+");
                    if (parts.length >= 6) {
                        String obsTime = parts[5];
                        logger.debug("从{}文件 {} 解析到观测时间: {}", dataType, file.getName(), obsTime);
                        return obsTime;
                    }
                }

                if (lineNum >= 2) {
                    break;
                }
            }
        } catch (Exception e) {
            logger.error("解析{}文件 {} 的时间失败: {}", dataType, file.getName(), e.getMessage());
        }

        logger.warn("无法从{}文件 {} 解析观测时间", dataType, file.getName());
        return null;
    }

    // 以下方法保持不变...
    private int getDataCountFromFields(Map<String, Object> fields) {
        if (fields.containsKey("hwindd")) {
            String hwinddJson = (String) fields.get("hwindd");
            return hwinddJson.split(",").length;
        }
        return 0;
    }

    private boolean isValidTimeFormat(String time) {
        boolean isValid = time != null && TIME_PATTERN.matcher(time).matches();
        if (!isValid) {
            logger.error("时间格式验证失败: {}", time);
        }
        return isValid;
    }

    private String mapToJsonString(Map<String, String> map) {
        if (map.isEmpty()) {
            return "{}";
        }

        StringBuilder sb = new StringBuilder("{");
        for (Map.Entry<String, String> entry : map.entrySet()) {
            sb.append(entry.getKey()).append(": \"").append(entry.getValue()).append("\", ");
        }
        if (sb.length() > 1) {
            sb.setLength(sb.length() - 2);
        }
        sb.append("}");
        return sb.toString();
    }

    private boolean isTimeInRange(String obsTime, String startTime, String endTime) {
        if (obsTime == null || startTime == null || endTime == null) {
            logger.warn("时间比较参数为空: obsTime={}, startTime={}, endTime={}", obsTime, startTime, endTime);
            return false;
        }

        boolean inRange = obsTime.compareTo(startTime) >= 0 && obsTime.compareTo(endTime) <= 0;
        logger.debug("时间比较: obsTime={}, startTime={}, endTime={}, inRange={}",
                obsTime, startTime, endTime, inRange);
        return inRange;
    }
}