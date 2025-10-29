// [file name]: OHPMonitorService.java
package com.radar.service;


import com.radar.Image.RadarImageGenerator;
import com.radar.Image.RadarImageGenerator2;
import com.radar.Image.RadarImageGenerator3;
import com.radar.parser.OHPFileParser;
import com.radar.parser.RFileParser;
import com.radar.parser.SRMFileParser;
import com.radar.parser.VFileParser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.File;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class MonitorService {

    @Value("${ohp.file.directory}")
    private String ohpBaseDirectory;

    @Value("${ohp.monitor.enabled:true}")
    private boolean monitorEnabled;

    // 支持的文件夹类型 - Java 8兼容写法
    private static final Set<String> SUPPORTED_DIRECTORIES;

    // 文件夹类型与处理程序的映射 - Java 8兼容写法
    private static final Map<String, String> DIRECTORY_HANDLER_MAP;

    // 静态初始化块
    static {
        // 初始化支持的文件夹类型
        Set<String> supportedDirs = new HashSet<>();
        supportedDirs.add("OHP");
        supportedDirs.add("SRM");
        supportedDirs.add("THP");
        supportedDirs.add("V");
        supportedDirs.add("R");
        SUPPORTED_DIRECTORIES = Collections.unmodifiableSet(supportedDirs);

        // 初始化文件夹类型与处理程序的映射
        Map<String, String> handlerMap = new HashMap<>();
        handlerMap.put("OHP", "generateRadarImages");
        handlerMap.put("SRM", "generateRadarImages");
        handlerMap.put("THP", "generateRadarImages");
        handlerMap.put("V", "generateRadarImages1");
        handlerMap.put("R", "generateRadarImages2");
        DIRECTORY_HANDLER_MAP = Collections.unmodifiableMap(handlerMap);
    }

    // 记录已处理的文件，避免重复处理 - Java 8兼容写法
    private final Set<String> processedFiles;

    // 日期格式化器
    private static final DateTimeFormatter FOLDER_DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd");

    // 在构造函数中初始化
    public MonitorService() {
        this.processedFiles = ConcurrentHashMap.newKeySet();
    }

    /**
     * 定时扫描文件系统
     */
    @Scheduled(fixedDelayString = "${ohp.monitor.interval:5000}")
    public void scheduledFileScan() {
        if (!monitorEnabled) {
            return;
        }

        try {
            System.out.println("开始定时扫描雷达文件... " + LocalDateTime.now());
            scanForNewFiles();
        } catch (Exception e) {
            System.err.println("定时扫描雷达文件失败: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * 扫描新的文件
     */
    private void scanForNewFiles() {
        File baseDir = new File(ohpBaseDirectory);
        if (!baseDir.exists()) {
            System.err.println("基础目录不存在: " + ohpBaseDirectory);
            return;
        }

        // 查找所有支持的文件（应用日期过滤和文件选择逻辑）
        List<File> radarFiles = findFilesInSupportedDirectories(baseDir);
        System.out.printf("扫描到 %d 个雷达文件%n", radarFiles.size());

        for (File file : radarFiles) {
            String fileKey = file.getAbsolutePath();

            // 检查是否已处理
            if (!processedFiles.contains(fileKey)) {
                // 检查文件是否完整（最近1分钟内未修改）
                if (isFileComplete(file)) {
                    processRadarFile(file);
                    processedFiles.add(fileKey);
                } else {
                    System.out.println("文件尚未完整，跳过: " + file.getName());
                }
            } else {
                System.out.println("文件已处理，跳过: " + file.getName());
            }
        }

        // 清理已不存在的文件记录
        processedFiles.removeIf(filePath -> !new File(filePath).exists());
    }

    /**
     * 递归查找所有支持文件夹中的文件（包括子目录），应用日期过滤和文件选择逻辑
     * 修改：只扫描当天日期文件夹
     */
    private List<File> findFilesInSupportedDirectories(File directory) {
        List<File> radarFiles = new ArrayList<>();

        File[] files = directory.listFiles();
        if (files == null) {
            return radarFiles;
        }

        for (File file : files) {
            if (file.isDirectory()) {
                // 检查文件夹日期是否为当天
                if (isFolderToday(file)) {
                    // 如果是支持的文件夹类型，递归扫描其中的所有.bin文件（包括子目录）
                    if (isSupportedDirectory(file)) {
                        String dirType = file.getName().toUpperCase();
                        List<File> binFiles = findAllBinFilesRecursive(file);
                        System.out.printf("在%s文件夹 %s 中找到 %d 个.bin文件%n",
                                dirType, file.getAbsolutePath(), binFiles.size());

                        // 对每个最小范围文件夹的文件应用文件选择逻辑
                        List<File> selectedFiles = selectFilesByTimeAndVersionInMinimalFolder(file, binFiles);
                        radarFiles.addAll(selectedFiles);
                    } else {
                        // 否则递归搜索子目录（只搜索符合当天日期条件的子目录）
                        radarFiles.addAll(findFilesInSupportedDirectories(file));
                    }
                } else {
                    System.out.printf("跳过非当天文件夹: %s%n", file.getAbsolutePath());
                }
            }
        }

        return radarFiles;
    }

    /**
     * 检查文件夹日期是否为当天
     * 例如：今天是2025/10/20，则只扫描20251020
     */
    private boolean isFolderToday(File folder) {
        try {
            String folderName = folder.getName();
            // 检查是否是8位数字的日期格式
            if (folderName.matches("\\d{8}")) {
                // 解析文件夹日期
                LocalDate folderDate = LocalDate.parse(folderName, FOLDER_DATE_FORMATTER);

                // 获取系统当前日期
                LocalDate currentDate = LocalDate.now();

                // 检查文件夹日期是否为当天
                boolean isToday = folderDate.equals(currentDate);

                if (!isToday) {
                    System.out.printf("跳过非当天文件夹: %s (系统时间: %s)%n",
                            folderName, currentDate.format(FOLDER_DATE_FORMATTER));
                } else {
                    System.out.printf("处理当天文件夹: %s (日期匹配)%n", folderName);
                }

                return isToday;
            }
            // 如果文件夹名称不是日期格式，继续搜索其子目录
            return true;
        } catch (Exception e) {
            // 如果解析失败，继续搜索该文件夹
            System.out.printf("文件夹日期解析失败: %s, 错误: %s，继续搜索该文件夹%n",
                    folder.getName(), e.getMessage());
            return true;
        }
    }
    /**
     * 在最小范围文件夹内按时间戳和版本选择文件
     */
    private List<File> selectFilesByTimeAndVersionInMinimalFolder(File minimalFolder, List<File> binFiles) {
        if (binFiles.isEmpty()) {
            return binFiles;
        }

//        // 调试信息：打印所有找到的文件
//        System.out.printf("在文件夹 %s 中找到以下.bin文件:%n", minimalFolder.getName());
//        for (File file : binFiles) {
//            FileNameInfo fileInfo = parseFileName(file.getName());
//            System.out.printf("  - %s (解析结果: %s)%n",
//                    file.getName(), fileInfo != null ? "成功" : "失败");
//            if (fileInfo != null) {
//                System.out.printf("    时间戳: %s, 版本: %s%n", fileInfo.timestamp, fileInfo.version);
//            }
//        }

        // 按时间戳分组
        Map<String, List<File>> timeGroupedFiles = new HashMap<>();

        for (File file : binFiles) {
            FileNameInfo fileInfo = parseFileName(file.getName());
            if (fileInfo != null) {
                String timeKey = fileInfo.timestamp;
                timeGroupedFiles.computeIfAbsent(timeKey, k -> new ArrayList<>()).add(file);
            } else {
                // 关键修复：即使文件名解析失败，也处理这个文件
                System.out.printf("警告: 文件 %s 名称解析失败，但仍会处理%n", file.getName());
                // 使用文件名作为时间戳，确保文件不被过滤
                String fallbackKey = "unknown_" + file.getName();
                timeGroupedFiles.computeIfAbsent(fallbackKey, k -> new ArrayList<>()).add(file);
            }
        }

        // 对每个时间组的文件应用选择逻辑
        List<File> selectedFiles = new ArrayList<>();
        for (Map.Entry<String, List<File>> entry : timeGroupedFiles.entrySet()) {
            String timeKey = entry.getKey();
            List<File> timeGroup = entry.getValue();

            // 在最小范围文件夹内选择文件
            File selectedFile = selectFileInMinimalFolder(timeGroup);
            if (selectedFile != null) {
                selectedFiles.add(selectedFile);
                System.out.printf("文件夹 %s 时间 %s: 选择文件 %s (从 %d 个文件中)%n",
                        minimalFolder.getName(), timeKey, selectedFile.getName(), timeGroup.size());
            } else {
                System.out.printf("文件夹 %s 时间 %s: 没有找到合适的文件，跳过%n",
                        minimalFolder.getName(), timeKey);
            }
        }

        System.out.printf("在文件夹 %s 中从 %d 个文件中筛选出 %d 个文件%n",
                minimalFolder.getName(), binFiles.size(), selectedFiles.size());
        return selectedFiles;
    }

    /**
     * 在最小范围文件夹内选择文件：
     * 1. 优先选择版本5的文件
     * 2. 如果没有版本5，选择该时间段最后一个出现的文件
     * 3. 如果文件名解析失败，也处理这些文件
     */
    private File selectFileInMinimalFolder(List<File> timeGroup) {
        if (timeGroup.isEmpty()) {
            return null;
        }

        // 关键修复：如果只有一个文件，直接返回（无论是否解析成功）
        if (timeGroup.size() == 1) {
            return timeGroup.get(0);
        }

        // 第一步：查找版本号为5的文件
        List<File> version5Files = new ArrayList<>();
        List<File> otherFiles = new ArrayList<>();
        List<File> unknownFiles = new ArrayList<>(); // 解析失败的文件

        for (File file : timeGroup) {
            FileNameInfo fileInfo = parseFileName(file.getName());
            if (fileInfo == null) {
                unknownFiles.add(file);
            } else if ("5".equals(fileInfo.version)) {
                version5Files.add(file);
            } else {
                otherFiles.add(file);
            }
        }

        // 优先返回版本5的文件
        if (!version5Files.isEmpty()) {
            return version5Files.get(0);
        }

        // 第二步：如果没有版本5，但有其他已知版本的文件，选择最后一个
        if (!otherFiles.isEmpty()) {
            otherFiles.sort((f1, f2) -> Long.compare(f1.lastModified(), f2.lastModified()));
            return otherFiles.get(otherFiles.size() - 1);
        }

        // 第三步：如果只有解析失败的文件，选择最后一个
        if (!unknownFiles.isEmpty()) {
            unknownFiles.sort((f1, f2) -> Long.compare(f1.lastModified(), f2.lastModified()));
            return unknownFiles.get(unknownFiles.size() - 1);
        }

        return null;
    }

    /**
     * 解析文件名信息 - 通用版本
     * 支持格式：Z_RADR_I_Z9475_20251016000047_P_DOR_CB_R_150_200_5_FMT.bin
     * 通过下划线分割提取日期和版本信息
     */
    private FileNameInfo parseFileName(String fileName) {
        try {
            // 使用下划线分割文件名
            String[] parts = fileName.split("_");

//            System.out.printf("文件名分割结果: %s -> %s%n", fileName, Arrays.toString(parts));

            if (parts.length < 10) {
                System.out.printf("文件名分割后部分不足: %s (只有 %d 部分)%n", fileName, parts.length);
                return null;
            }

            String timestamp = null;
            String version = null;

            // 查找时间戳（14位数字，通常是第4部分）
            for (int i = 0; i < parts.length; i++) {
                if (parts[i].matches("\\d{14}")) {
                    timestamp = parts[i];
 //                   System.out.printf("找到时间戳: %s (位置: %d)%n", timestamp, i);
                    break;
                }
            }

            // 如果没找到14位时间戳，尝试组合8位日期和6位时间
            if (timestamp == null) {
                for (int i = 0; i < parts.length - 1; i++) {
                    if (parts[i].matches("\\d{8}") && parts[i + 1].matches("\\d{6}")) {
                        timestamp = parts[i] + parts[i + 1];
//                        System.out.printf("组合时间戳: %s (位置: %d,%d)%n", timestamp, i, i + 1);
                        break;
                    }
                }
            }

            // 查找版本号 - 关键修复：版本号在倒数第二个位置（FMT之前）
            for (int i = 0; i < parts.length; i++) {
                // 检查是否是FMT部分
                if ("FMT".equals(parts[i]) && i > 0) {
                    // FMT的前一个部分应该是版本号
                    String potentialVersion = parts[i - 1];
                    if (potentialVersion.matches("\\d+")) {
                        version = potentialVersion;
 //                       System.out.printf("找到版本号: %s (位置: %d, 在FMT之前)%n", version, i - 1);
                        break;
                    }
                }
            }

            // 备选方案：从文件末尾向前查找版本号
            if (version == null) {
                for (int i = parts.length - 1; i >= 0; i--) {
                    if (parts[i].matches("\\d+")) {
                        // 检查这个数字是否在合理范围内（通常是1-99）
                        int verNum = Integer.parseInt(parts[i]);
                        if (verNum >= 1 && verNum <= 99) {
                            version = parts[i];
//                            System.out.printf("备选找到版本号: %s (位置: %d)%n", version, i);
                            break;
                        }
                    }
                }
            }

            if (timestamp != null && version != null) {
//                System.out.printf("文件名解析成功: %s -> 时间戳: %s, 版本: %s%n", fileName, timestamp, version);
                return new FileNameInfo(fileName, timestamp, version);
            } else {
                System.out.printf("文件名解析不完整: %s -> 时间戳: %s, 版本: %s%n",
                        fileName, timestamp, version);

                // 即使解析不完整，如果至少有时间戳也返回部分信息
                if (timestamp != null) {
                    System.out.printf("使用默认版本号: 1 (时间戳: %s)%n", timestamp);
                    return new FileNameInfo(fileName, timestamp, "1");
                }
                return null;
            }

        } catch (Exception e) {
            System.out.printf("文件名解析异常: %s, 错误: %s%n", fileName, e.getMessage());
            return null;
        }
    }

    /**
     * 递归查找目录及其所有子目录中的.bin文件
     */
    private List<File> findAllBinFilesRecursive(File directory) {
        List<File> binFiles = new ArrayList<>();

        File[] files = directory.listFiles();
        if (files == null) {
            return binFiles;
        }

        for (File file : files) {
            if (file.isDirectory()) {
                // 递归搜索子目录
                binFiles.addAll(findAllBinFilesRecursive(file));
            } else if (file.isFile() && isBinFile(file)) {
                binFiles.add(file);
            }
        }

        return binFiles;
    }

    /**
     * 判断是否为支持的文件夹
     */
    private boolean isSupportedDirectory(File directory) {
        String dirName = directory.getName().toUpperCase();
        return SUPPORTED_DIRECTORIES.contains(dirName);
    }

    /**
     * 判断是否为.bin文件
     */
    private boolean isBinFile(File file) {
        return file.getName().toLowerCase().endsWith(".bin");
    }

    /**
     * 获取文件所在的文件夹类型
     */
    private String getFileDirectoryType(File file) {
        // 向上查找直到找到支持的文件夹类型
        File currentDir = file.getParentFile();
        while (currentDir != null) {
            String dirName = currentDir.getName().toUpperCase();
            if (SUPPORTED_DIRECTORIES.contains(dirName)) {
                return dirName;
            }
            currentDir = currentDir.getParentFile();
        }
        return "UNKNOWN";
    }

    /**
     * 检查文件是否完整
     */
    private boolean isFileComplete(File file) {
        long lastModified = file.lastModified();
        long currentTime = System.currentTimeMillis();
        // 文件在1分钟内没有被修改，认为文件已完整
        return (currentTime - lastModified) > 60000;
    }

    /**
     * 处理雷达文件
     */
    private void processRadarFile(File radarFile) {
        String dirType = getFileDirectoryType(radarFile);
        String handler = DIRECTORY_HANDLER_MAP.get(dirType);

        if (handler == null) {
            System.err.printf("未知的文件夹类型: %s, 文件: %s%n", dirType, radarFile.getAbsolutePath());
            return;
        }

        System.out.printf("开始处理%s文件: %s, 使用处理器: %s%n",
                dirType, radarFile.getAbsolutePath(), handler);

        try {
            // 1. 根据文件夹类型选择对应的解析器
            String jsonData = parseFileByType(radarFile, dirType);

            if (jsonData == null || jsonData.trim().isEmpty()) {
                System.err.printf("%s文件解析失败: %s%n", dirType, radarFile.getName());
                return;
            }

            System.out.printf("%s文件解析成功%n", dirType);

            // 2. 根据文件夹类型调用不同的图像生成程序
            String binFileDirectory = radarFile.getParent();
            List<String> imagePaths = generateImagesByType(jsonData, binFileDirectory, handler);

            if (imagePaths == null || imagePaths.isEmpty()) {
                System.err.printf("%s图像生成失败: %s%n", dirType, radarFile.getName());
            } else {
                System.out.printf("成功生成 %d 张%s图像: %s%n", imagePaths.size(), dirType, imagePaths);
            }

        } catch (Exception e) {
            System.err.printf("处理%s文件时发生错误: %s, 错误: %s%n",
                    dirType, radarFile.getName(), e.getMessage());
            e.printStackTrace();
        }
    }

    private String parseFileByType(File file, String dirType) {
        switch (dirType) {
            case "OHP":
                return OHPFileParser.readFileJiangShui(file.getAbsolutePath());
            case "THP":
                return org.ohpthpsrm3.Parser.THPFileParser.readFileJiangShui(file.getAbsolutePath());
            case "SRM":
                return SRMFileParser.readFileSRM(file.getAbsolutePath());
            case "R":
                return RFileParser.readFileSRM(file.getAbsolutePath());
            case "V":
                return VFileParser.readFileSRM(file.getAbsolutePath());
            default:
                throw new IllegalArgumentException("不支持的文件夹类型: " + dirType);
        }
    }

    /**
     * 根据类型调用不同的图像生成程序
     */
    private List<String> generateImagesByType(String jsonData, String binFileDirectory, String handlerType) {
        switch (handlerType) {
            case "generateRadarImages":
                return RadarImageGenerator.generateRadarImages(jsonData, binFileDirectory);
            case "generateRadarImages1":
                return RadarImageGenerator2.generateRadarImages(jsonData, binFileDirectory);
            case "generateRadarImages2":
                return RadarImageGenerator3.generateRadarImages(jsonData, binFileDirectory);
            default:
                System.err.println("未知的处理器类型: " + handlerType);
                return Collections.emptyList();
        }
    }

    /**
     * 获取已处理的文件数量
     */
    public int getProcessedFileCount() {
        return processedFiles.size();
    }

    /**
     * 获取支持的文件夹类型信息
     */
    public Map<String, String> getSupportedDirectoriesInfo() {
        return new HashMap<>(DIRECTORY_HANDLER_MAP);
    }

    /**
     * 文件名信息内部类
     */
    private static class FileNameInfo {
        String fileName;
        String timestamp; // 完整时间戳，如20251016000047
        String version;   // 版本号，如5

        FileNameInfo(String fileName, String timestamp, String version) {
            this.fileName = fileName;
            this.timestamp = timestamp;
            this.version = version;
        }
    }
}