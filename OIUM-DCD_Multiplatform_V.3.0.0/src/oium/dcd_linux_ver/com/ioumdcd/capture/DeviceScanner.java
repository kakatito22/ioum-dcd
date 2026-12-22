package oium.dcd_linux_ver.com.ioumdcd.capture;

import oium.dcd_linux_ver.com.ioumdcd.config.AppConfig;
import oium.dcd_linux_ver.com.ioumdcd.model.AudioDeviceOption;
import oium.dcd_linux_ver.com.ioumdcd.model.CaptureOption;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DeviceScanner {

    public List<String> getVideoDevices(String ffmpegPath) {
        if (AppConfig.isWindows()) {
            return getWindowsDevices(ffmpegPath, "video");
        } else {
            return getLinuxVideoDevices(ffmpegPath);
        }
    }

    public List<AudioDeviceOption> getAudioDevices(String ffmpegPath) {
        if (AppConfig.isWindows()) {
            List<AudioDeviceOption> list = new ArrayList<>();
            for (String dev : getWindowsDevices(ffmpegPath, "audio")) {
                list.add(new AudioDeviceOption(dev, dev));
            }
            return list;
        } else {
            return getLinuxAudioDevices();
        }
    }

    public List<CaptureOption> getDeviceOptions(String ffmpegPath, String deviceName) {
        if (AppConfig.isWindows()) {
            return getWindowsDeviceOptions(ffmpegPath, deviceName);
        } else {
            return getLinuxDeviceOptions(ffmpegPath, deviceName);
        }
    }

    // --- WINDOWS (DirectShow) ---
    private List<String> getWindowsDevices(String ffmpegPath, String type) {
        List<String> devices = new ArrayList<>();
        String output = executeTextCommand(ffmpegPath, "-list_devices", "true", "-f", "dshow", "-i", "dummy");
        Pattern pattern = Pattern.compile("\"([^\"]+)\"\\s*\\(" + Pattern.quote(type) + "\\)");
        Matcher matcher = pattern.matcher(output);

        while (matcher.find()) {
            String name = matcher.group(1);
            if (!devices.contains(name)) {
                devices.add(name);
            }
        }
        return devices;
    }

    private List<CaptureOption> getWindowsDeviceOptions(String ffmpegPath, String deviceName) {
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

    // --- LINUX (Video4Linux2 + ALSA / PulseAudio) ---
    private List<String> getLinuxVideoDevices(String ffmpegPath) {
        List<String> devices = new ArrayList<>();
        File devDir = new File("/dev");
        File[] videoNodes = devDir.listFiles((dir, name) -> name.matches("video\\d+"));

        if (videoNodes != null) {
            Arrays.sort(videoNodes, Comparator.comparingInt(f -> Integer.parseInt(f.getName().replace("video", ""))));
            for (File node : videoNodes) {
                String path = node.getAbsolutePath();
                String output = executeTextCommand(ffmpegPath, "-f", "v4l2", "-list_formats", "all", "-i", path);
                if (output.contains("Raw") || output.contains("Compressed")) {
                    devices.add(path);
                }
            }
        }
        return devices;
    }

    private List<AudioDeviceOption> getLinuxAudioDevices() {
        Map<String, AudioDeviceOption> options = new LinkedHashMap<>();

        // 1. Leer tarjetas reales directamente desde el kernel (/proc/asound/pcm)
        // Ejemplo de línea en /proc/asound/pcm:
        // 01-00: USB Audio : USB Audio : playback 1 : capture 1
        File pcmFile = new File("/proc/asound/pcm");
        if (pcmFile.exists()) {
            try {
                List<String> lines = java.nio.file.Files.readAllLines(pcmFile.toPath(), StandardCharsets.UTF_8);
                Pattern pcmPattern = Pattern.compile("^(\\d+)-(\\d+):\\s*([^:]+):\\s*([^:]+):.*capture\\s+\\d+");
                for (String line : lines) {
                    Matcher m = pcmPattern.matcher(line.trim());
                    if (m.find()) {
                        int cardNum = Integer.parseInt(m.group(1));
                        int devNum = Integer.parseInt(m.group(2));
                        String cardName = m.group(3).trim();
                        String devName = m.group(4).trim();

                        String id = "alsa:plughw:" + cardNum + "," + devNum;
                        String label = cardName.equalsIgnoreCase(devName)
                                ? String.format("%s (ALSA plughw:%d,%d)", cardName, cardNum, devNum)
                                : String.format("%s - %s (ALSA plughw:%d,%d)", cardName, devName, cardNum, devNum);
                        options.put(id, new AudioDeviceOption(label, id));
                    }
                }
            } catch (Exception ignored) {
            }
        }

        // 2. Comprobar si PulseAudio / pipewire-pulse está activo
        String pactlOut = executeTextCommand("pactl", "list", "short", "sources");
        boolean pulseRunning = false;
        for (String line : pactlOut.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.matches("^\\d+\\s+\\S+.*")) {
                pulseRunning = true;
                String[] parts = trimmed.split("\\s+");
                String sourceName = parts[1];
                if (!sourceName.endsWith(".monitor")) {
                    String id = "pulse:" + sourceName;
                    options.put(id, new AudioDeviceOption("PulseAudio — " + sourceName, id));
                }
            }
        }
        if (pulseRunning) {
            options.put("pulse:default", new AudioDeviceOption("PulseAudio — Predeterminado del sistema", "pulse:default"));
        }

        // 3. Opción genérica ALSA por defecto siempre disponible
        options.put("alsa:default", new AudioDeviceOption("ALSA — Predeterminado del sistema (default)", "alsa:default"));

        return new ArrayList<>(options.values());
    }

    private List<CaptureOption> getLinuxDeviceOptions(String ffmpegPath, String devicePath) {
        List<CaptureOption> options = new ArrayList<>();
        Set<String> uniqueKeys = new LinkedHashSet<>();
        String output = executeTextCommand(ffmpegPath, "-f", "v4l2", "-list_formats", "all", "-i", devicePath);

        Pattern linePattern = Pattern.compile("(?:Raw|Compressed)\\s*:\\s*(\\S+)\\s*:[^:]+:\\s*(.+)");
        Pattern resPattern = Pattern.compile("(\\d+x\\d+)");

        for (String line : output.split("\\R")) {
            Matcher lineMatcher = linePattern.matcher(line);
            if (lineMatcher.find()) {
                String codec = lineMatcher.group(1).trim();
                String sizesPart = lineMatcher.group(2);
                Matcher resMatcher = resPattern.matcher(sizesPart);

                while (resMatcher.find()) {
                    String size = resMatcher.group(1);
                    String fps = "30";
                    String key = codec + "|" + size + "|" + fps;
                    if (uniqueKeys.add(key)) {
                        String label = String.format("%s — %s @ %s FPS", codec.toUpperCase(), size, fps);
                        options.add(new CaptureOption(label, codec, size, fps));
                    }
                }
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
