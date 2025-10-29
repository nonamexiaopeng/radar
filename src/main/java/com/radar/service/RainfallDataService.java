package com.radar.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.radar.request.RainfallDataRequest;
import com.radar.response.RainfallDataResponse;
import org.apache.poi.ss.usermodel.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.*;

@Service
public class RainfallDataService {

    @Value("${city.rainfall.root.path}")
    private String rootPath;
    // 从配置文件读取存储路径
    @Value("${file.storage.rainfall-path:C:/zhwy/json/rainfall}")
    private String rainfallStoragePath;
    // 需要排除的字段 - 使用Java 8兼容的方式初始化
    private static final Set<String> EXCLUDED_FIELDS;

    static {
        Set<String> excluded = new HashSet<>();
        excluded.add("分钟雨量(mm)");
        excluded.add("分钟雨量(称重式)(mm)");
        excluded.add("分钟雨量串");
        excluded.add("创建时间");
        excluded.add("称重分钟雨量串");
        excluded.add("第2个翻斗雨量计的分钟雨量串");
        excluded.add("翻斗分钟雨量QC串");
        excluded.add("翻斗2分钟雨量QC串");
        excluded.add("称重分钟雨量QC串");
        EXCLUDED_FIELDS = Collections.unmodifiableSet(excluded);
    }

    // 站名映射 - 使用Java 8兼容的方式
    private static final Map<String, String> STATION_NAMES;

    static {
        Map<String, String> names = new HashMap<>();
        names.put("C1215", "示例站名");
        // 添加更多站号与站名的映射
        STATION_NAMES = Collections.unmodifiableMap(names);
    }

    /**
     * 获取雨量数据并保存为JSON文件
     */
    public RainfallDataResponse getRainfallData(RainfallDataRequest request) {
        try {
            // 构建文件路径
            String filePath = buildFilePath(request);
            System.out.println("正在查找雨量文件: " + filePath);

            File file = new File(filePath);

            if (!file.exists()) {
                // 如果文件不存在，尝试查找目录下的文件
                File directory = file.getParentFile();
                if (directory != null && directory.exists()) {
                    File foundFile = findFileInDirectory(directory, request.getStationCode(), request.getYear(), request.getMonth());
                    if (foundFile != null) {
                        file = foundFile;
                        System.out.println("找到文件: " + foundFile.getAbsolutePath());
                    }
                }
            }

            if (!file.exists()) {
                return RainfallDataResponse.error("文件不存在，请检查路径: " + filePath);
            }

            // 读取文件数据 - 现在返回的是 RainfallDataResponse
            RainfallDataResponse readResponse = readDataFile(file, request.getStationCode());

            // 检查读取是否成功
            if (readResponse.getCode() != 200) {
                return readResponse;
            }

            // 获取数据列表
            List<Map<String, Object>> data = readResponse.getData();

            if (data.isEmpty()) {
                return RainfallDataResponse.error("文件内容为空");
            }

            // 保存为JSON文件并返回文件路径
            return saveDataAsJsonFile(data, request);

        } catch (Exception e) {
            e.printStackTrace();
            return RainfallDataResponse.error("读取文件失败: " + e.getMessage());
        }
    }

    /**
     * 将数据保存为JSON文件并返回文件路径
     */
    private RainfallDataResponse saveDataAsJsonFile(List<Map<String, Object>> data, RainfallDataRequest request) throws IOException {
        // 创建存储目录
        File directory = new File(rainfallStoragePath);
        if (!directory.exists()) {
            boolean created = directory.mkdirs();
            System.out.println("创建雨量目录: " + rainfallStoragePath + " -> " + created);
        }

        // 生成文件名
        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
        String fileName = String.format("rainfall_%s_%d_%d_%s.json",
                request.getStationCode(), request.getYear(), request.getMonth(), timestamp);

        File jsonFile = new File(directory, fileName);

        // 使用Jackson写入JSON数据
        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.writerWithDefaultPrettyPrinter().writeValue(jsonFile, data);

        System.out.println("雨量JSON文件保存到: " + jsonFile.getAbsolutePath());
        System.out.println("文件大小: " + jsonFile.length() + " bytes");
        System.out.println("数据记录数: " + data.size());

        // 返回Web访问路径（相对路径）
        String webPath = "download/rainfall/" + fileName;

        return RainfallDataResponse.fileSuccess(webPath);
    }

    private String buildFilePath(RainfallDataRequest request) {
        String yearStr = String.format("%04d", request.getYear());
        String monthStr = String.format("%02d", request.getMonth());

        // 构建精确的文件路径
        return rootPath + File.separator +
               request.getStationCode() + File.separator +
               "SMOS_XLS_DMGD" + File.separator +
               yearStr + File.separator +
               monthStr + File.separator +
               request.getStationCode() + "." + yearStr + monthStr + ".SMOS_XLS_DMGD.*";
    }

    private File findFileInDirectory(File directory, String stationCode, int year, int month) {
        if (!directory.exists() || !directory.isDirectory()) {
            return null;
        }

        String yearStr = String.format("%04d", year);
        String monthStr = String.format("%02d", month);
        String pattern = stationCode + "." + yearStr + monthStr + ".SMOS_XLS_DMGD";

        System.out.println("在目录 " + directory.getAbsolutePath() + " 中查找模式: " + pattern); // 调试信息

        File[] files = directory.listFiles((dir, name) ->
            name.contains(pattern) && (name.toLowerCase().endsWith(".xls") ||
                                     name.toLowerCase().endsWith(".xlsx") ||
                                     name.toLowerCase().endsWith(".csv"))
        );

        if (files != null && files.length > 0) {
            System.out.println("找到 " + files.length + " 个匹配的文件"); // 调试信息
            return files[0];
        }

        // 如果没有找到精确匹配的文件，返回目录中的第一个数据文件
        File[] allFiles = directory.listFiles((dir, name) ->
            name.toLowerCase().endsWith(".xls") ||
            name.toLowerCase().endsWith(".xlsx") ||
            name.toLowerCase().endsWith(".csv")
        );

        if (allFiles != null && allFiles.length > 0) {
            System.out.println("返回目录中的第一个文件: " + allFiles[0].getName()); // 调试信息
            return allFiles[0];
        }

        return null;
    }

    private RainfallDataResponse readDataFile(File file, String stationCode) throws IOException {
        String fileName = file.getName().toLowerCase();

        if (fileName.endsWith(".csv")) {
            return readCsvFile(file, stationCode);
        } else {
            return readExcelFile(file, stationCode);
        }
    }

    private RainfallDataResponse readCsvFile(File file, String stationCode) throws IOException {
        List<Map<String, Object>> resultList = new ArrayList<>();

        System.out.println("开始读取CSV文件: " + file.getAbsolutePath());
        System.out.println("文件大小: " + file.length() + " bytes");

        if (file.length() == 0) {
            return RainfallDataResponse.error("CSV文件为空，文件大小为0");
        }

        // 尝试不同的编码
        String[] encodings = {"GBK", "GB2312", "UTF-8", "ISO-8859-1"};

        for (String encoding : encodings) {
            try {
                System.out.println("尝试使用编码: " + encoding);
                List<String> allLines = java.nio.file.Files.readAllLines(
                        file.toPath(),
                        java.nio.charset.Charset.forName(encoding)
                );

                if (allLines.isEmpty()) {
                    System.out.println("编码 " + encoding + " 读取成功但文件为空");
                    continue;
                }

                System.out.println("使用编码 " + encoding + " 成功读取，行数: " + allLines.size());
                System.out.println("第一行内容: [" + allLines.get(0) + "]");

                // 第一行就是表头
                String headerLine = allLines.get(0);

                // 处理BOM字符
                if (headerLine.startsWith("\uFEFF")) {
                    headerLine = headerLine.substring(1);
                    System.out.println("去除BOM后的表头: " + headerLine);
                }

                List<String> headers = parseCsvLine(headerLine);
                System.out.println("解析出的列名数量: " + headers.size());
                System.out.println("列名内容: " + headers);

                // 从第二行开始读取数据
                int dataCount = 0;
                for (int i = 1; i < allLines.size(); i++) {
                    String dataLine = allLines.get(i).trim();
                    if (dataLine.isEmpty()) {
                        continue;
                    }

                    List<String> dataValues = parseCsvLine(dataLine);
                    Map<String, Object> rowData = parseCsvRowData(dataValues, headers, stationCode);
                    if (!rowData.isEmpty()) {
                        resultList.add(rowData);
                        dataCount++;
                    }
                }

                System.out.println("使用编码 " + encoding + " 成功解析 " + dataCount + " 行数据");

                if (!resultList.isEmpty()) {
                    break;
                }

            } catch (Exception e) {
                System.out.println("编码 " + encoding + " 失败: " + e.getMessage());
            }
        }

        if (resultList.isEmpty()) {
            return RainfallDataResponse.error("无法读取CSV文件，尝试了多种编码");
        }

        return RainfallDataResponse.success(resultList);
    }

    // 改进CSV解析方法，处理更多边界情况
    private List<String> parseCsvLine(String line) {
        if (line == null || line.trim().isEmpty()) {
            return new ArrayList<>();
        }

        List<String> values = new ArrayList<>();
        StringBuilder currentValue = new StringBuilder();
        boolean inQuotes = false;

        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);

            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (c == ',' && !inQuotes) {
                values.add(currentValue.toString().trim());
                currentValue = new StringBuilder();
            } else {
                currentValue.append(c);
            }
        }

        // 添加最后一个值
        values.add(currentValue.toString().trim());

        return values;
    }

    private Map<String, Object> parseCsvRowData(List<String> dataValues, List<String> headers, String stationCode) {
        Map<String, Object> rowData = new LinkedHashMap<>();

        // 添加站号和站名
        rowData.put("站号", stationCode);
        rowData.put("站名", getStationName(stationCode));

        for (int i = 0; i < headers.size() && i < dataValues.size(); i++) {
            String header = headers.get(i);
            String value = dataValues.get(i);

            // 跳过排除的字段和空值
            if (EXCLUDED_FIELDS.contains(header) || value == null || value.trim().isEmpty()) {
                continue;
            }

            // 尝试解析数字
            Object parsedValue = parseCsvValue(value.trim());
            if (parsedValue != null) {
                rowData.put(header, parsedValue);
            }
        }

        return rowData;
    }

    private Object parseCsvValue(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }

        // 尝试解析为数字
        try {
            if (value.contains(".")) {
                return Double.parseDouble(value);
            } else {
                return Long.parseLong(value);
            }
        } catch (NumberFormatException e) {
            // 如果不是数字，返回字符串
            return value;
        }
    }

    private RainfallDataResponse readExcelFile(File file, String stationCode) throws IOException {
        List<Map<String, Object>> resultList = new ArrayList<>();

        try (FileInputStream fis = new FileInputStream(file);
             Workbook workbook = WorkbookFactory.create(fis)) {

            Sheet sheet = workbook.getSheetAt(0);
            Iterator<Row> rowIterator = sheet.iterator();

            if (!rowIterator.hasNext()) {
                return RainfallDataResponse.error("Excel文件为空");
            }

            // 读取表头
            Row headerRow = rowIterator.next();
            List<String> headers = readHeaders(headerRow);

            // 读取数据行
            while (rowIterator.hasNext()) {
                Row dataRow = rowIterator.next();
                // 跳过空行
                if (isRowEmpty(dataRow)) {
                    continue;
                }

                Map<String, Object> rowData = parseRowData(dataRow, headers, stationCode);
                if (!rowData.isEmpty()) {
                    resultList.add(rowData);
                }
            }
        }

        return RainfallDataResponse.success(resultList);
    }

    private boolean isRowEmpty(Row row) {
        if (row == null) {
            return true;
        }

        for (int i = row.getFirstCellNum(); i < row.getLastCellNum(); i++) {
            Cell cell = row.getCell(i);
            if (cell != null && cell.getCellType() != CellType.BLANK) {
                String cellValue = getCellValueAsString(cell).trim();
                if (!cellValue.isEmpty()) {
                    return false;
                }
            }
        }
        return true;
    }

    private List<String> readHeaders(Row headerRow) {
        List<String> headers = new ArrayList<>();
        for (int i = 0; i < headerRow.getLastCellNum(); i++) {
            Cell cell = headerRow.getCell(i);
            String header = getCellValueAsString(cell).trim();
            headers.add(header);
        }
        return headers;
    }

    private Map<String, Object> parseRowData(Row dataRow, List<String> headers, String stationCode) {
        Map<String, Object> rowData = new LinkedHashMap<>();

        // 添加站号和站名
        rowData.put("站号", stationCode);
        rowData.put("站名", getStationName(stationCode));

        for (int i = 0; i < headers.size() && i < dataRow.getLastCellNum(); i++) {
            String header = headers.get(i);
            Cell cell = dataRow.getCell(i, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);

            // 跳过排除的字段和空值
            if (EXCLUDED_FIELDS.contains(header) || cell == null) {
                continue;
            }

            Object value = getCellValue(cell);
            if (value != null && !value.toString().trim().isEmpty()) {
                rowData.put(header, value);
            }
        }

        return rowData;
    }

    private Object getCellValue(Cell cell) {
        switch (cell.getCellType()) {
            case STRING:
                String stringValue = cell.getStringCellValue().trim();
                return stringValue.isEmpty() ? null : stringValue;

            case NUMERIC:
                if (DateUtil.isCellDateFormatted(cell)) {
                    // 处理日期类型
                    return formatDate(cell.getDateCellValue());
                } else {
                    // 处理数字类型
                    double numericValue = cell.getNumericCellValue();
                    // 如果是整数，返回整数，否则返回浮点数
                    if (numericValue == Math.floor(numericValue)) {
                        return (long) numericValue;
                    } else {
                        return numericValue;
                    }
                }

            case BOOLEAN:
                return cell.getBooleanCellValue();

            case FORMULA:
                try {
                    // 尝试获取公式计算的结果
                    switch (cell.getCachedFormulaResultType()) {
                        case NUMERIC:
                            if (DateUtil.isCellDateFormatted(cell)) {
                                return formatDate(cell.getDateCellValue());
                            } else {
                                return cell.getNumericCellValue();
                            }
                        case STRING:
                            return cell.getStringCellValue();
                        case BOOLEAN:
                            return cell.getBooleanCellValue();
                        default:
                            return cell.getCellFormula();
                    }
                } catch (Exception e) {
                    // 如果获取公式结果失败，返回公式字符串
                    return cell.getCellFormula();
                }

            case BLANK:
                return null;

            default:
                return null;
        }
    }

    private String getCellValueAsString(Cell cell) {
        if (cell == null) return "";

        switch (cell.getCellType()) {
            case STRING:
                return cell.getStringCellValue();
            case NUMERIC:
                if (DateUtil.isCellDateFormatted(cell)) {
                    return formatDate(cell.getDateCellValue());
                } else {
                    double value = cell.getNumericCellValue();
                    if (value == Math.floor(value)) {
                        return String.valueOf((long) value);
                    } else {
                        return String.valueOf(value);
                    }
                }
            case BOOLEAN:
                return String.valueOf(cell.getBooleanCellValue());
            case FORMULA:
                try {
                    switch (cell.getCachedFormulaResultType()) {
                        case NUMERIC:
                            return String.valueOf(cell.getNumericCellValue());
                        case STRING:
                            return cell.getStringCellValue();
                        case BOOLEAN:
                            return String.valueOf(cell.getBooleanCellValue());
                        default:
                            return cell.getCellFormula();
                    }
                } catch (Exception e) {
                    return cell.getCellFormula();
                }
            default:
                return "";
        }
    }

    private String formatDate(Date date) {
        if (date == null) return "";
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        return sdf.format(date);
    }

    private String getStationName(String stationCode) {
        return STATION_NAMES.getOrDefault(stationCode, stationCode + "站");
    }

//    private String convertToJson(List<Map<String, Object>> dataList) {
//        if (dataList.isEmpty()) {
//            return "[]";
//        }
//
//        StringBuilder jsonBuilder = new StringBuilder("[");
//        for (int i = 0; i < dataList.size(); i++) {
//            if (i > 0) {
//                jsonBuilder.append(",");
//            }
//            jsonBuilder.append(mapToJson(dataList.get(i)));
//        }
//        jsonBuilder.append("]");
//
//        return jsonBuilder.toString();
//    }

//    private String mapToJson(Map<String, Object> map) {
//        StringBuilder jsonBuilder = new StringBuilder("{");
//        int index = 0;
//        for (Map.Entry<String, Object> entry : map.entrySet()) {
//            if (index > 0) {
//                jsonBuilder.append(",");
//            }
//            jsonBuilder.append("\"").append(entry.getKey()).append("\":");
//            Object value = entry.getValue();
//            if (value instanceof String) {
//                jsonBuilder.append("\"").append(escapeJsonString(value.toString())).append("\"");
//            } else {
//                jsonBuilder.append(value);
//            }
//            index++;
//        }
//        jsonBuilder.append("}");
//        return jsonBuilder.toString();
//    }

//    private String escapeJsonString(String str) {
//        if (str == null) return "";
//        return str.replace("\\", "\\\\")
//                  .replace("\"", "\\\"")
//                  .replace("\b", "\\b")
//                  .replace("\f", "\\f")
//                  .replace("\n", "\\n")
//                  .replace("\r", "\\r")
//                  .replace("\t", "\\t");
//    }
}