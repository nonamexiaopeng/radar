package com.radar.entity;

// 风廓线数据实体类（高度、风向、风速）
public class WindData {
    private int height;       // 高度（米）
    private double windDir;   // 风向（度）
    private double windSpeed; // 风速（米/秒）

    public WindData(int height, double windDir, double windSpeed) {
        this.height = height;
        this.windDir = windDir;
        this.windSpeed = windSpeed;
    }

    // Getter和Setter
    public int getHeight() { return height; }
    public void setHeight(int height) { this.height = height; }

    public double getWindDir() { return windDir; }
    public void setWindDir(double windDir) { this.windDir = windDir; }

    public double getWindSpeed() { return windSpeed; }
    public void setWindSpeed(double windSpeed) { this.windSpeed = windSpeed; }

    @Override
    public String toString() {
        return String.format("高度: %d米, 风向: %.1f°, 风速: %.1f m/s",
                height, windDir, windSpeed);
    }
}