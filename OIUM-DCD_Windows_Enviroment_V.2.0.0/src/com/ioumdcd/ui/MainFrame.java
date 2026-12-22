package com.ioumdcd.ui;

import com.ioumdcd.capture.CaptureListener;
import com.ioumdcd.capture.DeviceScanner;
import com.ioumdcd.capture.FFmpegEngine;
import com.ioumdcd.config.AppConfig;
import com.ioumdcd.processing.ImageProcessor;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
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
    private final ImageProcessor imageProcessor = new ImageProcessor();
//    private final ImageControlsPanel controlsPanel = new ImageControlsPanel(imageProcessor);
    private final ImageControlsPanel controlsPanel;

    private final JLabel viewerLabel = new JLabel("Iniciando captura...", SwingConstants.CENTER);
    private final JButton btnLatestCapture = new JButton("Sin capturas recientes");
    private final JLabel lblConnectionStatus = new JLabel(" ● Conectando...");
    private final JLabel lblResolution = new JLabel("Resolución: -- x --");
    private final JLabel lblRealFps = new JLabel("FPS: 0.0");

    private JMenuItem itemRecordVideo;
    private JCheckBoxMenuItem chkMenuCrosshair;
    private File latestCaptureFile;
    private volatile BufferedImage latestProcessedFrame;

    public MainFrame(AppConfig config) {
        super("IOUM-DCD | USB Microscope Capture Interface");
        this.config = config;
        this.scanner = new DeviceScanner();
        this.controlsPanel = new ImageControlsPanel(imageProcessor, config);
        this.engine = new FFmpegEngine(config, this);

        setupUI();
        engine.start(); // <--- SIEMPRE debe ser la última línea del constructor
    }

    private void setupUI() {

        MouseAdapter rulerMouseAdapter = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (!imageProcessor.getMeasurementTool().isEnabled()) {
                    return;
                }

                if (SwingUtilities.isLeftMouseButton(e)) {
                    Point imgPoint = translateLabelToImagePoint(e.getPoint());
                    if (imgPoint != null) {
                        imageProcessor.getMeasurementTool().setStartPoint(imgPoint, imageProcessor.getZoom());
                    }
                } else if (SwingUtilities.isRightMouseButton(e)) {
                    imageProcessor.getMeasurementTool().clear();
                }
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (imageProcessor.getMeasurementTool().isEnabled() && SwingUtilities.isLeftMouseButton(e)) {
                    Point imgPoint = translateLabelToImagePoint(e.getPoint());
                    if (imgPoint != null) {
                        imageProcessor.getMeasurementTool().setEndPoint(imgPoint, imageProcessor.getZoom());
                    }
                }
            }
        };
        viewerLabel.addMouseListener(rulerMouseAdapter);
        viewerLabel.addMouseMotionListener(rulerMouseAdapter);
        // Menu Bar
        JMenuBar menuBar = new JMenuBar();

        // Menú Configuración
        JMenu menuConfig = new JMenu("Configuración");
        JMenuItem itemSettings = new JMenuItem("Ajustes de captura...");
        itemSettings.addActionListener(e -> openSettingsDialog());

        JMenuItem itemRestart = new JMenuItem("Reiniciar señal");
        itemRestart.addActionListener(e -> restartCapture());

        menuConfig.add(itemSettings);
        menuConfig.addSeparator();
        menuConfig.add(itemRestart);
        menuBar.add(menuConfig);

        // Menú Vista (Checkboxes para Panel y Crosshair)
        JMenu menuView = new JMenu("Vista");
        JCheckBoxMenuItem chkToggleControls = new JCheckBoxMenuItem("Panel de controles de imagen", true);
        chkToggleControls.setAccelerator(KeyStroke.getKeyStroke("F8"));
        chkToggleControls.addActionListener(e -> {
            controlsPanel.setVisible(chkToggleControls.isSelected());
            revalidate();
        });

        chkMenuCrosshair = new JCheckBoxMenuItem("Retícula central (Crosshair)", false);
        chkMenuCrosshair.setAccelerator(KeyStroke.getKeyStroke("F7"));
        chkMenuCrosshair.addActionListener(e -> {
            boolean enabled = chkMenuCrosshair.isSelected();
            imageProcessor.setShowCrosshair(enabled);
            controlsPanel.syncCrosshairState(enabled);
        });

        // Sincronizar menú si el usuario pulsa el checkbox dentro del panel lateral
        for (Component c : controlsPanel.getComponents()) {
            if (c instanceof JCheckBox) {
                ((JCheckBox) c).addActionListener(e -> chkMenuCrosshair.setSelected(((JCheckBox) c).isSelected()));
            }
        }

        menuView.add(chkToggleControls);
        menuView.add(chkMenuCrosshair);
        menuBar.add(menuView);

        // Menú Captura
        JMenu menuActions = new JMenu("Captura");
        JMenuItem itemScreenshot = new JMenuItem("Tomar captura (F12)");
        itemScreenshot.setAccelerator(KeyStroke.getKeyStroke("F12"));
        itemScreenshot.addActionListener(e -> saveScreenshot());

        itemRecordVideo = new JMenuItem("Iniciar grabación MP4 (F9)");
        itemRecordVideo.setAccelerator(KeyStroke.getKeyStroke("F9"));
        itemRecordVideo.addActionListener(e -> toggleVideoRecording());

        menuActions.add(itemScreenshot);
        menuActions.addSeparator();
        menuActions.add(itemRecordVideo);
        menuBar.add(menuActions);

        setJMenuBar(menuBar);

        // Video Viewer
        viewerLabel.setOpaque(true);
        viewerLabel.setBackground(Color.BLACK);
        viewerLabel.setForeground(Color.WHITE);
        JScrollPane scrollPane = new JScrollPane(viewerLabel);
        ViewportPanner.attach(scrollPane, viewerLabel);
        scrollPane.setBorder(null);
        scrollPane.getViewport().setBackground(Color.BLACK);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        scrollPane.getHorizontalScrollBar().setUnitIncrement(16);

        // Zoom rápido con Ctrl + Rueda del ratón
        scrollPane.addMouseWheelListener(e -> {
            if (e.isControlDown()) {
                double step = (e.getWheelRotation() < 0) ? 0.2 : -0.2;
                imageProcessor.setZoom(imageProcessor.getZoom() + step);
                controlsPanel.syncZoomFromProcessor();
                e.consume();
            }
        });

        add(scrollPane, BorderLayout.CENTER);
        add(controlsPanel, BorderLayout.EAST);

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
        BufferedImage frame = (latestProcessedFrame != null) ? latestProcessedFrame : engine.getLatestFrame();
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

            itemRecordVideo.setText("Detener grabación MP4 (F9)");
            lblConnectionStatus.setText(" ● [REC] Grabando MP4 (" + config.getDeviceName() + ")");
            lblConnectionStatus.setForeground(Color.RED);

            int w = (latestProcessedFrame != null) ? latestProcessedFrame.getWidth() : 1920;
            int h = (latestProcessedFrame != null) ? latestProcessedFrame.getHeight() : 1080;
            engine.startRecording(videoFile, w, h);

        } else {
            File savedVideo = engine.stopRecording();
            itemRecordVideo.setText("Iniciar grabación MP4 (F9)");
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
//        Usa el código con precaución.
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
    public void onFrameReceived(BufferedImage rawFrame, int width, int height) {
//        BufferedImage processed = imageProcessor.process(rawFrame);
//        this.latestProcessedFrame = processed;

        BufferedImage processed = imageProcessor.process(rawFrame);
        this.latestProcessedFrame = processed;
        engine.submitProcessedFrameForRecording(processed);

        int finalW = processed.getWidth();
        int finalH = processed.getHeight();
        SwingUtilities.invokeLater(() -> {
            boolean sizeChanged = (viewerLabel.getIcon() == null)
                    || (viewerLabel.getIcon().getIconWidth() != finalW)
                    || (viewerLabel.getIcon().getIconHeight() != finalH);
            viewerLabel.setText(null);
            viewerLabel.setIcon(new ImageIcon(processed));
            if (sizeChanged) {
                viewerLabel.setPreferredSize(new Dimension(finalW, finalH));
                viewerLabel.revalidate();
                lblResolution.setText("Resolución: " + width + " x " + height);
                if (engine.isRecording()) {
                    lblConnectionStatus.setText(" ● [REC] Grabando MP4 (" + config.getDeviceName() + ")");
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

    private Point translateLabelToImagePoint(Point labelPoint) {
        Icon icon = viewerLabel.getIcon();
        if (icon == null) {
            return null;
        }

        int offsetX = Math.max(0, (viewerLabel.getWidth() - icon.getIconWidth()) / 2);
        int offsetY = Math.max(0, (viewerLabel.getHeight() - icon.getIconHeight()) / 2);

        int imgX = Math.max(0, Math.min(labelPoint.x - offsetX, icon.getIconWidth()));
        int imgY = Math.max(0, Math.min(labelPoint.y - offsetY, icon.getIconHeight()));
        return new Point(imgX, imgY);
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
