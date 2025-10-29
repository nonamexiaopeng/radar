package com.radar.entity;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.util.Date;

public class VWPDataPoint {
    private int volumeStartTime; // 体扫开始时间
    private int height;          // 高度
    private int fitValid;        // 拟合有效性
    private float windDirection; // 风向
    private float windSpeed;     // 风速
    private float rms;           // 均方根

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date volumeStartTimeDate; // 体扫开始时间（Date格式）

    // 构造函数
    public VWPDataPoint() {}

    // Getter和Setter方法
    public int getVolumeStartTime() {
        return volumeStartTime;
    }

    public void setVolumeStartTime(int volumeStartTime) {
        this.volumeStartTime = volumeStartTime;
        this.volumeStartTimeDate = new Date(volumeStartTime * 1000L);
    }

    public int getHeight() {
        return height;
    }

    public void setHeight(int height) {
        this.height = height;
    }

    public int getFitValid() {
        return fitValid;
    }

    public void setFitValid(int fitValid) {
        this.fitValid = fitValid;
    }

    public float getWindDirection() {
        return windDirection;
    }

    public void setWindDirection(float windDirection) {
        this.windDirection = windDirection;
    }

    public float getWindSpeed() {
        return windSpeed;
    }

    public void setWindSpeed(float windSpeed) {
        this.windSpeed = windSpeed;
    }

    public float getRms() {
        return rms;
    }

    public void setRms(float rms) {
        this.rms = rms;
    }

    public Date getVolumeStartTimeDate() {
        return volumeStartTimeDate;
    }

    public void setVolumeStartTimeDate(Date volumeStartTimeDate) {
        this.volumeStartTimeDate = volumeStartTimeDate;
    }

    @Override
    public String toString() {
        return "VWPDataPoint{" +
                "volumeStartTime=" + volumeStartTime +
                ", height=" + height +
                ", fitValid=" + fitValid +
                ", windDirection=" + windDirection +
                ", windSpeed=" + windSpeed +
                ", rms=" + rms +
                '}';
    }
}