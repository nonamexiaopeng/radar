package com.radar.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.radar.entity.VWPDataItem;
import com.radar.parser.RadarDataParser;
import com.radar.entity.VWPDataPoint;
import com.radar.config.RadarConfig;
import com.radar.response.VWPResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.FileInputStream;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class VWPService {

    @Autowired
    private RadarConfig radarConfig;

    // 从配置文件读取存储路径
    @Value("${file.storage.vwp-path:C:/zhwy/json/vwp}")
    private String vwpStoragePath;

    private static final Pattern FILENAME_PATTERN =
            Pattern.compile("Z_RADR_I_(.+?)_(\\d{14})_.*\\.bin");


    private List<File> findMatchingFiles(File baseDir, String startTime, String endTime, String stationId) {
        List<File> matchingFiles = new ArrayList<>();

        try {
            // 如果没有指定时间，使用默认逻辑查找所有文件
            if (startTime == null && endTime == null) {
                return findAllFiles(baseDir, stationId);
            }

            // 解析时间范围
            List<String> dateDirectories = getDateDirectoriesFromRange(startTime, endTime);

            // 遍历所有日期目录查找文件
            for (String dateDir : dateDirectories) {
                // 构建完整的目录路径：基础路径 + 年 + 年月 + 年月日 + VWP + 站号
                String fullDirectoryPath = buildDirectoryPath(baseDir, dateDir, stationId);
                File targetDirectory = new File(fullDirectoryPath);

                System.out.println("查找目录: " + fullDirectoryPath);

                if (!targetDirectory.exists() || !targetDirectory.isDirectory()) {
                    System.err.println("目标目录不存在: " + fullDirectoryPath);
                    continue;
                }

                // 在目标目录下查找所有bin文件
                File[] files = targetDirectory.listFiles((dir, name) -> {
                    if (!name.endsWith(".bin")) {
                        return false;
                    }

                    Matcher matcher = FILENAME_PATTERN.matcher(name);
                    if (matcher.matches()) {
                        String fileStationId = matcher.group(1);

                        // 只检查站号匹配
                        if (stationId != null && !stationId.isEmpty() && !stationId.equals(fileStationId)) {
                            return false;
                        }
                        System.out.println("找到文件: " + name);
                        return true;
                    }
                    return false;
                });

                if (files != null) {
                    matchingFiles.addAll(Arrays.asList(files));
                }
            }

        } catch (Exception e) {
            System.err.println("查找文件时出错: " + e.getMessage());
            e.printStackTrace();
        }

        return matchingFiles;
    }
    /**
     * 根据开始时间和结束时间生成日期目录列表（确保包含边界）
     */
    private List<String> getDateDirectoriesFromRange(String startTime, String endTime) {
        List<String> dateDirectories = new ArrayList<>();

        try {
            // 格式化前端传入的时间
            String startDate = formatTimeToDate(startTime);
            String endDate = formatTimeToDate(endTime);

            System.out.println("解析时间范围 - 开始日期: " + startDate + ", 结束日期: " + endDate);

            // 解析日期范围
            SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMdd");
            Date start = sdf.parse(startDate);
            Date end = sdf.parse(endDate);

            // 遍历日期范围内的每一天（包含开始和结束日期）
            Calendar calendar = Calendar.getInstance();
            calendar.setTime(start);

            // 添加开始日期
            dateDirectories.add(startDate);
            System.out.println("添加开始日期目录: " + startDate);

            // 如果开始日期和结束日期不同，添加中间的所有日期
            if (!startDate.equals(endDate)) {
                calendar.add(Calendar.DAY_OF_MONTH, 1); // 移动到下一天

                while (calendar.getTime().before(end) ||
                        sdf.format(calendar.getTime()).equals(endDate)) {
                    String currentDate = sdf.format(calendar.getTime());
                    dateDirectories.add(currentDate);
                    System.out.println("添加中间日期目录: " + currentDate);
                    calendar.add(Calendar.DAY_OF_MONTH, 1);
                }

                // 确保包含结束日期
                if (!dateDirectories.contains(endDate)) {
                    dateDirectories.add(endDate);
                    System.out.println("添加结束日期目录: " + endDate);
                }
            }

            System.out.println("最终日期目录列表: " + dateDirectories);
            System.out.println("日期范围: " + startDate + " 到 " + endDate + ", 共 " + dateDirectories.size() + " 天");

        } catch (Exception e) {
            System.err.println("解析日期范围时出错: " + e.getMessage());
            e.printStackTrace();
            // 如果解析失败，使用开始时间和结束时间作为目录
            if (startTime != null) {
                dateDirectories.add(formatTimeToDate(startTime));
            }
            if (endTime != null && !endTime.equals(startTime)) {
                dateDirectories.add(formatTimeToDate(endTime));
            }
        }

        return dateDirectories;
    }

    /**
     * 将时间字符串格式化为日期目录格式 (yyyyMMdd)
     */
    private String formatTimeToDate(String timeStr) {
        if (timeStr == null) return "";

        try {
            // 移除所有非数字字符
            String cleanTime = timeStr.replaceAll("[^0-9]", "");

            // 取前8位作为日期
            if (cleanTime.length() >= 8) {
                return cleanTime.substring(0, 8);
            } else {
                // 如果长度不够，补全到8位
                return String.format("%-8s", cleanTime).replace(' ', '0');
            }
        } catch (Exception e) {
            System.err.println("格式化日期时出错: " + timeStr);
            return timeStr;
        }
    }

    /**
     * 构建完整的目录路径
     */
    private String buildDirectoryPath(File baseDir, String dateStr, String stationId) {
        try {
            // 从日期字符串解析年、年月、年月日
            String year = dateStr.substring(0, 4);
            String yearMonth = dateStr.substring(0, 6);
            String yearMonthDay = dateStr;

            // 构建目录路径: 基础路径 + 年 + 年月 + 年月日 + VWP + 站号
            return baseDir.getAbsolutePath() + "\\" +
                    year + "\\" +
//                    yearMonth + "\\" +
                    yearMonthDay  + "\\" +
                    (stationId != null ? stationId : getDefaultStationId())
                    + "\\VWP";

        } catch (Exception e) {
            System.err.println("构建目录路径时出错: " + dateStr);
            return baseDir.getAbsolutePath();
        }
    }

    /**
     * 获取默认站号（可以从配置读取）
     */
    private String getDefaultStationId() {
        // 这里可以从配置读取，暂时硬编码
        return "Z9475";
    }
    /**
     * 查找所有文件（当没有时间参数时）
     */
    private List<File> findAllFiles(File baseDir, String stationId) {
        List<File> allFiles = new ArrayList<>();
        findAllFilesRecursive(baseDir, stationId, allFiles);
        return allFiles;
    }

    private void findAllFilesRecursive(File dir, String stationId, List<File> fileList) {
        if (!dir.exists() || !dir.isDirectory()) {
            return;
        }

        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }

        for (File file : files) {
            if (file.isDirectory()) {
                // 递归搜索所有子目录
                findAllFilesRecursive(file, stationId, fileList);
            } else if (file.isFile() && file.getName().endsWith(".bin")) {
                String fileName = file.getName();

                // 添加VWP类型检查 - 只处理包含_VW的文件
                if (!fileName.contains("_VWP")) {
                    continue; // 跳过非VWP文件
                }

                Matcher matcher = FILENAME_PATTERN.matcher(file.getName());
                if (matcher.matches()) {
                    String fileStationId = matcher.group(1);
                    // 检查站号匹配
                    if (stationId == null || stationId.isEmpty() || stationId.equals(fileStationId)) {
                        fileList.add(file);
                    }
                }
            }
        }
    }
    /**
     * 解析雷达数据 - 返回文件路径
     */
    public VWPResponse parseRadarData(String startTime, String endTime,
                                      Integer minHeight, Integer maxHeight,
                                      String stationId) {
        try {
            File dataDir = new File(radarConfig.getDataDirectory());
            if (!dataDir.exists() || !dataDir.isDirectory()) {
                return VWPResponse.error("数据目录不存在: " + radarConfig.getDataDirectory());
            }

            // 查找匹配的文件
            List<File> files = findMatchingFiles(dataDir, startTime, endTime, stationId);

            if (files == null || files.isEmpty()) {
                return VWPResponse.error("未找到匹配的雷达数据文件");
            }

            // 处理所有文件的数据
            List<VWPDataItem> allData = new ArrayList<>();
            Set<String> processedStations = new HashSet<>();

            for (File file : files) {
                List<VWPDataItem> fileData = processFileData(file, startTime, endTime, minHeight, maxHeight);
                if (fileData != null && !fileData.isEmpty()) {
                    allData.addAll(fileData);

                    // 提取站号信息
                    Matcher matcher = FILENAME_PATTERN.matcher(file.getName());
                    if (matcher.find()) {
                        processedStations.add(matcher.group(1));
                    }
                }
            }

            if (allData.isEmpty()) {
                return VWPResponse.error("未找到符合条件的数据");
            }

            // 保存为JSON文件并返回文件路径
            return saveDataAsJsonFile(allData, stationId, startTime, endTime);

        } catch (Exception e) {
            e.printStackTrace();
            return VWPResponse.error("处理失败: " + e.getMessage());
        }
    }

    /**
     * 将数据保存为JSON文件并返回文件路径
     */
    private VWPResponse saveDataAsJsonFile(List<VWPDataItem> data, String stationId,
                                           String startTime, String endTime) throws Exception {
        // 创建存储目录
        File directory = new File(vwpStoragePath);
        if (!directory.exists()) {
            boolean created = directory.mkdirs();
            System.out.println("创建VWP目录: " + vwpStoragePath + " -> " + created);
        }

        // 生成文件名
        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
        String fileName = String.format("vwp_%s_%s_%s_%s.json",
                stationId != null ? stationId : "all",
                startTime != null ? startTime.replaceAll("[^0-9]", "") : "all",
                endTime != null ? endTime.replaceAll("[^0-9]", "") : "all",
                timestamp);

        File jsonFile = new File(directory, fileName);

        // 转换为Map列表以便序列化
        List<Map<String, Object>> dataList = new ArrayList<>();
        for (VWPDataItem item : data) {
            Map<String, Object> map = new HashMap<>();
            map.put("stationId", item.getStationId());
            map.put("dDatetime", item.getDDatetime());
            map.put("height", item.getHeight());
            map.put("wd", item.getWd());
            map.put("wv", item.getWv());
            dataList.add(map);
        }

        // 使用Jackson写入JSON数据
        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.writerWithDefaultPrettyPrinter().writeValue(jsonFile, dataList);

        System.out.println("VWP JSON文件保存到: " + jsonFile.getAbsolutePath());
        System.out.println("文件大小: " + jsonFile.length() + " bytes");
        System.out.println("数据记录数: " + data.size());

        // 返回Web访问路径（相对路径）
        String webPath = "download/vwp/" + fileName;

        return VWPResponse.fileSuccess(webPath);
    }
    /**
     * 处理文件数据 - 返回具体对象列表
     */
    private List<VWPDataItem> processFileData(File file, String startTime, String endTime,
                                              Integer minHeight, Integer maxHeight) {
        try {
            // 从文件名提取站号信息
            Matcher matcher = FILENAME_PATTERN.matcher(file.getName());
            if (!matcher.find()) {
                return null;
            }

            String stationId = matcher.group(1);

            // 读取文件数据
            byte[] fileData = new byte[(int) file.length()];
            try (FileInputStream fis = new FileInputStream(file)) {
                fis.read(fileData);
            }

            // 解析数据
            RadarDataParser parser = new RadarDataParser(fileData);
            List<VWPDataPoint> allDataPoints = parser.parseVWPProduct();

            // 转换为具体对象
            List<VWPDataItem> resultData = new ArrayList<>();

            for (VWPDataPoint point : allDataPoints) {
                // 获取体扫时间字符串
                String volumeTimeStr = formatDateTime(point.getVolumeStartTime());

                // 检查体扫时间范围
                if (startTime != null && endTime != null) {
                    if (!isTimeInRange(volumeTimeStr, startTime, endTime)) {
                        continue;
                    }
                }

                // 检查高度范围
                if (minHeight != null && point.getHeight() < minHeight) {
                    continue;
                }
                if (maxHeight != null && point.getHeight() > maxHeight) {
                    continue;
                }

                // 构建数据项对象
                VWPDataItem dataItem = new VWPDataItem();
                dataItem.setStationId(stationId);
                dataItem.setDDatetime(volumeTimeStr);
                dataItem.setHeight(point.getHeight());
                dataItem.setWd(point.getWindDirection());
                dataItem.setWv(point.getWindSpeed());

                resultData.add(dataItem);
            }

            return resultData;

        } catch (Exception e) {
            System.err.println("处理文件 " + file.getName() + " 时出错: " + e.getMessage());
            e.printStackTrace();
            return null;
        }
    }

    /**
     * 创建错误响应
     */
    private VWPResponse createErrorResponse(String message) {
        VWPResponse response = new VWPResponse();
        response.setCode(500);
        response.setMsg(message);
        response.setData(new ArrayList<>());
        response.setStats(new HashMap<>());
        return response;
    }

    /**
     * 判断体扫时间是否在指定时间范围内
     */
    private boolean isTimeInRange(String volumeTime, String startTime, String endTime) {
        try {
            // 将时间统一格式化为可比较的格式
            String volumeFormatted = formatTimeForComparison(volumeTime);
            String startFormatted = formatTimeForComparison(startTime);
            String endFormatted = formatTimeForComparison(endTime);

            // 字符串比较（按字典序）
            return volumeFormatted.compareTo(startFormatted) >= 0 &&
                    volumeFormatted.compareTo(endFormatted) <= 0;
        } catch (Exception e) {
            System.err.println("时间比较出错: " + e.getMessage());
            return false;
        }
    }

    /**
     * 将时间统一为 yyyyMMddHHmmss 格式用于比较
     */
    private String formatTimeForComparison(String timeStr) {
        if (timeStr == null) return "";

        try {
            // 移除所有非数字字符（处理 "2025-10-16 09:31" 格式）
            String cleanTime = timeStr.replaceAll("[^0-9]", "");

            // 补全到14位
            if (cleanTime.length() < 14) {
                return String.format("%-14s", cleanTime).replace(' ', '0');
            }
            return cleanTime.substring(0, 14);
        } catch (Exception e) {
            System.err.println("格式化时间出错: " + timeStr);
            return timeStr;
        }
    }
    private String formatDateTime(int timestamp) {
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMddHHmmss");
            return sdf.format(new Date(timestamp * 1000L));
        } catch (Exception e) {
            return String.valueOf(timestamp);
        }
    }
}