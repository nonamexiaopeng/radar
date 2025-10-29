package com.radar.Image;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

public class RadarImageGenerator3 {

    // 从配置文件读取参数
    private static Properties loadConfig() {
        Properties prop = new Properties();
        try (InputStream input = RadarImageGenerator3.class.getClassLoader().getResourceAsStream("application.properties")) {
            if (input == null) {
                throw new FileNotFoundException("配置文件 application.properties 未找到");
            }
            prop.load(input);
        } catch (IOException e) {
            e.printStackTrace();
            throw new RuntimeException("加载配置文件失败", e);
        }
        return prop;
    }

    /**
     * 调用Python程序生成雷达图像（使用临时文件传递JSON数据）
     * @param jsonData 外部传递的JSON格式数据
     * @param binFileDirectory bin文件所在目录（从接口读取）
     * @return 生成的图片文件路径列表
     */
    public static List<String> generateRadarImages(String jsonData, String binFileDirectory) {
        // 加载配置
        Properties config = loadConfig();
        String pythonScriptPath = config.getProperty("python.script.path2");
        String pythonExecutable = config.getProperty("python.executable");
        String imageRootDirectory = config.getProperty("image.root.directory");
        String chinaGeojsonPath = config.getProperty("geojson.china.path");
        String tongliaoGeojsonPath = config.getProperty("geojson.tongliao.path");

        // 校验配置参数
        if (pythonScriptPath == null || pythonScriptPath.trim().isEmpty()) {
            throw new IllegalArgumentException("配置文件中未设置 python.script.path");
        }
        if (jsonData == null || jsonData.trim().isEmpty()) {
            throw new IllegalArgumentException("JSON数据不能为空");
        }
        if (binFileDirectory == null || binFileDirectory.trim().isEmpty()) {
            throw new IllegalArgumentException("bin文件目录不能为空");
        }

        List<String> generatedFiles = new ArrayList<>();
        Path tempJsonFile = null;

        try {
            // 创建临时JSON文件
            tempJsonFile = createTempJsonFile(jsonData);
            System.out.println("创建临时JSON文件: " + tempJsonFile.toString());

            // 构建输出目录：图片根目录 + bin文件目录结构
            String outputFolder = buildOutputDirectory(imageRootDirectory, binFileDirectory);
            System.out.println("生成的输出目录: " + outputFolder);

            // 构建Python命令
            List<String> command = new ArrayList<>();
            command.add(pythonExecutable);
            command.add(pythonScriptPath);
            command.add("--input");
            command.add(tempJsonFile.toString());
            command.add("--output");
            command.add(outputFolder);

            // 添加GeoJSON文件路径参数
            if (chinaGeojsonPath != null && !chinaGeojsonPath.trim().isEmpty()) {
                command.add("--china-geojson");
                command.add(chinaGeojsonPath);
                System.out.println("使用中国边界GeoJSON文件: " + chinaGeojsonPath);
            }

            if (tongliaoGeojsonPath != null && !tongliaoGeojsonPath.trim().isEmpty()) {
                command.add("--tongliao-geojson");
                command.add(tongliaoGeojsonPath);
                System.out.println("使用通辽边界GeoJSON文件: " + tongliaoGeojsonPath);
            }

            ProcessBuilder processBuilder = new ProcessBuilder(command);
            processBuilder.redirectErrorStream(true);

            Process process = processBuilder.start();

            // 读取Python脚本的输出
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), "GBK"));

            String line;
            while ((line = reader.readLine()) != null) {
                System.out.println("Python输出: " + line);

                // 捕获生成的文件路径
                if (line != null && line.trim().startsWith("GENERATED_FILE:")) {
                    String filePath = line.substring("GENERATED_FILE:".length()).trim();
                    generatedFiles.add(filePath);
                    System.out.println("成功捕获生成的文件: " + filePath);
                }
            }

            int exitCode = process.waitFor();
            if (exitCode != 0) {
                System.err.println("Python程序执行失败，退出码: " + exitCode);
            }

        } catch (IOException | InterruptedException e) {
            e.printStackTrace();
            throw new RuntimeException("调用Python程序失败", e);
        } finally {
            // 清理临时文件
            if (tempJsonFile != null) {
                try {
                    Files.deleteIfExists(tempJsonFile);
                    System.out.println("已删除临时JSON文件: " + tempJsonFile.toString());
                } catch (IOException e) {
                    System.err.println("删除临时文件失败: " + e.getMessage());
                }
            }
        }

        return generatedFiles;
    }

    /**
     * 构建输出目录：图片根目录 + bin文件目录结构
     * @param imageRootDirectory 图片保存根目录
     * @param binFileDirectory bin文件所在目录
     * @return 完整的输出目录路径
     */
    private static String buildOutputDirectory(String imageRootDirectory, String binFileDirectory) {
        if (imageRootDirectory == null || imageRootDirectory.trim().isEmpty()) {
            throw new IllegalArgumentException("配置文件中未设置 image.root.directory");
        }

        // 如果图片根目录不存在，创建它
        File rootDir = new File(imageRootDirectory);
        if (!rootDir.exists()) {
            boolean created = rootDir.mkdirs();
            if (!created) {
                throw new RuntimeException("无法创建图片根目录: " + imageRootDirectory);
            }
        }

        // 从bin文件目录中提取相对路径结构
        String relativePath = extractRelativePathFromBinDirectory(binFileDirectory);

        // 构建完整输出路径
        String outputPath = imageRootDirectory + File.separator + relativePath;

        // 确保输出目录存在
        File outputDir = new File(outputPath);
        if (!outputDir.exists()) {
            boolean created = outputDir.mkdirs();
            if (!created) {
                System.err.println("警告: 无法创建输出目录: " + outputPath + "，使用根目录");
                return imageRootDirectory;
            }
        }

        return outputPath;
    }

    /**
     * 从bin文件目录中提取相对路径结构
     * @param binFileDirectory bin文件完整目录路径
     * @return 相对路径结构
     */
    private static String extractRelativePathFromBinDirectory(String binFileDirectory) {

        // 直接使用bin文件所在目录的最后几级目录
        File binDir = new File(binFileDirectory);
        String absolutePath = binDir.getAbsolutePath();

        // 使用最后4级目录
        return getLastNDirectories(absolutePath, 4);

    }

    /**
     * 获取路径的最后N级目录
     * @param absolutePath 绝对路径
     * @param n 要保留的目录级数
     * @return 最后N级目录路径
     */
    private static String getLastNDirectories(String absolutePath, int n) {
        Path path = Paths.get(absolutePath);
        List<String> directories = new ArrayList<>();

        // 遍历路径组件
        Path current = path;
        for (int i = 0; i < n && current != null; i++) {
            if (current.getFileName() != null) {
                directories.add(0, current.getFileName().toString()); // 添加到开头
            }
            current = current.getParent();
        }

        // 构建相对路径
        if (directories.isEmpty()) {
            return "output";
        }

        return String.join(File.separator, directories);
    }

    /**
     * 创建临时JSON文件
     */
    private static Path createTempJsonFile(String jsonData) throws IOException {
        // 从配置读取临时文件目录
        Properties config = loadConfig();
        String tempDirPath = config.getProperty("temp.file.dir");

        Path tempDir;
        if (tempDirPath != null && !tempDirPath.trim().isEmpty()) {
            // 使用配置的目录
            File customTempDir = new File(tempDirPath);
            if (!customTempDir.exists()) {
                boolean created = customTempDir.mkdirs();
                if (!created) {
                    System.err.println("无法创建临时文件目录: " + tempDirPath + "，使用系统临时目录");
                    tempDir = Paths.get(System.getProperty("java.io.tmpdir"));
                } else {
                    tempDir = customTempDir.toPath();
                }
            } else {
                tempDir = customTempDir.toPath();
            }
        } else {
            // 使用系统默认临时目录
            tempDir = Paths.get(System.getProperty("java.io.tmpdir"));
        }

        // 创建临时文件
        Path tempFile = Files.createTempFile(tempDir, "radar_data_", ".json");

        // 写入JSON数据
        try (BufferedWriter writer = Files.newBufferedWriter(tempFile)) {
            writer.write(jsonData);
        }

        System.out.println("临时文件创建在: " + tempFile.toAbsolutePath());
        return tempFile;
    }
}