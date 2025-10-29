package com.radar.service;

import com.radar.entity.STData;
import com.radar.util.JsonFieldCleaner;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class STCsvFileService {

    @Autowired
    private JsonFieldCleaner jsonFieldCleaner;

    /**
     * 读取CSV文件并清理JSON格式
     */
    public List<STData> readCsvFile(String stationCode, String filePath) {
        List<STData> result = new ArrayList<>();

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                Files.newInputStream(Paths.get(filePath)), StandardCharsets.UTF_8))) {

            // 读取列头
            String headerLine = reader.readLine();
            if (headerLine == null) {
                return result;
            }

            String[] headers = headerLine.split(",");
            headers = cleanHeaders(headers);

            System.out.println("检测到 " + headers.length + " 列");

            // 读取数据行
            String dataLine;
            int lineNum = 0;
            while ((dataLine = reader.readLine()) != null) {
                lineNum++;
                if (dataLine.trim().isEmpty()) {
                    continue;
                }

                STData data = parseAndCleanJson(dataLine, headers, stationCode, lineNum);
                if (data != null) {
                    result.add(data);
                }
            }

        } catch (IOException e) {
            throw new RuntimeException("读取CSV文件失败: " + filePath, e);
        }

        return result;
    }

    /**
     * 解析并清理JSON格式
     */
    private STData parseAndCleanJson(String line, String[] headers, String stationCode, int lineNum) {
        STData data = new STData();
        data.setStationCode(stationCode);

        // 使用固定列数分割
        String[] values = splitFixedColumns(line, headers.length);

        String soilDataJson = null;

        for (int i = 0; i < Math.min(headers.length, values.length); i++) {
            String value = cleanString(values[i]);

            // 如果是土壤数据扩展组，先保存JSON字符串
            if ("土壤数据扩展组".equals(headers[i])) {
                soilDataJson = value;
                System.out.println("土壤数据扩展组: " + soilDataJson);
            } else {
                data.addDataItem(headers[i], value);
            }
        }

        // 解析土壤数据扩展组
        if (soilDataJson != null && !soilDataJson.isEmpty()) {
            STData.SoilDataExtension soilDataExtension = jsonFieldCleaner.parseSoilDataExtension(soilDataJson);
            data.setSoilDataExtension(soilDataExtension);
        }

        // 调试输出
        if (lineNum <= 3) {
            System.out.println("=== 第 " + lineNum + " 行数据处理结果 ===");
            System.out.println("站号: " + data.getStationCode());
            System.out.println("观测时间: " + data.getMonitorData().getObservationTime());
            System.out.println("创建时间: " + data.getMonitorData().getCreateTime());
            if (data.getMonitorData().getSoilDataExtension() != null) {
                System.out.println("土壤数据扩展组: 解析成功，包含 " +
                        data.getMonitorData().getSoilDataExtension().getDustDatas().length + " 个数据项");
            }
        }

        return data;
    }

    // 其他方法保持不变...
    private String[] splitFixedColumns(String line, int columnCount) {
        String[] result = new String[columnCount];
        int startIndex = 0;

        for (int i = 0; i < columnCount - 1; i++) {
            int commaIndex = line.indexOf(',', startIndex);
            if (commaIndex == -1) break;

            result[i] = line.substring(startIndex, commaIndex);
            startIndex = commaIndex + 1;
        }

        // 最后一列包含所有剩余内容
        if (startIndex < line.length()) {
            result[columnCount - 1] = line.substring(startIndex);
        }

        return result;
    }

    private String cleanString(String str) {
        if (str == null) return "";
        return str.replace("\uFEFF", "")
                .replace("\uFFFE", "")
                .replace("\u0000", "")
                .trim();
    }

    private String[] cleanHeaders(String[] headers) {
        String[] cleaned = new String[headers.length];
        for (int i = 0; i < headers.length; i++) {
            cleaned[i] = cleanString(headers[i])
                    .replace("﻿", "")
                    .replace("�", "")
                    .replaceAll("[\\x00-\\x1F\\x7F]", "");
        }
        return cleaned;
    }

    public String findCsvFile(String directoryPath) {
        try {
            Path dir = Paths.get(directoryPath);
            if (!Files.exists(dir) || !Files.isDirectory(dir)) {
                return null;
            }

            Optional<Path> csvFile = Files.list(dir)
                    .filter(path -> path.toString().toLowerCase().endsWith(".csv"))
                    .findFirst();

            return csvFile.map(Path::toString).orElse(null);

        } catch (IOException e) {
            throw new RuntimeException("查找CSV文件失败: " + directoryPath, e);
        }
    }

    public String buildFullPath(String basePath, String stationCode, String year, String month) {
        return basePath +
                stationCode + File.separator +
                "SMOS_XLS_DMSD" + File.separator +
                year + File.separator +
                month + File.separator;
    }
}