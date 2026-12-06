package com.ioumdcd.config;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Properties;

public class AppConfig {
    private static final String CONFIG_FILE = "config.properties";
    private final Properties properties = new Properties();

    public AppConfig() {
        load();
    }

    public void load() {
        File file = new File(CONFIG_FILE);
        if (file.exists()) {
            try (FileInputStream fis = new FileInputStream(file)) {
                properties.load(fis);
            } catch (IOException ignored) {
            }
        }
        properties.putIfAbsent("executable.path", "C:\\ffmpeg\\bin\\ffmpeg.exe");
        properties.putIfAbsent("device.name", "USB Video");
        properties.putIfAbsent("input.vcodec", "");
        properties.putIfAbsent("input.size", "");
        properties.putIfAbsent("input.fps", "");
        properties.putIfAbsent("output.codecs", "-f image2pipe -vcodec mjpeg -q:v 5");
        properties.putIfAbsent("captures.folder", new File("capturas").getAbsolutePath());
        save();
    }

    public void save() {
        try (FileOutputStream fos = new FileOutputStream(CONFIG_FILE)) {
            properties.store(fos, "IOUM-DCD Configuration");
        } catch (IOException e) {
            throw new RuntimeException("Error saving configuration: " + e.getMessage(), e);
        }
    }

    public String getFfmpegPath() {
        return properties.getProperty("executable.path", "C:\\ffmpeg\\bin\\ffmpeg.exe");
    }

    public void setFfmpegPath(String path) {
        properties.setProperty("executable.path", path);
    }

    public String getDeviceName() {
        return properties.getProperty("device.name", "USB Video");
    }

    public void setDeviceName(String name) {
        properties.setProperty("device.name", name);
    }

    public String getInputVcodec() {
        return properties.getProperty("input.vcodec", "");
    }

    public void setInputVcodec(String vcodec) {
        properties.setProperty("input.vcodec", vcodec);
    }

    public String getInputSize() {
        return properties.getProperty("input.size", "");
    }

    public void setInputSize(String size) {
        properties.setProperty("input.size", size);
    }

    public String getInputFps() {
        return properties.getProperty("input.fps", "");
    }

    public void setInputFps(String fps) {
        properties.setProperty("input.fps", fps);
    }

    public String getOutputCodecs() {
        return properties.getProperty("output.codecs", "-f image2pipe -vcodec mjpeg -q:v 5");
    }

    public void setOutputCodecs(String codecs) {
        properties.setProperty("output.codecs", codecs);
    }

    public String getCapturesFolder() {
        return properties.getProperty("captures.folder", new File("capturas").getAbsolutePath());
    }

    public void setCapturesFolder(String folder) {
        properties.setProperty("captures.folder", folder);
    }
}
