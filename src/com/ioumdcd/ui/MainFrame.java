package com.ioumdcd.ui;

import com.ioumdcd.capture.CaptureListener;
import com.ioumdcd.capture.DeviceScanner;
import com.ioumdcd.capture.FFmpegEngine;
import com.ioumdcd.config.AppConfig;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;

public class MainFrame extends JFrame implements CaptureListener {

    private final AppConfig config;
    private final DeviceScanner scanner;
    private final FFmpegEngine engine;

    private final JLabel viewerLabel = new JLabel("Iniciando captura...", SwingConstants.CENTER);
    private final JButton btnLatestCapture = new JButton("Sin capturas recientes");
    private final JLabel lblConnectionStatus = new JLabel(" ● Conectando...");
    private final JLabel lblResolution = new JLabel("Resolución: -- x --");
    private final JLabel lblRealFps = new JLabel("FPS: 0.0");

    private JMenu menuRecordVideo;
    private JMenuItem itemRecordVideo;
    private File latestCaptureFile;

    public MainFrame(AppConfig config) {
        super("IOUM-DCD | USB Microscope Capture Interface");
        this.config = config;
        this.scanner = new DeviceScanner();
        this.engine = new FFmpegEngine(config, this);

        setupUI();
        engine.start();
    }

    private void setupUI() {
        // Menu Bar
        JMenuBar menuBar = new JMenuBar();

        JMenu menuConfig = new JMenu("Configuración");
        JMenuItem itemSettings = new JMenuItem("Ajustes de captura...");
        itemSettings.addActionListener(e -> openSettingsDialog());

        JMenuItem itemRestart = new JMenuItem("Reiniciar señal");
        itemRestart.addActionListener(e -> restartCapture());

        JMenu menuScreenshot = new JMenu("Captura (PNG) (F12)");
        JMenuItem itemScreenshot = new JMenuItem("Tomar captura (PNG) (F12)");
        itemScreenshot.setAccelerator(KeyStroke.getKeyStroke("F12"));
        itemScreenshot.addActionListener(e -> saveScreenshot());

        menuRecordVideo = new JMenu("Iniciar grabación (MP4) (F9)");
        itemRecordVideo = new JMenuItem("Iniciar grabación (MP4) (F9)");
        itemRecordVideo.setAccelerator(KeyStroke.getKeyStroke("F9"));
        itemRecordVideo.addActionListener(e -> toggleVideoRecording());

        menuConfig.add(itemSettings);
        menuConfig.addSeparator();
        menuConfig.add(itemRestart);
        menuBar.add(menuConfig);
        menuScreenshot.add(itemScreenshot);
        menuScreenshot.addSeparator();
        menuRecordVideo.add(itemRecordVideo);
        menuBar.add(menuScreenshot);
        menuBar.add(menuRecordVideo);

        setJMenuBar(menuBar);

        // Video Viewer
        viewerLabel.setOpaque(true);
        viewerLabel.setBackground(Color.BLACK);
        viewerLabel.setForeground(Color.WHITE);
        JScrollPane scrollPane = new JScrollPane(viewerLabel);
        scrollPane.setBorder(null);
        scrollPane.getViewport().setBackground(Color.BLACK);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        scrollPane.getHorizontalScrollBar().setUnitIncrement(16);
        add(scrollPane, BorderLayout.CENTER);

        // Status Bar
        JPanel statusBar = new JPanel(new BorderLayout(15, 0));
        statusBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, Color.DARK_GRAY),
                BorderFactory.createEmptyBorder(4, 10, 4, 10)
        ));

        lblConnectionStatus.setForeground(new Color(200, 140, 0));

        btnLatestCapture.setFocusPainted(false);
        btnLatestCapture.setBorderPainted(false);
        btnLatestCapture.setContentAreaFilled(false);
        btnLatestCapture.setForeground(new Color(0, 102, 204));
        btnLatestCapture.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btnLatestCapture.setToolTipText("Haz clic para abrir la última captura o la carpeta de destino");
        btnLatestCapture.addActionListener(e -> openLatestCaptureOrFolder());

        JPanel rightStatusPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 15, 0));
        rightStatusPanel.add(lblResolution);
        rightStatusPanel.add(new JSeparator(SwingConstants.VERTICAL));
        rightStatusPanel.add(lblRealFps);

        statusBar.add(lblConnectionStatus, BorderLayout.WEST);
        statusBar.add(btnLatestCapture, BorderLayout.CENTER);
        statusBar.add(rightStatusPanel, BorderLayout.EAST);
        add(statusBar, BorderLayout.SOUTH);

        // Window Setup
        setExtendedState(MAXIMIZED_BOTH);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (engine.isRecording()) {
                    engine.stopRecording();
                } else {
                    engine.stop();
                }
                dispose();
                System.exit(0);
            }
        });
    }

    private void openSettingsDialog() {
        SettingsDialog dialog = new SettingsDialog(this, config, scanner);
        dialog.setVisible(true);
        if (dialog.isSaved()) {
            restartCapture();
        }
    }

    private void restartCapture() {
        engine.stop();
        viewerLabel.setIcon(null);
        viewerLabel.setText("Reiniciando captura...");
        lblConnectionStatus.setText(" ● Reiniciando señal...");
        lblConnectionStatus.setForeground(new Color(200, 140, 0));
        lblResolution.setText("Resolución: -- x --");
        lblRealFps.setText("FPS: 0.0");
        engine.start();
    }

    private void saveScreenshot() {
        BufferedImage frame = engine.getLatestFrame();
        if (frame == null) {
            JOptionPane.showMessageDialog(this, "No hay señal de vídeo activa para capturar.", "Aviso", JOptionPane.WARNING_MESSAGE);
            return;
        }

        File directory = getOrCreateCapturesDirectory();
        if (directory == null) {
            return;
        }

        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss_SSS").format(new Date());
        File destFile = new File(directory, "captura_" + timestamp + ".png");

        try {
            ImageIO.write(frame, "png", destFile);
            this.latestCaptureFile = destFile;
            btnLatestCapture.setText("Última captura: " + destFile.getName() + " (Abrir)");
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Error al guardar la captura: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void toggleVideoRecording() {
        if (!engine.isRecording()) {
            File directory = getOrCreateCapturesDirectory();
            if (directory == null) {
                return;
            }

            String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
            File videoFile = new File(directory, "grabacion_" + timestamp + ".mp4");

            menuRecordVideo.setText("Detener grabación (MP4) (F9)");
            itemRecordVideo.setText("Detener grabación (MP4) (F9)");
            lblConnectionStatus.setText(" ● [REC] Grabando (MP4) (" + config.getDeviceName() + ")");
            lblConnectionStatus.setForeground(Color.RED);
            engine.startRecording(videoFile);
        } else {
            File savedVideo = engine.stopRecording();
            menuRecordVideo.setText("Iniciar grabación (MP4) (F9)");
            itemRecordVideo.setText("Iniciar grabación (MP4) (F9)");
            lblConnectionStatus.setText(" ● Conectado (" + config.getDeviceName() + ")");
            lblConnectionStatus.setForeground(new Color(0, 150, 0));

            if (savedVideo != null && savedVideo.exists()) {
                this.latestCaptureFile = savedVideo;
                btnLatestCapture.setText("Último vídeo: " + savedVideo.getName() + " (Abrir)");
            }
        }
    }

    private File getOrCreateCapturesDirectory() {
        String folderPath = config.getCapturesFolder();
        File directory = new File(folderPath);
        if (!directory.exists() && !directory.mkdirs()) {
            JOptionPane.showMessageDialog(this, "No se pudo crear la carpeta:\n" + folderPath, "Error", JOptionPane.ERROR_MESSAGE);
            return null;
        }
        return directory;
    }

    private void openLatestCaptureOrFolder() {
        try {
            if (latestCaptureFile != null && latestCaptureFile.exists()) {
                Desktop.getDesktop().open(latestCaptureFile);
            } else {
                File folder = getOrCreateCapturesDirectory();
                if (folder != null) {
                    Desktop.getDesktop().open(folder);
                }
            }
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "No se pudo abrir: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    // --- CaptureListener Callbacks ---
    @Override
    public void onFrameReceived(BufferedImage frame, int width, int height) {
        SwingUtilities.invokeLater(() -> {
            boolean sizeChanged = (viewerLabel.getIcon() == null)
                    || (viewerLabel.getIcon().getIconWidth() != width)
                    || (viewerLabel.getIcon().getIconHeight() != height);

            viewerLabel.setText(null);
            viewerLabel.setIcon(new ImageIcon(frame));

            if (sizeChanged) {
                viewerLabel.setPreferredSize(new Dimension(width, height));
                viewerLabel.revalidate();
                lblResolution.setText("Resolución: " + width + " x " + height);

                if (engine.isRecording()) {
                    lblConnectionStatus.setText(" ● [REC] Grabando (MP4) (" + config.getDeviceName() + ")");
                    lblConnectionStatus.setForeground(Color.RED);
                } else {
                    lblConnectionStatus.setText(" ● Conectado (" + config.getDeviceName() + ")");
                    lblConnectionStatus.setForeground(new Color(0, 150, 0));
                }
            }
        });
    }

    @Override
    public void onFpsUpdated(double fps) {
        SwingUtilities.invokeLater(() -> lblRealFps.setText(String.format("FPS: %.1f", fps)));
    }

    @Override
    public void onCaptureError(String errorMessage) {
        SwingUtilities.invokeLater(() -> {
            viewerLabel.setText("Error en captura: " + errorMessage);
            lblConnectionStatus.setText(" ● Error de señal");
            lblConnectionStatus.setForeground(Color.RED);
        });
    }

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
        }

        SwingUtilities.invokeLater(() -> {
            AppConfig config = new AppConfig();
            MainFrame frame = new MainFrame(config);
            frame.setVisible(true);
        });
    }
}
