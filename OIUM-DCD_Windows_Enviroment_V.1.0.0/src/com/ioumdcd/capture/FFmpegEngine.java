package com.ioumdcd.capture;

import com.ioumdcd.config.AppConfig;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class FFmpegEngine {

    private final AppConfig config;
    private final CaptureListener listener;

    private Process captureProcess;
    private Thread readerThread;
    private volatile boolean running = false;
    private volatile boolean recordingVideo = false;
    private volatile BufferedImage latestFrame;
    private File currentVideoFile;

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
                ProcessBuilder pb = new ProcessBuilder(buildCommand());
                pb.redirectErrorStream(false);
                captureProcess = pb.start();

                startStderrDrainThread(captureProcess.getErrorStream());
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
        running = false;
        if (captureProcess != null && captureProcess.isAlive()) {
            captureProcess.destroyForcibly();
        }
        if (readerThread != null && readerThread.isAlive()) {
            readerThread.interrupt();
        }
    }

    public synchronized void startRecording(File outputFile) {
        stop();
        this.currentVideoFile = outputFile;
        this.recordingVideo = true;
        start();
    }

    public synchronized File stopRecording() {
        running = false;
        if (captureProcess != null && captureProcess.isAlive()) {
            try {
                OutputStream os = captureProcess.getOutputStream();
                os.write('q');
                os.flush();
                if (!captureProcess.waitFor(3, TimeUnit.SECONDS)) {
                    captureProcess.destroyForcibly();
                }
            } catch (Exception e) {
                captureProcess.destroyForcibly();
            }
        }
        File savedFile = this.currentVideoFile;
        this.recordingVideo = false;
        this.currentVideoFile = null;
        start();
        return savedFile;
    }

    public boolean isRecording() {
        return recordingVideo;
    }

    public BufferedImage getLatestFrame() {
        return latestFrame;
    }

    private void startStderrDrainThread(InputStream errorStream) {
        Thread stderrThread = new Thread(() -> {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(errorStream))) {
                while (br.readLine() != null) {
                    // Drain stderr to prevent FFmpeg process deadlock
                }
            } catch (IOException ignored) {
            }
        }, "IOUM-DCD-StderrThread");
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

    private List<String> buildCommand() {
        List<String> cmd = new ArrayList<>();
        cmd.add(config.getFfmpegPath());
        cmd.add("-y");
        cmd.add("-f");
        cmd.add("dshow");
        cmd.add("-i");
        cmd.add("video=" + config.getDeviceName());

        // Output 1: Live MJPEG stream to Java via stdout
        cmd.add("-map");
        cmd.add("0:v");
        String outputCodecs = config.getOutputCodecs();
        if (!outputCodecs.isEmpty()) {
            cmd.addAll(Arrays.asList(outputCodecs.split("\\s+")));
        }
        cmd.add("pipe:1");

        // Output 2: MP4 file recording
        if (recordingVideo && currentVideoFile != null) {
            cmd.add("-map");
            cmd.add("0:v");

            String size = config.getInputSize();
            String fps = config.getInputFps();

            if (!size.isEmpty()) {
                cmd.add("-vf");
                cmd.add("scale=" + size.replace("x", ":"));
            }
            if (!fps.isEmpty()) {
                cmd.add("-r");
                cmd.add(fps);
            }

            cmd.add("-c:v");
            cmd.add("libx264");
            cmd.add("-preset");
            cmd.add("ultrafast");
            cmd.add("-tune");
            cmd.add("zerolatency");
            cmd.add("-pix_fmt");
            cmd.add("yuv420p");
            cmd.add(currentVideoFile.getAbsolutePath());
        }

        return cmd;
    }
}
