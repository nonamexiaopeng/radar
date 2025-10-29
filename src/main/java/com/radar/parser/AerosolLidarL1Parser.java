package com.radar.parser;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.text.SimpleDateFormat;
import java.util.Date;

public class AerosolLidarL1Parser {

    // 产品数据标识常量
    private static final int[] PRODUCT_IDS = {
            1,  // 355米通道消光系数
            2,  // 355米通道后向散射系数
            3,  // 355退偏振比
            4,  // 386拉曼通道消光系数
            5,  // 386拉曼通道后向散射系数
            6,  // 532米通道消光系数
            7,  // 532米通道后向散射系数
            8,  // 532退偏比
            9,  // 607拉曼通道消光系数
            10, // 607拉曼通道后向散射系数
            11, // 1064米通道消光系数
            12, // 1064米通道后向散射系数
            13  // 407/387通道水汽混合比
    };

    private static final String[] PRODUCT_NAMES = {
            "355米通道消光系数",
            "355米通道后向散射系数",
            "355退偏振比",
            "386拉曼通道消光系数",
            "386拉曼通道后向散射系数",
            "532米通道消光系数",
            "532米通道后向散射系数",
            "532退偏比",
            "607拉曼通道消光系数",
            "607拉曼通道后向散射系数",
            "1064米通道消光系数",
            "1064米通道后向散射系数",
            "407/387通道水汽混合比"
    };

    private static final String[] PRODUCT_UNITS = {
            "km^-1",
            "km^-1·sr^-1",
            "无量纲",
            "km^-1",
            "km^-1·sr^-1",
            "km^-1",
            "km^-1·sr^-1",
            "无量纲",
            "km^-1",
            "km^-1·sr^-1",
            "km^-1",
            "km^-1·sr^-1",
            "g/kg"
    };

    /**
     * 解析L1文件并返回JSON数据
     */
    public static String parseL1FileToJson(String filePath) throws IOException {
        File file = new File(filePath);
        if (!file.exists()) {
            throw new FileNotFoundException("文件不存在: " + filePath);
        }

        try (FileInputStream fis = new FileInputStream(file);
             BufferedInputStream bis = new BufferedInputStream(fis)) {

            byte[] fileData = readAllBytes(bis);
            ByteBuffer buffer = ByteBuffer.wrap(fileData);
            buffer.order(ByteOrder.LITTLE_ENDIAN);

            LidarL1Data lidarData = new LidarL1Data();

            parseHeader(buffer, lidarData);
            parseProductData(buffer, lidarData);

            return convertToJsonString(lidarData);
        }
    }

    private static byte[] readAllBytes(InputStream inputStream) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] data = new byte[8192]; // 增大缓冲区到8KB
        int nRead;
        while ((nRead = inputStream.read(data, 0, data.length)) != -1) {
            buffer.write(data, 0, nRead);
        }
        return buffer.toByteArray();
    }

    private static void parseHeader(ByteBuffer buffer, LidarL1Data data) {
        byte[] reserved1 = new byte[14];
        buffer.get(reserved1);

        data.dataType = buffer.getShort() & 0xFFFF;
        data.version = buffer.getShort() & 0xFFFF;
        data.deviceId = buffer.getInt() & 0xFFFFFFFFL;

        int lonValue = buffer.getInt();
        data.longitude = lonValue / 10000.0;

        int latValue = buffer.getInt();
        data.latitude = latValue / 10000.0;

        int altValue = buffer.getInt();
        data.altitude = altValue / 100.0;

        int resolutionValue = buffer.getShort() & 0xFFFF;
        data.rangeResolution = resolutionValue / 100.0;

        int modeValue = buffer.getShort() & 0xFFFF;
        data.detectionMode = (modeValue >> 14) & 0x03;
        data.amplificationFactor = modeValue & 0x3FFF;

        data.startTime = buffer.getInt() & 0xFFFFFFFFL;
        data.endTime = buffer.getInt() & 0xFFFFFFFFL;
        data.julianDay = buffer.getShort() & 0xFFFF;

        int elevationValue = buffer.getShort() & 0xFFFF;
        data.elevation = (elevationValue / 8.0) * (180.0 / 4096.0);

        data.productId = buffer.getShort() & 0xFFFF;
        data.rangeBins = buffer.getShort() & 0xFFFF;
    }

    private static void parseProductData(ByteBuffer buffer, LidarL1Data data) {

        // 优化1：预计算并避免重复计算
        int availableRangeBins = buffer.remaining() / 4;
        if (data.rangeBins > availableRangeBins) {
            data.rangeBins = availableRangeBins;
        }

        // 优化2：批量读取检查，减少循环内检查次数
        data.productData = new float[data.rangeBins];
        int bytesToRead = data.rangeBins * 4;

        if (buffer.remaining() >= bytesToRead) {
            // 情况1：数据充足，直接批量读取
            for (int i = 0; i < data.rangeBins; i++) {
                data.productData[i] = buffer.getFloat();
            }
        } else {
            // 情况2：数据不足，安全读取
            for (int i = 0; i < data.rangeBins; i++) {
                if (buffer.remaining() >= 4) {
                    data.productData[i] = buffer.getFloat();
                } else {
                    data.productData[i] = Float.NaN;
                }
            }
        }

        // 优化3：附加产品读取优化
        data.additionalProducts = new java.util.ArrayList<>();
        while (buffer.remaining() >= 4) {
            buffer.mark();

            try {
                short nextProductId = buffer.getShort();
                short nextRangeBins = buffer.getShort();

                // 优化4：提前计算避免重复乘法
                int requiredBytes = nextRangeBins * 4;
                if (nextRangeBins <= 0 || buffer.remaining() < requiredBytes) {
                    buffer.reset();
                    break;
                }

                AdditionalProduct additionalProduct = new AdditionalProduct();
                additionalProduct.productId = nextProductId & 0xFFFF;
                additionalProduct.rangeBins = nextRangeBins & 0xFFFF;
                additionalProduct.data = new float[additionalProduct.rangeBins];

                // 同样应用批量读取优化
                int apBytesToRead = additionalProduct.rangeBins * 4;
                if (buffer.remaining() >= apBytesToRead) {
                    for (int i = 0; i < additionalProduct.rangeBins; i++) {
                        additionalProduct.data[i] = buffer.getFloat();
                    }
                } else {
                    for (int i = 0; i < additionalProduct.rangeBins; i++) {
                        if (buffer.remaining() >= 4) {
                            additionalProduct.data[i] = buffer.getFloat();
                        } else {
                            additionalProduct.data[i] = Float.NaN;
                        }
                    }
                }

                data.additionalProducts.add(additionalProduct);
            } catch (Exception e) {
                buffer.reset();
                break;
            }
        }
    }

    /**
     * 简化的JSON转换（移除统计功能）
     */
    private static String convertToJsonString(LidarL1Data data) {
        StringBuilder jsonBuilder = new StringBuilder();
        jsonBuilder.append("{\n");

        // 文件头信息
        jsonBuilder.append("  \"header\": {\n");
        appendJsonField(jsonBuilder, "dataType", data.dataType, false, 4);
        appendJsonField(jsonBuilder, "version", data.version, false, 4);
        appendJsonField(jsonBuilder, "deviceId", data.deviceId, false, 4);
        appendJsonField(jsonBuilder, "longitude", data.longitude, false, 4);
        appendJsonField(jsonBuilder, "latitude", data.latitude, false, 4);
        appendJsonField(jsonBuilder, "altitude", data.altitude, false, 4);
        appendJsonField(jsonBuilder, "rangeResolution", data.rangeResolution, false, 4);
        appendJsonField(jsonBuilder, "detectionMode", data.detectionMode, false, 4);
        appendJsonField(jsonBuilder, "amplificationFactor", data.amplificationFactor, false, 4);
        appendJsonField(jsonBuilder, "startTime", data.startTime, false, 4);
        appendJsonField(jsonBuilder, "endTime", data.endTime, false, 4);
        appendJsonField(jsonBuilder, "julianDay", data.julianDay, false, 4);
        appendJsonField(jsonBuilder, "elevation", data.elevation, false, 4);
        appendJsonField(jsonBuilder, "productId", data.productId, false, 4);
        appendJsonField(jsonBuilder, "rangeBins", data.rangeBins, false, 4);
        appendJsonField(jsonBuilder, "productName", getProductName(data.productId), false, 4);
        appendJsonField(jsonBuilder, "productUnit", getProductUnit(data.productId), false, 4);
        appendJsonField(jsonBuilder, "startTimeReadable", secondsToTimeString(data.startTime), false, 4);
        appendJsonField(jsonBuilder, "endTimeReadable", secondsToTimeString(data.endTime), false, 4);

        Date julianDate = julianToDate(data.julianDay);
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
        appendJsonField(jsonBuilder, "julianDate", sdf.format(julianDate), true, 4);
        jsonBuilder.append("  },\n");

        // 主产品数据（移除统计）
        jsonBuilder.append("  \"mainProduct\": {\n");
        appendJsonField(jsonBuilder, "productId", data.productId, false, 4);
        appendJsonField(jsonBuilder, "productName", getProductName(data.productId), false, 4);
        appendJsonField(jsonBuilder, "unit", getProductUnit(data.productId), false, 4);
        appendJsonField(jsonBuilder, "rangeBins", data.rangeBins, false, 4);

        // 优化5：使用StringBuilder容量预分配 + 预计算长度
        jsonBuilder.append("    \"dataPoints\": [\n");
        if (data.productData != null) {
            int dataLength = data.productData.length;
            // 预估算字符串容量（每个数据点约100字符）
            jsonBuilder.ensureCapacity(jsonBuilder.length() + dataLength * 100);

            for (int i = 0; i < dataLength; i++) {
                jsonBuilder.append("      {\n");
                float height = i * (float)data.rangeResolution;
                appendJsonField(jsonBuilder, "height", height, false, 6);
                appendJsonField(jsonBuilder, "rawValue", data.productData[i], false, 6);
                appendJsonField(jsonBuilder, "realValue", data.productData[i] / data.amplificationFactor, false, 6);
                appendJsonField(jsonBuilder, "isValid", !Float.isNaN(data.productData[i]), true, 6);
                jsonBuilder.append((i < dataLength - 1) ? "      },\n" : "      }\n");
            }
        }
        jsonBuilder.append("    ]\n");
        jsonBuilder.append("  },\n");

        // 附加产品数据（移除统计）
        jsonBuilder.append("  \"additionalProducts\": [\n");
        if (data.additionalProducts != null && !data.additionalProducts.isEmpty()) {
            // 优化6：传统for循环 + 预计算size
            int apCount = data.additionalProducts.size();
            for (int apIndex = 0; apIndex < apCount; apIndex++) {
                AdditionalProduct ap = data.additionalProducts.get(apIndex);
                jsonBuilder.append("    {\n");
                appendJsonField(jsonBuilder, "productId", ap.productId, false, 6);
                appendJsonField(jsonBuilder, "productName", getProductName(ap.productId), false, 6);
                appendJsonField(jsonBuilder, "unit", getProductUnit(ap.productId), false, 6);
                appendJsonField(jsonBuilder, "rangeBins", ap.rangeBins, false, 6);

                jsonBuilder.append("      \"dataPoints\": [\n");
                if (ap.data != null) {
                    int apDataLength = ap.data.length;
                    for (int i = 0; i < apDataLength; i++) {
                        jsonBuilder.append("        {\n");
                        float height = i * (float)data.rangeResolution;
                        appendJsonField(jsonBuilder, "height", height, false, 8);
                        appendJsonField(jsonBuilder, "rawValue", ap.data[i], false, 8);
                        appendJsonField(jsonBuilder, "realValue", ap.data[i] / data.amplificationFactor, false, 8);
                        appendJsonField(jsonBuilder, "isValid", !Float.isNaN(ap.data[i]), true, 8);
                        jsonBuilder.append((i < apDataLength - 1) ? "        },\n" : "        }\n");
                    }
                }
                jsonBuilder.append("      ]\n");
                jsonBuilder.append((apIndex < apCount - 1) ? "    },\n" : "    }\n");
            }
        }
        jsonBuilder.append("  ]\n");

        jsonBuilder.append("}");
        return jsonBuilder.toString();
    }

    // 辅助方法：添加JSON字段
    private static void appendJsonField(StringBuilder builder, String key, Object value, boolean isLast, int indent) {
        // 添加缩进
        for (int i = 0; i < indent; i++) {
            builder.append(" ");
        }

        builder.append("\"").append(key).append("\": ");

        if (value instanceof String) {
            builder.append("\"").append(escapeJsonString(value.toString())).append("\"");
        } else if (value instanceof Float) {
            float floatValue = (Float) value;
            if (Float.isNaN(floatValue)) {
                builder.append("null");
            } else {
                builder.append(floatValue);
            }
        } else if (value instanceof Double) {
            double doubleValue = (Double) value;
            if (Double.isNaN(doubleValue)) {
                builder.append("null");
            } else {
                builder.append(doubleValue);
            }
        } else {
            builder.append(value);
        }

        if (!isLast) {
            builder.append(",");
        }
        builder.append("\n");
    }

    // 转义JSON字符串中的特殊字符
    private static String escapeJsonString(String str) {
        return str.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\b", "\\b")
                .replace("\f", "\\f")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    // 优化7：使用传统for循环查找产品信息
    private static String getProductName(int productId) {
        // 传统for循环比增强for循环更快（小数组）
        for (int i = 0; i < PRODUCT_IDS.length; i++) {
            if (PRODUCT_IDS[i] == productId) {
                return PRODUCT_NAMES[i];
            }
        }
        return "未知产品";
    }

    // 优化8：同样使用传统for循环
    private static String getProductUnit(int productId) {
        for (int i = 0; i < PRODUCT_IDS.length; i++) {
            if (PRODUCT_IDS[i] == productId) {
                return PRODUCT_UNITS[i];
            }
        }
        return "未知单位";
    }

    private static Date julianToDate(int julianDay) {
        // 简化的儒略日转换 (从1970年1月1日开始)
        long milliseconds = (long) julianDay * 24 * 60 * 60 * 1000L;
        return new Date(milliseconds);
    }

    private static String secondsToTimeString(long seconds) {
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long secs = seconds % 60;
        return String.format("%02d:%02d:%02d", hours, minutes, secs);
    }

    // 数据容器类
    static class LidarL1Data {
        int dataType;           // 数据类型标识
        int version;            // 格式版本号
        long deviceId;          // 设备编号
        double longitude;       // 经度
        double latitude;        // 纬度
        double altitude;        // 海拔高度
        double rangeResolution; // 距离分辨率
        int detectionMode;      // 探测模式
        int amplificationFactor;// 放大倍数
        long startTime;         // 开始时间(秒)
        long endTime;           // 结束时间(秒)
        int julianDay;          // 儒略日
        double elevation;       // 仰角
        int productId;          // 产品标识
        int rangeBins;          // 距离库数
        float[] productData;    // 产品数据
        java.util.List<AdditionalProduct> additionalProducts; // 附加产品数据
    }

    static class AdditionalProduct {
        int productId;          // 产品标识
        int rangeBins;          // 距离库数
        float[] data;           // 产品数据
    }
}