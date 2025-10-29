package com.radar.parser;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 风廓线雷达数据解析器（含头部站点信息和全部数据）
 */
public class WindProfilerFullParser {

    // 存储头部站点信息的实体类
    static class StationInfo {
        private String dataType;       // 数据类型（如WNDOOBS 01.20）
        private String stationId;      // 站点编号
        private double longitude;      // 经度
        private double latitude;       // 纬度
        private double altitude;       // 海拔高度（米）
        private String time;           // 观测时间（yyyyMMddHHmmss）

        @Override
        public String toString() {
            return "=== 站点信息 ===" +
                    "\n数据类型: " + dataType +
                    "\n站点编号: " + stationId +
                    "\n经度: " + longitude + "°" +
                    "\n纬度: " + latitude + "°" +
                    "\n海拔高度: " + altitude + "米" +
                    "\n观测时间: " + formatTime(time);
        }

        // 格式化时间（yyyyMMddHHmmss -> yyyy-MM-dd HH:mm:ss）
        private String formatTime(String timeStr) {
            if (timeStr == null || timeStr.length() != 14) {
                return timeStr;
            }
            return timeStr.substring(0, 4) + "-" +
                    timeStr.substring(4, 6) + "-" +
                    timeStr.substring(6, 8) + " " +
                    timeStr.substring(8, 10) + ":" +
                    timeStr.substring(10, 12) + ":" +
                    timeStr.substring(12, 14);
        }
    }

    // 存储解析结果的实体类（高度、风向、风速）
    static class WindData {
        private int height;       // 高度（米）
        private double windDir;   // 风向（度）
        private double windSpeed; // 风速（米/秒）

        public WindData(int height, double windDir, double windSpeed) {
            this.height = height;
            this.windDir = windDir;
            this.windSpeed = windSpeed;
        }

        @Override
        public String toString() {
            return String.format("高度: %d米, 风向: %.1f°, 风速: %.1f m/s",
                    height, windDir, windSpeed);
        }
    }

    /**
     * 解析雷达数据文件（含头部信息和全部数据）
     * @param filePath 数据文件路径
     * @return 包含站点信息和数据的数组（[0]为StationInfo，[1]为List<WindData>）
     */
    public static Object[] parse(String filePath) {
        StationInfo stationInfo = new StationInfo();
        List<WindData> windDataList = new ArrayList<>();
        boolean isDataSection = false; // 标记是否进入数据段（OOBS之后）

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(filePath), StandardCharsets.UTF_8))) {

            String line;
            int lineNum = 0;

            while ((line = reader.readLine()) != null) {
                lineNum++;
                line = line.trim();

                // 跳过空行
                if (line.isEmpty()) {
                    continue;
                }

                // 1. 解析头部第一行（数据类型）
                if (lineNum == 1 && line.startsWith("WNDOOBS")) {
                    stationInfo.dataType = line;
                    continue;
                }

                // 2. 解析头部第二行（站点信息）
                if (lineNum == 2) {
                    String[] parts = line.split("\\s+");
                    if (parts.length >= 6) {
                        try {
                            stationInfo.stationId = parts[0];
                            stationInfo.longitude = Double.parseDouble(parts[1]);
                            stationInfo.latitude = Double.parseDouble(parts[2]);
                            stationInfo.altitude = Double.parseDouble(parts[3]);
                            stationInfo.time = parts[5]; // 时间在第6个位置
                        } catch (NumberFormatException e) {
                            System.out.println("警告：头部站点信息解析异常 -> " + e.getMessage());
                        }
                    }
                    continue;
                }

                // 3. 标记数据段开始（OOBS之后）
                if (line.equals("OOBS")) {
                    isDataSection = true;
                    continue;
                }

                // 4. 数据段结束（遇到NNNN停止）
                if (line.equals("NNNN")) {
                    break;
                }

                // 5. 解析数据段内容
                if (isDataSection) {
                    // 跳过无效数据行（含/////）
                    if (line.contains("/////")) {
                        continue;
                    }

                    String[] parts = line.split("\\s+");
                    if (parts.length < 3) {
                        System.out.printf("警告：第%d行数据格式异常，跳过 -> %s%n", lineNum, line);
                        continue;
                    }

                    try {
                        int height = Integer.parseInt(parts[0]);
                        double windDir = Double.parseDouble(parts[1]);
                        double windSpeed = Double.parseDouble(parts[2]);

                        if (height < 0) {
                            System.out.printf("警告：第%d行高度为负数，跳过 -> 高度：%d%n", lineNum, height);
                            continue;
                        }

                        windDataList.add(new WindData(height, windDir, windSpeed));
                    } catch (NumberFormatException e) {
                        System.out.printf("警告：第%d行数据转换失败，跳过 -> 错误：%s%n", lineNum, e.getMessage());
                    }
                }
            }

        } catch (FileNotFoundException e) {
            System.err.println("错误：文件不存在 -> " + filePath);
            return null;
        } catch (IOException e) {
            System.err.println("错误：读取文件失败 -> " + e.getMessage());
            return null;
        }

        return new Object[]{stationInfo, windDataList};
    }

    // 主方法：打印所有解析结果（头部信息+全部数据）
    public static void main(String[] args) {
        // 替换为你的数据文件路径
        String filePath = "C:\\zhwy\\feng_kuo_xian_path\\54234\\OOBS\\2025\\20251021\\Z_RADA_I_54234_20251021230000_P_WPRD_PA_OOBS.TXT";

        Object[] result = parse(filePath);
        if (result == null) {
            return;
        }

        StationInfo stationInfo = (StationInfo) result[0];
        List<WindData> windDataList = (List<WindData>) result[1];

        // 打印头部站点信息
        System.out.println(stationInfo);

        // 打印所有解析的数据
        System.out.println("\n=== 风廓线数据（共" + windDataList.size() + "条） ===");
        for (int i = 0; i < windDataList.size(); i++) {
            System.out.printf("%d. %s%n", i + 1, windDataList.get(i));
        }
    }
}