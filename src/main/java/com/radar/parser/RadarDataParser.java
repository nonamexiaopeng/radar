package com.radar.parser;

import com.radar.entity.VWPDataPoint;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

public class RadarDataParser {
    private ByteBuffer buffer;
    private ByteOrder byteOrder = ByteOrder.LITTLE_ENDIAN;

    public RadarDataParser(byte[] data) {
        buffer = ByteBuffer.wrap(data);
        buffer.order(byteOrder);
    }

    // 读取VWP产品数据
    public List<VWPDataPoint> parseVWPProduct() {
        List<VWPDataPoint> vwpData = new ArrayList<>();

        try {
            // 跳过通用头块 (32字节)
            buffer.position(32);

            // 跳过站点配置块 (128字节)
            buffer.position(buffer.position() + 128);

            // 读取任务配置块
            // 跳过任务名称 (32字节)
            buffer.position(buffer.position() + 32);

            // 跳过任务描述 (128字节)
            buffer.position(buffer.position() + 128);

            // 读取极化方式 (4字节)
            buffer.getInt();

            // 读取扫描任务类型 (4字节)
            buffer.getInt();

            // 跳过脉冲宽度 (4字节)
            buffer.position(buffer.position() + 4);

            // 跳过扫描开始时间 (4字节)
            buffer.position(buffer.position() + 4);

            // 读取扫描层数 (4字节)
            int cutNumber = buffer.getInt();

            // 计算已读取的字节数: 32+128+4+4+4+4+4 = 180字节
            // 任务配置块总共256字节，还需要跳过76字节
            int remainingTaskConfigBytes = 256 - 180;
            buffer.position(buffer.position() + remainingTaskConfigBytes);

            // 扫描配置块的大小通常与扫描层数相关
            int scanConfigSize = 256;
            buffer.position(buffer.position() + scanConfigSize * cutNumber);

            // 跳过产品头信息块 (128字节)
            buffer.position(buffer.position() + 128);

            // 解析产品参数块 (64字节)
            int productLayerNumber = buffer.getInt();

            // 跳过产品参数块的剩余部分 (64-4=60字节)
            buffer.position(buffer.position() + 60);

            // 读取VWP头块
            float nyquistVelocity = buffer.getFloat(); // 奈奎斯特速度
            int numberOfVolumes = buffer.getInt();     // 体扫个数
            float maxWindSpeed = buffer.getFloat();    // 风速最大值
            float maxWindDirection = buffer.getFloat(); // 风速最大值的风向
            float maxWindHeight = buffer.getFloat();   // 风速最大值的高度

            // 跳过保留字段
            buffer.position(buffer.position() + 12);

            // 读取VWP数据块
            for (int i = 0; i < productLayerNumber; i++) {
                VWPDataPoint dataPoint = new VWPDataPoint();

                dataPoint.setVolumeStartTime(buffer.getInt()); // 体扫开始时间
                dataPoint.setHeight(buffer.getInt());          // 高度
                dataPoint.setFitValid(buffer.getInt());        // 拟合有效性
                dataPoint.setWindDirection(buffer.getFloat()); // 风向
                dataPoint.setWindSpeed(buffer.getFloat());     // 风速
                dataPoint.setRms(buffer.getFloat());           // 均方根

                // 跳过保留字段
                buffer.position(buffer.position() + 8);

                if (dataPoint.getFitValid() == 1) { // 只添加有效数据
                    vwpData.add(dataPoint);
                }
            }

        } catch (Exception e) {
            throw new RuntimeException("解析VWP数据时出错: " + e.getMessage(), e);
        }

        return vwpData;
    }
}