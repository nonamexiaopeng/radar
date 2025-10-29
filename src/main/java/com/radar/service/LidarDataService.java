package com.radar.service;

import com.radar.parser.AerosolLidarL1Parser;
import com.radar.util.LidarDataProcessor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class LidarDataService {

    @Value("${radar.data-directory}")
    private String binaryRootPath;

    @Value("${lidar.binary.root-path}")
    private String outputDirectory;

    /**
     * 激光雷达数据处理 - 直接写入文件并返回文件路径
     */
    public String processLidarData(String stationId, String startTime, String endTime) {
        try {
            // 步骤1: 查找范围内的激光雷达文件
            List<File> lidarFiles = findLidarFiles(stationId, startTime, endTime);

            if (lidarFiles.isEmpty()) {
                System.out.println("在指定时间范围内未找到激光雷达数据文件");
                return null;
            }

            System.out.println("找到 " + lidarFiles.size() + " 个雷达数据文件，开始并行处理");

            // 步骤2: 使用并行流处理文件，过滤成功的结果
            List<String> processedJsonDataList = lidarFiles.parallelStream()
                    .map(this::processFileToJson)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());

            if (processedJsonDataList.isEmpty()) {
                System.out.println("没有成功处理的数据文件");
                return null;
            }

            // 步骤3: 写入JSON文件并返回文件路径
            return writeJsonToFile(processedJsonDataList, stationId, startTime, endTime);

        } catch (Exception e) {
            System.err.println("数据处理失败: " + e.getMessage());
            return null;
        }
    }

    /**
     * 处理单个文件，返回JSON字符串，失败返回null
     */
    private String processFileToJson(File lidarFile) {
        try {
            // 第一步：调用二进制解析程序获取原始JSON
            String originalJson = AerosolLidarL1Parser.parseL1FileToJson(lidarFile.getAbsolutePath());

            // 第二步：将原始JSON传给LidarDataProcessor进行处理
            String processedJson = LidarDataProcessor.processLidarData(originalJson);

            return processedJson;

        } catch (Exception e) {
            System.err.println("处理文件失败: " + lidarFile.getName() + ", 错误: " + e.getMessage());
            return null;
        }
    }

    /**
     * 将JSON数据写入文件，返回文件路径
     */
    private String writeJsonToFile(List<String> jsonDataList, String stationId, String startTime, String endTime) {
        // 确保输出目录存在
        ensureOutputDirectory();

        // 生成文件名：开始时间_结束时间_站点ID.json
        String filename = String.format("%s_%s_%s.json", startTime, endTime, stationId);
        String filePath = outputDirectory + File.separator + filename;

        try (BufferedWriter writer = new BufferedWriter(new FileWriter(filePath))) {
            writer.write("["); // 开始JSON数组

            for (int i = 0; i < jsonDataList.size(); i++) {
                writer.write(jsonDataList.get(i));
                if (i < jsonDataList.size() - 1) {
                    writer.write(",");
                }
                writer.newLine();
            }

            writer.write("]"); // 结束JSON数组
            System.out.println("数据已写入文件: " + filePath + ", 包含 " + jsonDataList.size() + " 条记录");

            return filePath;

        } catch (IOException e) {
            System.err.println("写入文件失败: " + e.getMessage());
            throw new RuntimeException("文件写入失败", e);
        }
    }

    /**
     * 确保输出目录存在
     */
    private void ensureOutputDirectory() {
        try {
            Path path = Paths.get(outputDirectory);
            if (!Files.exists(path)) {
                Files.createDirectories(path);
                System.out.println("创建输出目录: " + outputDirectory);
            }
        } catch (IOException e) {
            throw new RuntimeException("无法创建输出目录: " + outputDirectory, e);
        }
    }

    /**
     * 查找激光雷达数据文件
     */
    public List<File> findLidarFiles(String stationId, String startTime, String endTime) {
        List<File> allFiles = new ArrayList<>();

        try {
            // 解析时间范围
            SimpleDateFormat inputFormat = new SimpleDateFormat("yyyyMMddHHmmss");
            Date startDate = inputFormat.parse(startTime);
            Date endDate = inputFormat.parse(endTime);

            // 计算日期范围
            Calendar calendar = Calendar.getInstance();
            calendar.setTime(startDate);

            Calendar endCalendar = Calendar.getInstance();
            endCalendar.setTime(endDate);
            endCalendar.add(Calendar.DATE, 1);

            // 遍历日期范围内的每一天
            while (calendar.before(endCalendar)) {
                String currentDateStr = new SimpleDateFormat("yyyyMMdd").format(calendar.getTime());
                String datePath = buildLidarDirectoryPath(stationId, currentDateStr + "000000");
                File directory = new File(datePath);

                if (directory.exists() && directory.isDirectory()) {
                    List<File> dayFiles = findMatchedLidarFilesInDirectory(directory, startDate, endDate);
                    allFiles.addAll(dayFiles);
                }

                calendar.add(Calendar.DATE, 1);
            }

            // 按文件名排序
            allFiles.sort(Comparator.comparing(File::getName));

        } catch (Exception e) {
            throw new RuntimeException("查找文件时发生异常: " + e.getMessage(), e);
        }

        return allFiles;
    }

    /**
     * 构建激光雷达目录路径
     */
    private String buildLidarDirectoryPath(String stationId, String dateTime) {
        try {
            SimpleDateFormat inputFormat = new SimpleDateFormat("yyyyMMddHHmmss");
            Date date = inputFormat.parse(dateTime);

            SimpleDateFormat yearFormat = new SimpleDateFormat("yyyy");
            SimpleDateFormat dateFormat = new SimpleDateFormat("yyyyMMdd");

            String year = yearFormat.format(date);
            String dateStr = dateFormat.format(date);

            return binaryRootPath + File.separator +
                    stationId + File.separator +
                    "L1" + File.separator +
                    year + File.separator +
                    dateStr;

        } catch (Exception e) {
            throw new RuntimeException("日期格式解析错误: " + dateTime, e);
        }
    }

    /**
     * 在激光雷达目录中查找匹配的文件
     */
    private List<File> findMatchedLidarFilesInDirectory(File directory, Date startDate, Date endDate) {
        List<File> matchedFiles = new ArrayList<>();

        try {
            File[] files = directory.listFiles((dir, name) ->
                    name.toLowerCase().endsWith(".bin"));

            if (files != null) {
                for (File file : files) {
                    Date fileTime = extractTimeFromLidarFileName(file.getName());
                    if (fileTime != null) {
                        boolean inRange = !fileTime.before(startDate) && !fileTime.after(endDate);
                        if (inRange) {
                            matchedFiles.add(file);
                        }
                    }
                }
            }

        } catch (Exception e) {
            // 静默处理目录读取异常
        }

        return matchedFiles;
    }

    /**
     * 从激光雷达文件名中提取时间
     */
    private Date extractTimeFromLidarFileName(String fileName) {
        try {
            // 方法1: 使用下划线分割提取时间戳
            String[] parts = fileName.split("_");
            if (parts.length >= 5) {
                String timePart = parts[4];
                if (timePart.length() == 14) {
                    SimpleDateFormat fileFormat = new SimpleDateFormat("yyyyMMddHHmmss");
                    return fileFormat.parse(timePart);
                }
            }

            // 方法2: 正则表达式匹配14位数字时间戳
            String timePattern = "(\\d{14})";
            java.util.regex.Pattern pattern = java.util.regex.Pattern.compile(timePattern);
            java.util.regex.Matcher matcher = pattern.matcher(fileName);

            if (matcher.find()) {
                String timePart = matcher.group(1);
                SimpleDateFormat fileFormat = new SimpleDateFormat("yyyyMMddHHmmss");
                return fileFormat.parse(timePart);
            }

        } catch (Exception e) {
            // 静默处理时间提取异常
        }

        return null;
    }
}