package com.radar.util;

import com.radar.entity.STData;
import org.springframework.stereotype.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class JsonFieldCleaner {

    /**
     * 解析CSV中的JSON字符串并转换为SoilDataExtension对象
     */
    public STData.SoilDataExtension parseSoilDataExtension(String csvJsonValue) {
        if (csvJsonValue == null || csvJsonValue.trim().isEmpty()) {
            return null;
        }

        String jsonString = cleanJsonFromCsv(csvJsonValue);
        return parseJsonToSoilDataExtension(jsonString);
    }

    /**
     * 清理CSV中的JSON格式
     */
    private String cleanJsonFromCsv(String csvJsonValue) {
        if (csvJsonValue == null || csvJsonValue.trim().isEmpty()) {
            return "{}";
        }

        String result = csvJsonValue.trim();

        // 1. 移除外层引号
        if (result.startsWith("\"") && result.endsWith("\"")) {
            result = result.substring(1, result.length() - 1);
        }

        // 2. 修复CSV双引号转义
        result = result.replace("\"\"", "\"");

        // 3. 使用正则提取所有dustData对象并重建
        result = rebuildJsonManually(result);


        return result;
    }

    private String rebuildJsonManually(String brokenJson) {
        // 匹配每个dustData对象
        Pattern pattern = Pattern.compile("\\{\"height\":(\\d+\\.?\\d*)\",([^}]*)\\}");
        Matcher matcher = pattern.matcher(brokenJson);

        StringBuilder jsonBuilder = new StringBuilder();
        jsonBuilder.append("{\"dustDatas\":[");

        boolean first = true;
        while (matcher.find()) {
            if (!first) {
                jsonBuilder.append(",");
            }

            String height = matcher.group(1);
            String properties = matcher.group(2);

            // 修复属性格式：w_1min:0.0 -> "w_1min":0.0
            String fixedProperties = properties.replaceAll("([a-zA-Z_][a-zA-Z0-9_]*):", "\"$1\":");

            jsonBuilder.append("{\"height\":").append(height).append(",").append(fixedProperties).append("}");
            first = false;
        }

        jsonBuilder.append("]}");

        return jsonBuilder.toString();
    }

    /**
     * 将JSON字符串解析为SoilDataExtension对象
     */
    private STData.SoilDataExtension parseJsonToSoilDataExtension(String jsonString) {
        try {
            // 这里可以使用Jackson ObjectMapper来解析，或者手动解析
            // 为了简单起见，这里使用手动解析的方式
            return manualParseSoilDataExtension(jsonString);
        } catch (Exception e) {
            System.err.println("解析土壤数据扩展组失败: " + e.getMessage());
            return null;
        }
    }

    /**
     * 手动解析土壤数据扩展组
     */
    private STData.SoilDataExtension manualParseSoilDataExtension(String jsonString) {
        STData.SoilDataExtension extension = new STData.SoilDataExtension();
        List<STData.DustData> dustDataList = new ArrayList<>();

        // 简单的解析逻辑，实际使用时建议使用Jackson ObjectMapper
        // 这里根据您的JSON格式进行解析
        Pattern dustPattern = Pattern.compile("\\{\"height\":(\\d+\\.?\\d*),\"w_1min\":(\\d+\\.?\\d*),\"w_1h\":(\\d+\\.?\\d*),\"w_1d\":(\\d+\\.?\\d*),\"w_total\":(\\d+\\.?\\d*)\\}");
        Matcher dustMatcher = dustPattern.matcher(jsonString);

        while (dustMatcher.find()) {
            STData.DustData dustData = new STData.DustData();
            dustData.setHeight(Double.parseDouble(dustMatcher.group(1)));
            dustData.setW1min(Double.parseDouble(dustMatcher.group(2)));
            dustData.setW1h(Double.parseDouble(dustMatcher.group(3)));
            dustData.setW1d(Double.parseDouble(dustMatcher.group(4)));
            dustData.setWTotal(Double.parseDouble(dustMatcher.group(5)));
            dustDataList.add(dustData);
        }

        extension.setDustDatas(dustDataList.toArray(new STData.DustData[0]));
        return extension;
    }
}