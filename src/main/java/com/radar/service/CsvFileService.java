package com.radar.service;


import com.radar.entity.CarbonMonitorData;
import org.springframework.stereotype.Service;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

@Service
public class CsvFileService {

    /**
     * 读取CSV文件并解析为对象列表
     */
    public List<CarbonMonitorData> readCsvFile(String stationCode, String filePath) {
        List<CarbonMonitorData> result = new ArrayList<>();

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                Files.newInputStream(Paths.get(filePath)), StandardCharsets.UTF_8))) {

            // 读取列头
            String headerLine = reader.readLine();
            if (headerLine == null) {
                return result;
            }

            // 彻底清理BOM和不可见字符
            headerLine = cleanString(headerLine);
            String[] headers = parseCsvLine(headerLine);

            // 清理列头中的特殊字符
            headers = cleanHeaders(headers);

            // 读取数据行
            String dataLine;
            while ((dataLine = reader.readLine()) != null) {
                if (dataLine.trim().isEmpty()) {
                    continue;
                }

                dataLine = cleanString(dataLine);
                String[] values = parseCsvLine(dataLine);
                CarbonMonitorData data = new CarbonMonitorData();
                data.setStationCode(stationCode);

                // 将列名和对应的值放入data map中
                for (int i = 0; i < Math.min(headers.length, values.length); i++) {
                    String header = headers[i];
                    String value = values[i] != null ? cleanString(values[i]) : "";

                    // 只添加非空值
                    if (!value.isEmpty() && !header.isEmpty()) {
                        data.addDataItem(header, value);
                    }
                }

                result.add(data);
            }

        } catch (IOException e) {
            throw new RuntimeException("读取CSV文件失败: " + filePath, e);
        }

        return result;
    }

    /**
     * 彻底清理字符串中的BOM和不可见字符
     */
    private String cleanString(String str) {
        if (str == null) return "";

        // 移除BOM字符
        str = str.replace("\uFEFF", "")
                .replace("\uFFFE", "")
                .replace("\u0000", "");

        // 移除其他控制字符和不可见字符
        str = str.chars()
                .filter(c -> c >= 32 || c == 9) // 保留可打印字符和制表符
                .collect(StringBuilder::new,
                        StringBuilder::appendCodePoint,
                        StringBuilder::append)
                .toString();

        return str.trim();
    }

    /**
     * 清理列头中的特殊字符
     */
    private String[] cleanHeaders(String[] headers) {
        return Arrays.stream(headers)
                .map(this::cleanString)
                .map(header -> {
                    // 进一步清理常见的乱码字符
                    return header.replace("﻿", "") // 零宽度空格
                            .replace("�", "")  // 替换字符
                            .replaceAll("[\\x00-\\x1F\\x7F]", "") // 控制字符
                            .trim();
                })
                .toArray(String[]::new);
    }

    /**
     * 解析CSV行，处理逗号分隔和可能的引号
     */
    private String[] parseCsvLine(String line) {
        List<String> result = new ArrayList<>();
        boolean inQuotes = false;
        StringBuilder field = new StringBuilder();

        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);

            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (c == ',' && !inQuotes) {
                result.add(field.toString());
                field.setLength(0);
            } else {
                field.append(c);
            }
        }

        // 添加最后一个字段
        result.add(field.toString());

        return result.toArray(new String[0]);
    }

    /**
     * 在指定目录下查找CSV文件
     */
    public String findCsvFile(String directoryPath) {
        try {
            Path dir = Paths.get(directoryPath);
            if (!Files.exists(dir) || !Files.isDirectory(dir)) {
                return null;
            }

            // 查找目录下的第一个CSV文件
            Optional<Path> csvFile = Files.list(dir)
                    .filter(path -> path.toString().toLowerCase().endsWith(".csv"))
                    .findFirst();

            return csvFile.map(Path::toString).orElse(null);

        } catch (IOException e) {
            throw new RuntimeException("查找CSV文件失败: " + directoryPath, e);
        }
    }

    /**
     * 调试方法：打印文件编码信息
     */
    public void debugFileEncoding(String filePath) {
        try {
            System.out.println("=== 文件编码调试信息 ===");
            System.out.println("文件路径: " + filePath);

            // 读取文件前几个字节来检测BOM
            byte[] bom = new byte[4];
            try (FileInputStream fis = new FileInputStream(filePath)) {
                int bytesRead = fis.read(bom);
                System.out.println("文件前4字节: " + Arrays.toString(Arrays.copyOf(bom, bytesRead)));

                // 检测BOM类型
                if (bytesRead >= 3 && bom[0] == (byte)0xEF && bom[1] == (byte)0xBB && bom[2] == (byte)0xBF) {
                    System.out.println("检测到UTF-8 BOM");
                } else {
                    System.out.println("未检测到标准BOM");
                }
            }

        } catch (IOException e) {
            System.err.println("调试文件编码失败: " + e.getMessage());
        }
    }

    public String buildFullPath(String basePath, String stationCode, String year, String month) {
        // 构建路径: basePath/stationCode/SMOS_XLS_DM4D/year/month/
        return basePath +
                stationCode + File.separator +
                "SMOS_XLS_DM4D" + File.separator +
                year + File.separator +
                month + File.separator;
    }
}