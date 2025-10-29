package com.radar.util;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

public class LidarDataProcessor {

    private static final ObjectMapper objectMapper = new ObjectMapper();
    private static final JsonFactory jsonFactory = objectMapper.getFactory();

    // JDK8兼容的常量定义
    private static final Set<String> REQUIRED_FIELDS;
    static {
        Set<String> fields = new HashSet<>();
        fields.add("mainProduct");
        fields.add("header");
        fields.add("additionalProducts");
        fields.add("productName");
        fields.add("dataPoints");
        fields.add("startTimeReadable");
        fields.add("height");
        fields.add("realValue");
        REQUIRED_FIELDS = Collections.unmodifiableSet(fields);
    }

    /**
     * 优化的雷达JSON数据处理方法
     */
    public static String processLidarData(String originalJson) {
        try {
            JsonNode originalData = objectMapper.readTree(originalJson);

            // 预提取header信息，避免重复访问
            JsonNode header = originalData.get("header");
            String startTime = (header != null && header.has("startTimeReadable"))
                    ? header.get("startTimeReadable").asText()
                    : "00:00:00";

            ArrayNode productsArray = objectMapper.createArrayNode();

            // 处理主产品和附加产品
            processAllProducts(originalData, productsArray, startTime);

            ObjectNode result = objectMapper.createObjectNode();
            result.set("Products", productsArray);

            return objectMapper.writeValueAsString(result);

        } catch (Exception e) {
            return "{\"Products\":[]}";
        }
    }

    /**
     * 处理所有产品数据
     */
    private static void processAllProducts(JsonNode originalData, ArrayNode productsArray, String startTime) {
        // 处理主产品
        if (originalData.has("mainProduct")) {
            JsonNode mainProduct = originalData.get("mainProduct");
            ObjectNode processedProduct = processSingleProduct(mainProduct, startTime);
            if (processedProduct != null) {
                productsArray.add(processedProduct);
            }
        }

        // 处理附加产品
        if (originalData.has("additionalProducts")) {
            JsonNode additionalProducts = originalData.get("additionalProducts");

            // JDK8兼容的并行处理
            List<ObjectNode> processedAdditionalProducts = new ArrayList<>();

            // 将JsonNode转换为List以便处理
            List<JsonNode> productList = new ArrayList<>();
            Iterator<JsonNode> iterator = additionalProducts.elements();
            while (iterator.hasNext()) {
                productList.add(iterator.next());
            }

            // 根据数据量决定是否并行处理
            if (productList.size() > 5) {
                // 并行处理
                processedAdditionalProducts = productList.parallelStream()
                        .map(product -> processSingleProduct(product, startTime))
                        .filter(Objects::nonNull)
                        .collect(Collectors.toList());
            } else {
                // 顺序处理
                for (JsonNode product : productList) {
                    ObjectNode processedProduct = processSingleProduct(product, startTime);
                    if (processedProduct != null) {
                        processedAdditionalProducts.add(processedProduct);
                    }
                }
            }

            // 添加处理结果
            for (ObjectNode product : processedAdditionalProducts) {
                productsArray.add(product);
            }
        }
    }

    /**
     * 处理单个产品数据
     */
    private static ObjectNode processSingleProduct(JsonNode productNode, String startTime) {
        try {
            if (productNode == null || !productNode.has("productName") || !productNode.has("dataPoints")) {
                return null;
            }

            String productName = productNode.get("productName").asText();
            JsonNode dataPoints = productNode.get("dataPoints");

            ObjectNode productObj = objectMapper.createObjectNode();
            productObj.put("productName", productName);

            ArrayNode dataPointsArray = objectMapper.createArrayNode();
            processDataPointsBatch(dataPoints, dataPointsArray, startTime);

            productObj.set("dataPoints", dataPointsArray);
            return productObj;

        } catch (Exception e) {
            System.err.println("处理单个产品数据时发生异常: " + e.getMessage());
            return null;
        }
    }

    /**
     * 批量处理数据点
     */
    private static void processDataPointsBatch(JsonNode originalDataPoints, ArrayNode dataPointsArray, String startTime) {
        if (originalDataPoints == null || !originalDataPoints.isArray()) {
            return;
        }

        int pointCount = originalDataPoints.size();
        if (pointCount == 0) {
            return;
        }

        List<ObjectNode> processedPoints;

        // 根据数据量决定是否并行处理
        if (pointCount > 1000) {
            // 大数据量使用并行处理
            List<JsonNode> pointList = new ArrayList<>(pointCount);
            Iterator<JsonNode> iterator = originalDataPoints.elements();
            while (iterator.hasNext()) {
                pointList.add(iterator.next());
            }

            processedPoints = pointList.parallelStream()
                    .map(point -> createOptimizedDataPoint(point, startTime))
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());
        } else {
            // 小数据量使用顺序处理
            processedPoints = new ArrayList<>(pointCount);
            Iterator<JsonNode> iterator = originalDataPoints.elements();
            while (iterator.hasNext()) {
                ObjectNode processedPoint = createOptimizedDataPoint(iterator.next(), startTime);
                if (processedPoint != null) {
                    processedPoints.add(processedPoint);
                }
            }
        }

        // 批量添加到ArrayNode
        for (ObjectNode point : processedPoints) {
            dataPointsArray.add(point);
        }
    }

    /**
     * 优化的数据点创建方法
     */
    private static ObjectNode createOptimizedDataPoint(JsonNode originalPoint, String time) {
        if (originalPoint == null) {
            return null;
        }

        try {
            ObjectNode newPoint = objectMapper.createObjectNode();
            newPoint.put("time", time);

            // 直接访问字段，避免多次has()检查
            JsonNode heightNode = originalPoint.get("height");
            JsonNode realValueNode = originalPoint.get("realValue");

            // 设置高度
            double height = (heightNode != null && !heightNode.isNull()) ? heightNode.asDouble() : 0.0;
            newPoint.put("height", height);

            // 设置真实值
            double realValue;
            if (realValueNode != null && !realValueNode.isNull() && !"null".equals(realValueNode.asText())) {
                realValue = realValueNode.asDouble();
            } else {
                realValue = 0.0;
            }
            newPoint.put("realValue", realValue);

            return newPoint;

        } catch (Exception e) {
            return createDefaultDataPoint(time);
        }
    }

    /**
     * 创建默认数据点
     */
    private static ObjectNode createDefaultDataPoint(String time) {
        ObjectNode point = objectMapper.createObjectNode();
        point.put("time", time);
        point.put("height", 0.0);
        point.put("realValue", 0.0);
        return point;
    }

    /**
     * 批量处理多个JSON数据（优化版本）
     */
    public static List<String> processBatchLidarData(List<String> jsonDataList) {
        if (jsonDataList == null || jsonDataList.isEmpty()) {
            return Collections.emptyList();
        }

        // 根据数据量选择处理策略
        if (jsonDataList.size() > 10) {
            // 大数据量使用并行处理
            return jsonDataList.parallelStream()
                    .map(LidarDataProcessor::processLidarData)
                    .collect(Collectors.toList());
        } else {
            // 小数据量使用顺序处理
            List<String> results = new ArrayList<>(jsonDataList.size());
            for (String jsonData : jsonDataList) {
                results.add(processLidarData(jsonData));
            }
            return results;
        }
    }

    /**
     * 优化的批量处理方法 - 手动并行控制
     */
    public static List<String> processBatchLidarDataOptimized(List<String> jsonDataList) {
        if (jsonDataList == null || jsonDataList.isEmpty()) {
            return Collections.emptyList();
        }

        int batchSize = jsonDataList.size();
        List<String> results = new ArrayList<>(batchSize);

        if (batchSize <= 5) {
            // 小批量顺序处理
            for (String jsonData : jsonDataList) {
                results.add(processLidarData(jsonData));
            }
        } else {
            // 大批量并行处理
            results = jsonDataList.parallelStream()
                    .map(LidarDataProcessor::processLidarData)
                    .collect(Collectors.toList());
        }

        return results;
    }

    /**
     * 流式处理大数据（适用于非常大的数据集）
     */
    public static List<String> processLidarDataStream(List<String> jsonDataList) {
        if (jsonDataList == null || jsonDataList.isEmpty()) {
            return Collections.emptyList();
        }

        return jsonDataList.parallelStream()
                .map(json -> {
                    try {
                        JsonParser parser = jsonFactory.createParser(json);
                        return extractAndProcessStreaming(parser);
                    } catch (Exception e) {
                        return "{\"Products\":[]}";
                    }
                })
                .collect(Collectors.toList());
    }

    /**
     * 流式解析和处理（内存优化）
     */
    private static String extractAndProcessStreaming(JsonParser parser) throws Exception {
        ObjectNode result = objectMapper.createObjectNode();
        ArrayNode productsArray = objectMapper.createArrayNode();

        String currentProductName = null;
        String startTime = "00:00:00";
        ArrayNode currentDataPoints = null;

        while (parser.nextToken() != null) {
            String fieldName = parser.getCurrentName();

            if ("startTimeReadable".equals(fieldName)) {
                parser.nextToken();
                startTime = parser.getText();
            } else if ("productName".equals(fieldName)) {
                parser.nextToken();
                currentProductName = parser.getText();
            } else if ("dataPoints".equals(fieldName) && parser.nextToken() == JsonToken.START_ARRAY) {
                currentDataPoints = processDataPointsStreaming(parser, startTime);

                if (currentProductName != null && currentDataPoints != null) {
                    ObjectNode product = objectMapper.createObjectNode();
                    product.put("productName", currentProductName);
                    product.set("dataPoints", currentDataPoints);
                    productsArray.add(product);
                }

                currentProductName = null;
                currentDataPoints = null;
            }
        }

        parser.close();
        result.set("Products", productsArray);
        return objectMapper.writeValueAsString(result);
    }

    /**
     * 流式处理数据点数组
     */
    private static ArrayNode processDataPointsStreaming(JsonParser parser, String startTime) throws Exception {
        ArrayNode dataPoints = objectMapper.createArrayNode();

        while (parser.nextToken() != JsonToken.END_ARRAY) {
            if (parser.currentToken() == JsonToken.START_OBJECT) {
                ObjectNode point = processSinglePointStreaming(parser, startTime);
                if (point != null) {
                    dataPoints.add(point);
                }
            }
        }

        return dataPoints;
    }

    /**
     * 流式处理单个数据点
     */
    private static ObjectNode processSinglePointStreaming(JsonParser parser, String startTime) throws Exception {
        ObjectNode point = objectMapper.createObjectNode();
        point.put("time", startTime);

        double height = 0.0;
        double realValue = 0.0;

        while (parser.nextToken() != JsonToken.END_OBJECT) {
            String fieldName = parser.getCurrentName();

            if ("height".equals(fieldName)) {
                parser.nextToken();
                height = parser.getDoubleValue();
            } else if ("realValue".equals(fieldName)) {
                parser.nextToken();
                realValue = parser.getDoubleValue();
            }
        }

        point.put("height", height);
        point.put("realValue", realValue);
        return point;
    }

    /**
     * 验证JSON数据格式（优化版本）
     */
    public static boolean isValidLidarData(String jsonData) {
        if (jsonData == null || jsonData.length() < 50) {
            return false;
        }

        try {
            JsonNode data = objectMapper.readTree(jsonData);
            return data.has("header") && data.has("mainProduct");
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 获取产品名称列表（优化版本）
     */
    public static List<String> getProductNames(String jsonData) {
        if (!isValidLidarData(jsonData)) {
            return Collections.emptyList();
        }

        try {
            JsonNode data = objectMapper.readTree(jsonData);
            List<String> productNames = new ArrayList<>(5);

            // 添加主产品名称
            if (data.has("mainProduct")) {
                JsonNode mainProduct = data.get("mainProduct");
                if (mainProduct.has("productName")) {
                    productNames.add(mainProduct.get("productName").asText());
                }
            }

            // 添加附加产品名称
            if (data.has("additionalProducts")) {
                JsonNode additionalProducts = data.get("additionalProducts");
                Iterator<JsonNode> iterator = additionalProducts.elements();
                while (iterator.hasNext()) {
                    JsonNode product = iterator.next();
                    if (product.has("productName")) {
                        productNames.add(product.get("productName").asText());
                    }
                }
            }

            return productNames;

        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    /**
     * 简化的处理方法 - 最高性能版本
     */
    public static String processLidarDataSimple(String originalJson) {
        try {
            JsonNode originalData = objectMapper.readTree(originalJson);
            ArrayNode productsArray = objectMapper.createArrayNode();

            // 快速处理主产品
            if (originalData.has("mainProduct")) {
                JsonNode mainProduct = originalData.get("mainProduct");
                processProductQuick(mainProduct, originalData.get("header"), productsArray);
            }

            // 快速处理附加产品
            if (originalData.has("additionalProducts")) {
                JsonNode additionalProducts = originalData.get("additionalProducts");
                Iterator<JsonNode> iterator = additionalProducts.elements();
                while (iterator.hasNext()) {
                    processProductQuick(iterator.next(), originalData.get("header"), productsArray);
                }
            }

            ObjectNode result = objectMapper.createObjectNode();
            result.set("Products", productsArray);
            return objectMapper.writeValueAsString(result);

        } catch (Exception e) {
            return "{\"Products\":[]}";
        }
    }

    /**
     * 快速处理单个产品
     */
    private static void processProductQuick(JsonNode product, JsonNode header, ArrayNode productsArray) {
        try {
            if (!product.has("productName") || !product.has("dataPoints")) {
                return;
            }

            String productName = product.get("productName").asText();
            String startTime = header != null && header.has("startTimeReadable")
                    ? header.get("startTimeReadable").asText()
                    : "00:00:00";

            ObjectNode productObj = objectMapper.createObjectNode();
            productObj.put("productName", productName);

            ArrayNode dataPoints = objectMapper.createArrayNode();
            JsonNode originalPoints = product.get("dataPoints");

            if (originalPoints.isArray()) {
                Iterator<JsonNode> pointIterator = originalPoints.elements();
                while (pointIterator.hasNext()) {
                    JsonNode point = pointIterator.next();
                    ObjectNode newPoint = objectMapper.createObjectNode();
                    newPoint.put("time", startTime);
                    newPoint.put("height", point.has("height") ? point.get("height").asDouble() : 0.0);
                    newPoint.put("realValue", point.has("realValue") ? point.get("realValue").asDouble() : 0.0);
                    dataPoints.add(newPoint);
                }
            }

            productObj.set("dataPoints", dataPoints);
            productsArray.add(productObj);

        } catch (Exception e) {
            // 忽略单个产品处理失败
        }
    }
}