package com.ioumdcd.capture;

import com.ioumdcd.model.CaptureOption;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DeviceScanner {

    public List<String> getVideoDevices(String ffmpegPath) {
        List<String> devices = new ArrayList<>();
        String output = executeTextCommand(ffmpegPath, "-list_devices", "true", "-f", "dshow", "-i", "dummy");
        Pattern pattern = Pattern.compile("\"([^\"]+)\"\\s*\\(video\\)");
        Matcher matcher = pattern.matcher(output);

        while (matcher.find()) {
            String name = matcher.group(1);
            if (!devices.contains(name)) {
                devices.add(name);
            }
        }
        return devices;
    }

    public List<CaptureOption> getDeviceOptions(String ffmpegPath, String deviceName) {
        List<CaptureOption> options = new ArrayList<>();
        Set<String> uniqueKeys = new LinkedHashSet<>();
        String output = executeTextCommand(ffmpegPath, "-list_options", "true", "-f", "dshow", "-i", "video=" + deviceName);

        Pattern pattern = Pattern.compile("(?:vcodec|pixel_format)=(\\S+).*?min s=(\\d+x\\d+) fps=([\\d.]+)");
        Matcher matcher = pattern.matcher(output);

        while (matcher.find()) {
            String codec = matcher.group(1);
            String size = matcher.group(2);
            String fpsRaw = matcher.group(3);
            String fps = fpsRaw.contains(".") ? String.valueOf((int) Math.round(Double.parseDouble(fpsRaw))) : fpsRaw;

            String key = codec + "|" + size + "|" + fps;
            if (uniqueKeys.add(key)) {
                String label = String.format("%s — %s @ %s FPS", codec.toUpperCase(), size, fps);
                options.add(new CaptureOption(label, codec, size, fps));
            }
        }
        return options;
    }

    private String executeTextCommand(String... command) {
        StringBuilder sb = new StringBuilder();
        try {
            ProcessBuilder pb = new ProcessBuilder(command);
            pb.redirectErrorStream(true);
            Process process = pb.start();

            try (BufferedReader br = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line).append("\n");
                }
            }
            process.waitFor();
        } catch (Exception ignored) {
        }
        return sb.toString();
    }
}
