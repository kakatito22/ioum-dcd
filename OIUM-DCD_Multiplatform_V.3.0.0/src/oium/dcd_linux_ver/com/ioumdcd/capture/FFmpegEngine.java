package oium.dcd_linux_ver.com.ioumdcd.capture;

import oium.dcd_linux_ver.com.ioumdcd.config.AppConfig;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

public class FFmpegEngine {

    private final AppConfig config;
    private final CaptureListener listener;

    private Process captureProcess;
    private Thread readerThread;
    private volatile boolean running = false;

    // Variables para grabación dinámica en vivo desde Java -> FFmpeg
    private Process recordProcess;
    private Process audioRelayProcess;
    private Thread recordWriterThread;
    private Thread audioRelayThread;
    private BlockingQueue<BufferedImage> recordQueue;
    private volatile boolean recordingVideo = false;
    private volatile boolean audioMuted = false;
    private volatile BufferedImage latestFrame;
    private File currentVideoFile;
    private File audioFifoFile;

    public FFmpegEngine(AppConfig config, CaptureListener listener) {
        this.config = config;
        this.listener = listener;
    }

    public synchronized void start() {
        if (running) {
            return;
        }
        running = true;

        readerThread = new Thread(() -> {
            try {
                ProcessBuilder pb = new ProcessBuilder(buildCaptureCommand());
                pb.redirectErrorStream(false);
                captureProcess = pb.start();

                startStderrDrainThread(captureProcess.getErrorStream(), "Capture", false);
                readMjpegStream(captureProcess.getInputStream());

            } catch (Exception ex) {
                if (running && listener != null) {
                    listener.onCaptureError(ex.getMessage());
                }
            }
        }, "IOUM-DCD-CaptureThread");

        readerThread.setDaemon(true);
        readerThread.start();
    }

    public synchronized void stop() {
        if (recordingVideo) {
            stopRecording();
        }
        running = false;
        if (captureProcess != null && captureProcess.isAlive()) {
            captureProcess.destroyForcibly();
        }
        if (readerThread != null && readerThread.isAlive()) {
            readerThread.interrupt();
        }
    }

    public void setAudioMuted(boolean muted) {
        this.audioMuted = muted;
    }

    public boolean isAudioMuted() {
        return audioMuted;
    }

    public synchronized void startRecording(File outputFile, int initialWidth, int initialHeight) {
        if (recordingVideo) {
            return;
        }

        File parent = outputFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }

        this.currentVideoFile = outputFile;
        this.recordQueue = new LinkedBlockingQueue<>(30);
        this.recordingVideo = true;

        recordWriterThread = new Thread(() -> {
            try {
                boolean useAudio = canOpenConfiguredAudio();
                boolean useLinuxFifo = useAudio && !AppConfig.isWindows() && createLinuxAudioFifo();

                if (useLinuxFifo) {
                    startLinuxAudioRelayThread();
                }

                List<String> cmd = buildRecordCommand(outputFile, initialWidth, initialHeight, useAudio, useLinuxFifo);
                System.out.println("[IOUM-DCD] Iniciando grabación: " + String.join(" ", cmd));

                ProcessBuilder pb = new ProcessBuilder(cmd);
                pb.redirectErrorStream(false);
                recordProcess = pb.start();
                startStderrDrainThread(recordProcess.getErrorStream(), "Recorder", true);

                try (OutputStream ffmpegStdin = new BufferedOutputStream(recordProcess.getOutputStream(), 131072)) {
                    while (recordingVideo || !recordQueue.isEmpty()) {
                        BufferedImage frameToEncode = recordQueue.poll(100, TimeUnit.MILLISECONDS);
                        if (frameToEncode != null) {
                            ImageIO.write(frameToEncode, "jpg", ffmpegStdin);
                            ffmpegStdin.flush();
                        }
                    }
                }
            } catch (Exception ex) {
                System.err.println("[IOUM-DCD] Error en hilo de grabación: " + ex.getMessage());
            } finally {
                cleanupAudioRelay();
            }
        }, "IOUM-DCD-RecordWriterThread");

        recordWriterThread.setDaemon(true);
        recordWriterThread.start();
    }

    private boolean createLinuxAudioFifo() {
        try {
            File fifo = new File(System.getProperty("java.io.tmpdir"), "ioum_audio_" + System.nanoTime() + ".pcm");
            Process p = new ProcessBuilder("mkfifo", fifo.getAbsolutePath()).start();
            if (p.waitFor(2, TimeUnit.SECONDS) && p.exitValue() == 0) {
                this.audioFifoFile = fifo;
                return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private void startLinuxAudioRelayThread() {
        audioRelayThread = new Thread(() -> {
            List<String> micCmd = new ArrayList<>();
            micCmd.add(config.getFfmpegPath());
            appendAudioInputArgs(micCmd, config.getAudioDevice().trim());
            micCmd.addAll(Arrays.asList("-ac", "1", "-ar", "44100", "-f", "s16le", "pipe:1"));

            try {
                ProcessBuilder pb = new ProcessBuilder(micCmd);
                pb.redirectErrorStream(false);
                audioRelayProcess = pb.start();
                startStderrDrainThread(audioRelayProcess.getErrorStream(), "MicRelay", false);

                try (InputStream micIn = audioRelayProcess.getInputStream();
                     OutputStream fifoOut = new FileOutputStream(audioFifoFile)) {
                    byte[] buffer = new byte[4096];
                    int bytesRead;
                    while (recordingVideo && (bytesRead = micIn.read(buffer)) != -1) {
                        if (audioMuted) {
                            Arrays.fill(buffer, 0, bytesRead, (byte) 0);
                        }
                        fifoOut.write(buffer, 0, bytesRead);
                        fifoOut.flush();
                    }
                }
            } catch (Exception ignored) {
            }
        }, "IOUM-DCD-AudioRelayThread");
        audioRelayThread.setDaemon(true);
        audioRelayThread.start();
    }

    private void cleanupAudioRelay() {
        if (audioRelayProcess != null && audioRelayProcess.isAlive()) {
            audioRelayProcess.destroyForcibly();
        }
        if (audioFifoFile != null && audioFifoFile.exists()) {
            audioFifoFile.delete();
            audioFifoFile = null;
        }
    }

    private boolean canOpenConfiguredAudio() {
        String audioDev = config.getAudioDevice();
        if (!config.isRecordAudioEnabled() || audioDev == null || audioDev.trim().isEmpty()) {
            return false;
        }

        List<String> testCmd = new ArrayList<>();
        testCmd.add(config.getFfmpegPath());
        testCmd.add("-t");
        testCmd.add("0.1");
        appendAudioInputArgs(testCmd, audioDev.trim());
        testCmd.add("-f");
        testCmd.add("null");
        testCmd.add("-");

        try {
            ProcessBuilder pb = new ProcessBuilder(testCmd);
            pb.redirectErrorStream(true);
            Process p = pb.start();
            boolean finished = p.waitFor(2, TimeUnit.SECONDS);
            if (!finished) {
                p.destroyForcibly();
                return false;
            }
            if (p.exitValue() != 0) {
                System.err.println("[IOUM-DCD] Aviso: No se pudo abrir el micrófono (" + audioDev + "). Se grabará solo vídeo.");
                return false;
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void appendAudioInputArgs(List<String> cmd, String audioDev) {
        if (AppConfig.isWindows()) {
            cmd.add("-f");
            cmd.add("dshow");
            cmd.add("-i");
            cmd.add("audio=" + audioDev);
        } else if (audioDev.startsWith("alsa:")) {
            cmd.add("-f");
            cmd.add("alsa");
            cmd.add("-i");
            cmd.add(audioDev.substring("alsa:".length()));
        } else if (audioDev.startsWith("pulse:")) {
            cmd.add("-f");
            cmd.add("pulse");
            cmd.add("-i");
            cmd.add(audioDev.substring("pulse:".length()));
        } else {
            cmd.add("-f");
            cmd.add(audioDev.startsWith("plughw:") || audioDev.startsWith("hw:") ? "alsa" : "pulse");
            cmd.add("-i");
            cmd.add(audioDev);
        }
    }

    public synchronized File stopRecording() {
        if (!recordingVideo) {
            return null;
        }
        recordingVideo = false;
        cleanupAudioRelay();

        try {
            if (recordWriterThread != null) {
                recordWriterThread.join(3000);
            }
            if (recordProcess != null && recordProcess.isAlive()) {
                if (!recordProcess.waitFor(5, TimeUnit.SECONDS)) {
                    recordProcess.destroyForcibly();
                }
            }
        } catch (InterruptedException ignored) {
            if (recordProcess != null) {
                recordProcess.destroyForcibly();
            }
        }

        File savedFile = this.currentVideoFile;
        this.currentVideoFile = null;
        this.recordQueue = null;
        return savedFile;
    }

    public void submitProcessedFrameForRecording(BufferedImage processedFrame) {
        if (recordingVideo && recordQueue != null && processedFrame != null) {
            recordQueue.offer(processedFrame);
}
}
public boolean isRecording() {
return recordingVideo;
}
public BufferedImage getLatestFrame() {
return latestFrame;
}
private void startStderrDrainThread(InputStream errorStream, String tag, boolean logErrors) {
Thread stderrThread = new Thread(() -> {
try (BufferedReader br = new BufferedReader(new InputStreamReader(errorStream))) {
String line;
while ((line = br.readLine()) != null) {
if (logErrors) {
System.out.println("[FFmpeg-" + tag + "] " + line);
}
}
} catch (IOException ignored) {
}
}, "IOUM-DCD-Stderr-" + tag);
stderrThread.setDaemon(true);
stderrThread.start();
}
private void readMjpegStream(InputStream rawInput) throws IOException {
try (BufferedInputStream is = new BufferedInputStream(rawInput, 65536)) {
ByteArrayOutputStream frameBuffer = new ByteArrayOutputStream(262144);
int prev = -1;
int curr;
boolean readingJpeg = false;
long lastFpsTime = System.nanoTime();
int frameCount = 0;
while (running && (curr = is.read()) != -1) {
if (prev == 0xFF && curr == 0xD8) {
frameBuffer.reset();
frameBuffer.write(0xFF);
frameBuffer.write(0xD8);
readingJpeg = true;
} else if (readingJpeg) {
frameBuffer.write(curr);
if (prev == 0xFF && curr == 0xD9) {
readingJpeg = false;
BufferedImage img = ImageIO.read(new ByteArrayInputStream(frameBuffer.toByteArray()));
if (img != null) {
this.latestFrame = img;
frameCount++;
if (listener != null) {
listener.onFrameReceived(img, img.getWidth(), img.getHeight());
}
long now = System.nanoTime();
double elapsedSeconds = (now - lastFpsTime) / 1_000_000_000.0;
if (elapsedSeconds >= 1.0) {
if (listener != null) {
listener.onFpsUpdated(frameCount / elapsedSeconds);
}
frameCount = 0;
lastFpsTime = now;
}
}
}
}
prev = curr;
}
}
}
private List buildCaptureCommand() {
List cmd = new ArrayList<>();
cmd.add(config.getFfmpegPath());
cmd.add("-y");
if (AppConfig.isWindows()) {
cmd.add("-f");
cmd.add("dshow");
appendInputOptions(cmd);
cmd.add("-i");
cmd.add("video=" + config.getDeviceName());
} else {
cmd.add("-f");
cmd.add("v4l2");
appendInputOptions(cmd);
cmd.add("-i");
cmd.add(config.getDeviceName());
}
cmd.add("-map");
cmd.add("0:v");
String outputCodecs = config.getOutputCodecs();
if (outputCodecs != null && !outputCodecs.trim().isEmpty()) {
cmd.addAll(Arrays.asList(outputCodecs.trim().split("\s+")));
} else {
cmd.addAll(Arrays.asList("-f", "image2pipe", "-vcodec", "mjpeg", "-q:v", "5"));
}
cmd.add("pipe:1");
return cmd;
}
private void appendInputOptions(List cmd) {
String vcodec = config.getInputVcodec();
if (vcodec != null && !vcodec.trim().isEmpty()) {
cmd.add("-input_format");
cmd.add(vcodec.trim());
}
String size = config.getInputSize();
if (size != null && !size.trim().isEmpty()) {
cmd.add("-video_size");
cmd.add(size.trim());
}
String fps = config.getInputFps();
if (fps != null && !fps.trim().isEmpty()) {
cmd.add("-framerate");
cmd.add(fps.trim());
}
}
private List buildRecordCommand(File outputFile, int targetW, int targetH,
boolean includeAudio, boolean useLinuxFifo) {
int evenW = (targetW % 2 == 0) ? targetW : targetW + 1;
int evenH = (targetH % 2 == 0) ? targetH : targetH + 1;
String fps = (config.getInputFps() != null && !config.getInputFps().trim().isEmpty())
? config.getInputFps().trim()
: "30";
List cmd = new ArrayList<>();
cmd.add(config.getFfmpegPath());
cmd.add("-y");
// Entrada 0: Vídeo MJPEG procesado enviado desde Java por stdin
cmd.add("-f");
cmd.add("image2pipe");
cmd.add("-vcodec");
cmd.add("mjpeg");
cmd.add("-framerate");
cmd.add(fps);
cmd.add("-i");
cmd.add("pipe:0");
// Entrada 1 (opcional): Micrófono seleccionado
if (includeAudio) {
if (useLinuxFifo && audioFifoFile != null) {
cmd.addAll(Arrays.asList("-f", "s16le", "-ac", "1", "-ar", "44100", "-i", audioFifoFile.getAbsolutePath()));
} else {
appendAudioInputArgs(cmd, config.getAudioDevice().trim());
}
cmd.add("-map");
cmd.add("0:v:0");
cmd.add("-map");
cmd.add("1:a:0");
}
String vf = String.format("scale=%d:%d:force_original_aspect_ratio=decrease,pad=%d:%d:(ow-iw)/2:(oh-ih)/2:black",
evenW, evenH, evenW, evenH);
cmd.add("-vf");
cmd.add(vf);
cmd.add("-c:v");
cmd.add("libx264");
cmd.add("-preset");
cmd.add("ultrafast");
cmd.add("-tune");
cmd.add("zerolatency");
cmd.add("-pix_fmt");
cmd.add("yuv420p");
if (includeAudio) {
cmd.add("-c:a");
cmd.add("aac");
cmd.add("-b:a");
cmd.add("128k");
cmd.add("-shortest");
}
cmd.add(outputFile.getAbsolutePath());
return cmd;
}
}