package oium.dcd_linux_ver.com.ioumdcd.config;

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

    public static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    private static String getDefaultFfmpegPath() {
        return isWindows() ? "C:\\ffmpeg\\bin\\ffmpeg.exe" : "ffmpeg";
    }

    private static String getDefaultDeviceName() {
        return isWindows() ? "USB Video" : "/dev/video0";
    }

    private static String getDefaultAudioDevice() {
        return isWindows() ? "" : "alsa:default";
    }

    public void load() {
        File file = new File(CONFIG_FILE);
        if (file.exists()) {
            try (FileInputStream fis = new FileInputStream(file)) {
                properties.load(fis);
            } catch (IOException ignored) {
            }
        }

        if (!isWindows()) {
            String currentExe = properties.getProperty("executable.path", "");
            if (currentExe.endsWith(".exe") || currentExe.contains("\\")) {
                properties.setProperty("executable.path", "ffmpeg");
            }
            String currentDev = properties.getProperty("device.name", "");
            if (!currentDev.isEmpty() && !currentDev.startsWith("/dev/video")) {
                properties.setProperty("device.name", "/dev/video0");
            }
        }
        properties.putIfAbsent("report.includeTechnician", "true");
        properties.putIfAbsent("report.technicianName", System.getProperty("user.name", ""));
        properties.putIfAbsent("executable.path", getDefaultFfmpegPath());
        properties.putIfAbsent("device.name", getDefaultDeviceName());
        properties.putIfAbsent("input.vcodec", "");
        properties.putIfAbsent("input.size", "");
        properties.putIfAbsent("input.fps", "");
        properties.putIfAbsent("output.codecs", "-f image2pipe -vcodec mjpeg -q:v 5");
        properties.putIfAbsent("captures.folder", new File("capturas").getAbsolutePath());
        properties.putIfAbsent("calibration.pixelsPerMm", "0.0");
        properties.putIfAbsent("calibration.unit", "mm");
        properties.putIfAbsent("record.audio.enabled", "false");
        properties.putIfAbsent("audio.device", getDefaultAudioDevice());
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
        return properties.getProperty("executable.path", getDefaultFfmpegPath());
    }

    public void setFfmpegPath(String path) {
        properties.setProperty("executable.path", path);
    }

    public String getDeviceName() {
        return properties.getProperty("device.name", getDefaultDeviceName());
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

    public double getPixelsPerMm() {
        try {
            return Double.parseDouble(properties.getProperty("calibration.pixelsPerMm", "0.0"));
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    public void setPixelsPerMm(double pixelsPerMm) {
        properties.setProperty("calibration.pixelsPerMm", String.valueOf(pixelsPerMm));
    }

    public String getCalibrationUnit() {
        return properties.getProperty("calibration.unit", "mm");
    }

    public void setCalibrationUnit(String unit) {
        properties.setProperty("calibration.unit", unit);
    }

    public boolean isRecordAudioEnabled() {
        return Boolean.parseBoolean(properties.getProperty("record.audio.enabled", "false"));
    }

    public void setRecordAudioEnabled(boolean enabled) {
        properties.setProperty("record.audio.enabled", String.valueOf(enabled));
    }

    public String getAudioDevice() {
        return properties.getProperty("audio.device", getDefaultAudioDevice());
    }

    public void setAudioDevice(String audioDevice) {
        properties.setProperty("audio.device", audioDevice);
    }

    public boolean isIncludeTechnicianInReports() {
        return Boolean.parseBoolean(properties.getProperty("report.includeTechnician", "true"));
    }

    public void setIncludeTechnicianInReports(boolean include) {
        properties.setProperty("report.includeTechnician", String.valueOf(include));
    }

    public String getReportTechnicianName() {
        return properties.getProperty("report.technicianName", System.getProperty("user.name", ""));
    }

    public void setReportTechnicianName(String name) {
        properties.setProperty("report.technicianName", name != null ? name : "");
    }

}
