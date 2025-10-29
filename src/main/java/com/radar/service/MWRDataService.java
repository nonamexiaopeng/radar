package com.radar.service;

import com.radar.entity.MWRProfileData;
import com.radar.entity.Result;
import com.radar.util.RadarFileStorageUtil;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.Pattern;

@Slf4j
@Service
public class MWRDataService {

    @Value("${radar.data-directory}")
    private String rootPath;

    @Autowired
    private RadarFileStorageUtil fileStorageUtil;

    /**
     * 获取MWR数据并返回JSON文件路径
     */
    public Result<String> getMWRData(String stationId, String startTime, String endTime, String heightRange) {
        log.info("开始查询微波辐射计数据 - 站号: {}, 时间范围: {} 至 {}, 高度范围: {}",
                stationId, startTime, endTime, heightRange);

        try {
            // 解析高度范围
            HeightRange parsedRange = parseHeightRange(heightRange);
            log.info("解析高度范围: {} - {} 米 ({} - {} km)",
                    parsedRange.getMinHeightMeters(), parsedRange.getMaxHeightMeters(),
                    parsedRange.getMinHeightKm(), parsedRange.getMaxHeightKm());

            // 获取时间范围内的所有文件
            List<File> allMatchedFiles = findFilesInTimeRange(stationId, startTime, endTime);
            log.info("在时间范围内找到 {} 个文件", allMatchedFiles.size());

            if (allMatchedFiles.isEmpty()) {
                return Result.error("在指定时间范围内未找到数据文件");
            }

            List<MWRProfileData> allData = new ArrayList<>();

            // 解析每个文件
            for (File file : allMatchedFiles) {
                log.info("解析文件: {}", file.getName());
                List<MWRProfileData> fileData = parseMWRFile(file, parsedRange);
                if (fileData != null && !fileData.isEmpty()) {
                    allData.addAll(fileData);
                }
            }

            if (allData.isEmpty()) {
                return Result.error("解析文件成功但未找到符合高度范围的数据");
            }

            // 保存为JSON文件并返回路径
            String fileUrl = saveMWRDataToJson(allData, stationId, startTime, endTime, heightRange, allMatchedFiles.size());

            log.info("数据查询完成，共处理 {} 个文件，{} 条记录，文件路径: {}",
                    allMatchedFiles.size(), allData.size(), fileUrl);

            return Result.success(fileUrl);

        } catch (Exception e) {
            log.error("查询数据时发生异常: {}", e.getMessage(), e);
            return Result.error("数据查询失败: " + e.getMessage());
        }
    }

    /**
     * 保存MWR数据为JSON文件
     */
    private String saveMWRDataToJson(List<MWRProfileData> data, String stationId, String startTime,
                                     String endTime, String heightRange, int fileCount) throws Exception {
        // 构建完整数据对象，包含元信息
        Map<String, Object> resultData = new HashMap<>();
        resultData.put("metadata", createMWRMetadata(stationId, startTime, endTime, heightRange, fileCount, data.size()));
        resultData.put("data", data);

        // 使用工具类保存文件
        return fileStorageUtil.saveDataAsJsonFile(
                resultData,
                "MWR",  // 产品类型为MWR
                stationId,
                startTime,
                endTime
        );
    }

    /**
     * 创建MWR产品元数据
     */
    private Map<String, Object> createMWRMetadata(String stationId, String startTime, String endTime,
                                                  String heightRange, int fileCount, int recordCount) {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("productType", "MWR");
        metadata.put("stationId", stationId);
        metadata.put("startTime", startTime);
        metadata.put("endTime", endTime);
        metadata.put("heightRange", heightRange);
        metadata.put("fileCount", fileCount);
        metadata.put("recordCount", recordCount);
        metadata.put("description", "微波辐射计数据");
        metadata.put("dataSource", "MWR微波辐射计");
        metadata.put("timeFormat", "世界时间(yyyyMMddHHmm)");
        metadata.put("heightUnit", "米");
        return metadata;
    }

    // 以下原有方法保持不变，只需要将System.out改为log...

    private HeightRange parseHeightRange(String heightRange) {
        if (heightRange == null || heightRange.trim().isEmpty()) {
            throw new IllegalArgumentException("高度范围不能为空");
        }

        String[] parts = heightRange.split("-");
        if (parts.length != 2) {
            throw new IllegalArgumentException("高度范围格式错误，应为: 最小高度-最大高度");
        }

        try {
            int minHeightMeters = Integer.parseInt(parts[0].trim());
            int maxHeightMeters = Integer.parseInt(parts[1].trim());

            if (minHeightMeters < 0 || maxHeightMeters < 0 || minHeightMeters > maxHeightMeters) {
                throw new IllegalArgumentException("高度范围值无效");
            }

            double minHeightKm = minHeightMeters / 1000.0;
            double maxHeightKm = maxHeightMeters / 1000.0;

            return new HeightRange(minHeightMeters, maxHeightMeters, minHeightKm, maxHeightKm);

        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("高度范围必须为数字");
        }
    }

    private List<MWRProfileData> parseMWRFile(File file, HeightRange heightRange) {
        List<MWRProfileData> result = new ArrayList<>();

        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            // 读取文件头
            String header1 = reader.readLine(); // MWR,01.00
            String header2 = reader.readLine(); // 站点信息
            String columnLine = reader.readLine(); // 列名行

            if (header2 == null || columnLine == null) {
                return result;
            }

            // 解析站点信息
            String[] stationInfo = header2.split(",");
            String stationId = stationInfo[0];
            String lon = stationInfo[1];
            String lat = stationInfo[2];
            String alt = stationInfo[3].replace("+", "");

            // 解析列名并构建高度映射
            String[] columns = columnLine.split(",");
            List<HeightData> heightDataList = buildHeightDataList(columns, 11);

            log.debug("文件包含 {} 个高度层，从 {}km 到 {}km",
                    heightDataList.size(),
                    heightDataList.get(0).getHeightKm(),
                    heightDataList.get(heightDataList.size()-1).getHeightKm());

            // 筛选在高度范围内的数据
            List<HeightData> filteredHeights = filterHeightsByRange(heightDataList, heightRange);
            log.debug("高度范围筛选后剩余 {} 个高度层", filteredHeights.size());

            // 读取数据记录
            String dataLine;
            Map<String, MWRProfileData> timeRecordMap = new HashMap<>();

            while ((dataLine = reader.readLine()) != null) {
                if (dataLine.trim().isEmpty()) continue;

                String[] values = dataLine.split(",");
                if (values.length < columns.length) continue;

                int recordNo = Integer.parseInt(values[0]);
                String dateTime = values[1];
                // 将读取的温度的开尔文转摄氏度
                double kelvin = Double.parseDouble(values[6]);
                double celsius = kelvin - 273.15;

                // 为每个时间点创建或获取数据对象
                MWRProfileData profileData = timeRecordMap.get(dateTime);
                if (profileData == null) {
                    profileData = new MWRProfileData();
                    profileData.setStation_Id_C(stationId);
                    profileData.setLon(lon);
                    profileData.setLat(lat);
                    profileData.setDatetime(dateTime);
                    timeRecordMap.put(dateTime, profileData);
                }

                // 根据记录号填充不同数据
                switch (recordNo) {
                    case 1: // 温度廓线
                        profileData.setSUR_TEM(values[3]);
                        profileData.setSUR_HUM(values[4]);
                        profileData.setSUR_PRS(values[5]);
                        profileData.setTIR(String.valueOf(celsius));
                        profileData.setRAIN(values[7]);
                        profileData.setCLOUD_BASE(values[8]);
                        profileData.setVINT(values[9]);
                        profileData.setLQINT(values[10]);
                        profileData.setHTAMB(buildFilteredProfileData(values, filteredHeights));
                        profileData.setHEIGHT(buildFilteredHeightArray(filteredHeights));
                        break;
                    case 2: // 水汽密度廓线
                        profileData.setHVD(buildFilteredProfileData(values, filteredHeights));
                        break;
                    case 3: // 湿度廓线
                        profileData.setHRH(buildFilteredProfileData(values, filteredHeights));
                        break;
                    case 4: // 液态水廓线
                        profileData.setHLQINT(buildFilteredProfileData(values, filteredHeights));
                        break;
                }
            }

            result.addAll(timeRecordMap.values());

        } catch (IOException e) {
            log.error("解析文件 {} 时发生IO异常: {}", file.getName(), e.getMessage());
        } catch (Exception e) {
            log.error("解析文件 {} 时发生异常: {}", file.getName(), e.getMessage());
        }

        return result;
    }

    // 其他辅助方法保持不变...
    private List<HeightData> buildHeightDataList(String[] columns, int startIndex) {
        List<HeightData> heightDataList = new ArrayList<>();
        for (int i = startIndex; i < columns.length - 1; i++) {
            String heightColumn = columns[i];
            double heightKm = extractHeightKm(heightColumn);
            int heightMeters = (int) (heightKm * 1000);
            heightDataList.add(new HeightData(i, heightKm, heightMeters, heightColumn));
        }
        return heightDataList;
    }

    private List<HeightData> filterHeightsByRange(List<HeightData> heightDataList, HeightRange heightRange) {
        List<HeightData> filtered = new ArrayList<>();
        for (HeightData heightData : heightDataList) {
            if (heightData.getHeightMeters() >= heightRange.getMinHeightMeters() &&
                    heightData.getHeightMeters() <= heightRange.getMaxHeightMeters()) {
                filtered.add(heightData);
            }
        }
        return filtered;
    }

    private String buildFilteredProfileData(String[] values, List<HeightData> filteredHeights) {
        List<String> profileValues = new ArrayList<>();
        for (HeightData heightData : filteredHeights) {
            int columnIndex = heightData.getColumnIndex();
            if (columnIndex < values.length) {
                profileValues.add(values[columnIndex]);
            }
        }
        return "[" + String.join(", ", profileValues) + "]";
    }

    private String buildFilteredHeightArray(List<HeightData> filteredHeights) {
        List<String> heightValues = new ArrayList<>();
        for (HeightData heightData : filteredHeights) {
            heightValues.add(String.valueOf(heightData.getHeightMeters()));
        }
        return "[" + String.join(", ", heightValues) + "]";
    }

    private double extractHeightKm(String heightWithUnit) {
        try {
            String heightStr = heightWithUnit.replaceAll("[^0-9.]", "").split("\\(")[0];
            return Double.parseDouble(heightStr);
        } catch (Exception e) {
            return 0.0;
        }
    }

    private List<File> findFilesInTimeRange(String stationId, String startTime, String endTime) {
        List<File> allFiles = new ArrayList<>();
        try {
            SimpleDateFormat inputFormat = new SimpleDateFormat("yyyyMMddHHmm");
            Date startDate = inputFormat.parse(startTime);
            Date endDate = inputFormat.parse(endTime);

            Calendar calendar = Calendar.getInstance();
            calendar.setTime(startDate);
            Calendar endCalendar = Calendar.getInstance();
            endCalendar.setTime(endDate);
            endCalendar.add(Calendar.DATE, 1);

            while (calendar.before(endCalendar)) {
                String datePath = buildDirectoryPath(stationId, inputFormat.format(calendar.getTime()));
                File directory = new File(datePath);
                if (directory.exists() && directory.isDirectory()) {
                    List<File> dayFiles = findMatchedFilesInDirectory(directory, stationId, startDate, endDate);
                    allFiles.addAll(dayFiles);
                }
                calendar.add(Calendar.DATE, 1);
            }
            allFiles.sort(Comparator.comparing(File::getName));
        } catch (Exception e) {
            log.error("查找文件时发生异常: {}", e.getMessage());
        }
        return allFiles;
    }

    private List<File> findMatchedFilesInDirectory(File directory, String stationId, Date startDate, Date endDate) {
        List<File> matchedFiles = new ArrayList<>();
        try {
            File[] files = directory.listFiles((dir, name) -> name.endsWith(".TXT"));
            if (files != null) {
                for (File file : files) {
                    Date fileTime = extractTimeFromFileName(file.getName());
                    if (fileTime != null && !fileTime.before(startDate) && !fileTime.after(endDate)) {
                        matchedFiles.add(file);
                    }
                }
            }
        } catch (Exception e) {
            log.error("查找目录 {} 中的文件时发生异常: {}", directory.getPath(), e.getMessage());
        }
        return matchedFiles;
    }

    private Date extractTimeFromFileName(String fileName) {
        try {
            Pattern pattern = Pattern.compile("(\\d{12})");
            java.util.regex.Matcher matcher = pattern.matcher(fileName);
            if (matcher.find()) {
                String timePart = matcher.group(1);
                SimpleDateFormat fileFormat = new SimpleDateFormat("yyyyMMddHHmm");
                return fileFormat.parse(timePart);
            }
        } catch (Exception e) {
            log.error("从文件名 {} 提取时间失败: {}", fileName, e.getMessage());
        }
        return null;
    }

    private String buildDirectoryPath(String stationId, String dateTime) {
        try {
            SimpleDateFormat inputFormat = new SimpleDateFormat("yyyyMMddHHmm");
            Date date = inputFormat.parse(dateTime);
            SimpleDateFormat yearFormat = new SimpleDateFormat("yyyy");
            SimpleDateFormat dateFormat = new SimpleDateFormat("yyyyMMdd");
            String year = yearFormat.format(date);
            String dateStr = dateFormat.format(date);
            return rootPath + stationId + File.separator + year + File.separator + dateStr;
        } catch (Exception e) {
            throw new RuntimeException("日期格式解析错误: " + dateTime, e);
        }
    }

    @Getter
    private static class HeightRange {
        private final int minHeightMeters;
        private final int maxHeightMeters;
        private final double minHeightKm;
        private final double maxHeightKm;
        public HeightRange(int minHeightMeters, int maxHeightMeters, double minHeightKm, double maxHeightKm) {
            this.minHeightMeters = minHeightMeters;
            this.maxHeightMeters = maxHeightMeters;
            this.minHeightKm = minHeightKm;
            this.maxHeightKm = maxHeightKm;
        }
    }

    @Getter
    private static class HeightData {
        private final int columnIndex;
        private final double heightKm;
        private final int heightMeters;
        private final String originalColumn;
        public HeightData(int columnIndex, double heightKm, int heightMeters, String originalColumn) {
            this.columnIndex = columnIndex;
            this.heightKm = heightKm;
            this.heightMeters = heightMeters;
            this.originalColumn = originalColumn;
        }
    }
}