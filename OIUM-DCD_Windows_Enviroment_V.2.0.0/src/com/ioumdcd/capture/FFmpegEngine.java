package com.ioumdcd.capture;

import com.ioumdcd.config.AppConfig;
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
    private Thread recordWriterThread;
    private BlockingQueue<BufferedImage> recordQueue;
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
                ProcessBuilder pb = new ProcessBuilder(buildCaptureCommand());
                pb.redirectErrorStream(false);
                captureProcess = pb.start();

                startStderrDrainThread(captureProcess.getErrorStream(), "Capture");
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

    public synchronized void startRecording(File outputFile, int initialWidth, int initialHeight) {
        if (recordingVideo) {
            return;
        }

        this.currentVideoFile = outputFile;
        this.recordQueue = new LinkedBlockingQueue<>(30); // Buffer de hasta 30 frames para no frenar la UI
        this.recordingVideo = true;

        recordWriterThread = new Thread(() -> {
            try {
                ProcessBuilder pb = new ProcessBuilder(buildRecordCommand(outputFile, initialWidth, initialHeight));
                pb.redirectErrorStream(false);
                recordProcess = pb.start();
                startStderrDrainThread(recordProcess.getErrorStream(), "Recorder");

                try (OutputStream ffmpegStdin = new BufferedOutputStream(recordProcess.getOutputStream(), 131072)) {
                    while (recordingVideo || !recordQueue.isEmpty()) {
                        BufferedImage frameToEncode = recordQueue.poll(100, TimeUnit.MILLISECONDS);
                        if (frameToEncode != null) {
                            ImageIO.write(frameToEncode, "jpg", ffmpegStdin);
                            ffmpegStdin.flush();
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }, "IOUM-DCD-RecordWriterThread");

        recordWriterThread.setDaemon(true);
        recordWriterThread.start();
    }

    public synchronized File stopRecording() {
        if (!recordingVideo) {
            return null;
        }
        recordingVideo = false;

        try {
            if (recordWriterThread != null) {
                recordWriterThread.join(2000);
            }
            if (recordProcess != null && recordProcess.isAlive()) {
                if (!recordProcess.waitFor(3, TimeUnit.SECONDS)) {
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

    /**
     * Llamado desde MainFrame con cada fotograma YA procesado (rotado, con
     * brillo, etc.)
     */
    public void submitProcessedFrameForRecording(BufferedImage processedFrame) {
        if (recordingVideo && recordQueue != null && processedFrame != null) {
            recordQueue.offer(processedFrame); // No bloquea si la cola está llena
        }
    }

    public boolean isRecording() {
        return recordingVideo;
    }

    public BufferedImage getLatestFrame() {
        return latestFrame;
    }

    private void startStderrDrainThread(InputStream errorStream, String tag) {
        Thread stderrThread = new Thread(() -> {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(errorStream))) {
                String line;
                while ((line = br.readLine()) != null) {
                    // Descomentar para depuración:
                    // System.out.println("[FFmpeg-" + tag + "] " + line);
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

    private List<String> buildCaptureCommand() {
        List<String> cmd = new ArrayList<>();
        cmd.add(config.getFfmpegPath());
        cmd.add("-y");
        cmd.add("-f");
        cmd.add("dshow");
        cmd.add("-i");
        cmd.add("video=" + config.getDeviceName());

        cmd.add("-map");
        cmd.add("0:v");
        String outputCodecs = config.getOutputCodecs();
        if (outputCodecs != null && !outputCodecs.trim().isEmpty()) {
            cmd.addAll(Arrays.asList(outputCodecs.trim().split("\\s+")));
        } else {
            cmd.addAll(Arrays.asList("-f", "image2pipe", "-vcodec", "mjpeg", "-q:v", "5"));
        }
        cmd.add("pipe:1");
        return cmd;
    }

    private List<String> buildRecordCommand(File outputFile, int targetW, int targetH) {
        // Asegurar dimensiones pares (requisito obligatorio del códec H.264 / yuv420p)
        int evenW = (targetW % 2 == 0) ? targetW : targetW + 1;
        int evenH = (targetH % 2 == 0) ? targetH : targetH + 1;

        List<String> cmd = new ArrayList<>();
        cmd.add(config.getFfmpegPath());
        cmd.add("-y");
        cmd.add("-f");
        cmd.add("image2pipe");
        cmd.add("-vcodec");
        cmd.add("mjpeg");
        cmd.add("-i");
        cmd.add("pipe:0");

        // Filtro inteligente: adapta cualquier rotación en vivo (90°, 180°, 270°) dentro del lienzo inicial sin romper el MP4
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
        cmd.add(outputFile.getAbsolutePath());
        return cmd;
    }
}
