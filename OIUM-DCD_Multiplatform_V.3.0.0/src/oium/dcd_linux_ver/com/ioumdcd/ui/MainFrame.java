package oium.dcd_linux_ver.com.ioumdcd.ui;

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
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import oium.dcd_linux_ver.com.ioumdcd.capture.CaptureListener;
import oium.dcd_linux_ver.com.ioumdcd.capture.DeviceScanner;
import oium.dcd_linux_ver.com.ioumdcd.capture.FFmpegEngine;
import oium.dcd_linux_ver.com.ioumdcd.config.AppConfig;
import oium.dcd_linux_ver.com.ioumdcd.model.BoardProject;
import oium.dcd_linux_ver.com.ioumdcd.model.MeasurementRecord;
import oium.dcd_linux_ver.com.ioumdcd.processing.ImageProcessor;
import oium.dcd_linux_ver.com.ioumdcd.processing.MeasurementTool;

public class MainFrame extends JFrame implements CaptureListener {

    private final AppConfig config;
    private final DeviceScanner scanner;
    private final FFmpegEngine engine;
    private final ImageProcessor imageProcessor = new ImageProcessor();
    private final ImageControlsPanel controlsPanel;

    private final JLabel viewerLabel = new JLabel("Iniciando captura...", SwingConstants.CENTER);
    private final JButton btnLatestCapture = new JButton("Sin capturas recientes");
    private final JToggleButton btnMuteMic = new JToggleButton("Mic: Activo");
    private final JLabel lblConnectionStatus = new JLabel(" ● Conectando...");
    private final JLabel lblResolution = new JLabel("Resolución: -- x --");
    private final JLabel lblRealFps = new JLabel("FPS: 0.0");

    private JMenuItem itemRecordVideo;
    private JCheckBoxMenuItem chkMenuMuteMic;
    private JCheckBoxMenuItem chkMenuCrosshair;
    private File latestCaptureFile;
    private volatile BufferedImage latestProcessedFrame;
    private final List<MeasurementRecord> sessionMeasurements = new ArrayList<>();

    public MainFrame(AppConfig config) {
        super("IOUM-DCD | USB Microscope Capture Interface");
        this.config = config;
        this.scanner = new DeviceScanner();
        this.controlsPanel = new ImageControlsPanel(imageProcessor, config);
        this.engine = new FFmpegEngine(config, this);

        setupUI();
        applyWindowIcon();
        updateMicButtonAppearance();
        engine.start();
    }

    private void applyWindowIcon() {
        try {
            java.net.URL iconUrl = getClass().getResource("/oium/dcd_linux_ver/com/ioumdcd/resources/IOUM-DCD.png");
            Image icon = null;
            if (iconUrl != null) {
                icon = ImageIO.read(iconUrl);
            } else {
                File localIcon = new File("IOUM-DCD.png");
                if (localIcon.exists()) {
                    icon = ImageIO.read(localIcon);
                }
            }
            if (icon != null) {
                setIconImage(icon);
                // En Java 9+ también actualiza el icono en el dock / barra de tareas del sistema
                if (Taskbar.isTaskbarSupported() && Taskbar.getTaskbar().isSupported(Taskbar.Feature.ICON_IMAGE)) {
                    Taskbar.getTaskbar().setIconImage(icon);
                }
            }
        } catch (Exception ignored) {
        }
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

        // Menú Vista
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

        for (Component c : controlsPanel.getComponents()) {
            if (c instanceof JCheckBox) {
                ((JCheckBox) c).addActionListener(e -> chkMenuCrosshair.setSelected(((JCheckBox) c).isSelected()));
            }
        }

        menuView.add(chkToggleControls);
        menuView.add(chkMenuCrosshair);
        menuBar.add(menuView);

        // Menú Captura e Informes
        JMenu menuActions = new JMenu("Captura");
        JMenuItem itemScreenshot = new JMenuItem("Tomar captura (F12)");
        itemScreenshot.setAccelerator(KeyStroke.getKeyStroke("F12"));
        itemScreenshot.addActionListener(e -> saveScreenshot());

        itemRecordVideo = new JMenuItem("Iniciar grabación MP4 (F9)");
        itemRecordVideo.setAccelerator(KeyStroke.getKeyStroke("F9"));
        itemRecordVideo.addActionListener(e -> toggleVideoRecording());

        chkMenuMuteMic = new JCheckBoxMenuItem("Silenciar micrófono en grabación (F10)", false);
        chkMenuMuteMic.setAccelerator(KeyStroke.getKeyStroke("F10"));
        chkMenuMuteMic.addActionListener(e -> toggleMuteMic(chkMenuMuteMic.isSelected()));

        JMenuItem itemAddMeasure = new JMenuItem("Registrar medición actual en informe (Ctrl+M)");
        itemAddMeasure.setAccelerator(KeyStroke.getKeyStroke("control M"));
        itemAddMeasure.addActionListener(e -> quickAddMeasurementToReport());

        JMenuItem itemExportReport = new JMenuItem("Exportar informe técnico... (F11)");
        itemExportReport.setAccelerator(KeyStroke.getKeyStroke("F11"));
        itemExportReport.addActionListener(e -> openReportDialog());

        JMenuItem itemBoardMapper = new JMenuItem("Mapeado de placa completa... (F6)");
        itemBoardMapper.setAccelerator(KeyStroke.getKeyStroke("F6"));
        itemBoardMapper.addActionListener(e -> openBoardMapperDialog());
        menuActions.addSeparator();

        JMenuItem itemBoardInspector = new JMenuItem("Inspector de Placa / Proyectos (.ioum)... (F5)");
        itemBoardInspector.setAccelerator(KeyStroke.getKeyStroke("F5"));
        itemBoardInspector.addActionListener(e -> openBoardInspectorDialog(null));

        menuActions.add(itemScreenshot);
        menuActions.add(itemRecordVideo);
        menuActions.add(chkMenuMuteMic);
        menuActions.addSeparator();
        menuActions.add(itemAddMeasure);
        menuActions.add(itemExportReport);
        menuActions.add(itemBoardInspector);
        menuActions.add(itemBoardMapper);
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
        btnLatestCapture.setToolTipText("Haz clic para abrir la última captura, vídeo o informe");
        btnLatestCapture.addActionListener(e -> openLatestCaptureOrFolder());

        btnMuteMic.setFocusPainted(false);
        btnMuteMic.setMargin(new Insets(1, 8, 1, 8));
        btnMuteMic.setToolTipText("Silenciar o reactivar el micrófono durante la grabación (F10)");
        btnMuteMic.addActionListener(e -> toggleMuteMic(btnMuteMic.isSelected()));

        JPanel rightStatusPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        rightStatusPanel.add(btnMuteMic);
        rightStatusPanel.add(new JSeparator(SwingConstants.VERTICAL));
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

    private void toggleMuteMic(boolean muted) {
        engine.setAudioMuted(muted);
        btnMuteMic.setSelected(muted);
        chkMenuMuteMic.setSelected(muted);
        updateMicButtonAppearance();
    }

    private void updateMicButtonAppearance() {
        if (!config.isRecordAudioEnabled()) {
            btnMuteMic.setEnabled(false);
            btnMuteMic.setText("Mic: Desactivado");
            btnMuteMic.setForeground(Color.GRAY);
            return;
        }
        btnMuteMic.setEnabled(true);
        if (engine.isAudioMuted()) {
            btnMuteMic.setText("Mic: SILENCIADO");
            btnMuteMic.setForeground(Color.RED);
        } else {
            btnMuteMic.setText("Mic: Activo");
            btnMuteMic.setForeground(new Color(0, 140, 0));
        }
    }

    private void quickAddMeasurementToReport() {
        MeasurementTool tool = imageProcessor.getMeasurementTool();
        double px = tool.getPixelDistance();
        if (px <= 0 || latestProcessedFrame == null) {
            JOptionPane.showMessageDialog(this,
                    "Dibuja primero una línea de medición con la regla antes de registrarla.",
                    "Sin medición activa", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        String label = JOptionPane.showInputDialog(this,
                "Etiqueta para esta medición (ej. Ancho pista, Separación pines):",
                "Registrar cota #" + (sessionMeasurements.size() + 1),
                JOptionPane.PLAIN_MESSAGE);
        if (label == null) {
            return; // Cancelado
        }
        double pxPerUnit = tool.getPixelsPerMm();
        boolean calibrated = pxPerUnit > 0;
        double realDist = calibrated ? (px / pxPerUnit) : 0.0;
        MeasurementRecord rec = new MeasurementRecord(
                sessionMeasurements.size() + 1,
                label,
                px,
                realDist,
                tool.getUnit(),
                calibrated,
                pxPerUnit,
                latestProcessedFrame
        );
        sessionMeasurements.add(rec);
        btnLatestCapture.setText(String.format("Cota #%d añadida al informe (%d en total)",
                rec.getIndex(), sessionMeasurements.size()));
    }

    private void openReportDialog() {
        BufferedImage frame = (latestProcessedFrame != null) ? latestProcessedFrame : engine.getLatestFrame();
        if (frame == null) {
            JOptionPane.showMessageDialog(this, "No hay señal de vídeo activa para generar el informe.",
                    "Aviso", JOptionPane.WARNING_MESSAGE);
            return;
        }

        ReportDialog dialog = new ReportDialog(this, config, imageProcessor.getMeasurementTool(), frame, sessionMeasurements);
        dialog.setVisible(true);
        File report = dialog.getExportedReportFile();
        if (report != null && report.exists()) {
            this.latestCaptureFile = report;
            btnLatestCapture.setText("Último informe: " + report.getName() + " (Abrir)");
            try {
                Desktop.getDesktop().open(report);
            } catch (IOException ignored) {
            }
        }
    }

    private void openSettingsDialog() {
        SettingsDialog dialog = new SettingsDialog(this, config, scanner);
        dialog.setVisible(true);
        if (dialog.isSaved()) {
            updateMicButtonAppearance();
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

    @Override
    public void onFrameReceived(BufferedImage rawFrame, int width, int height) {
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

    private void openBoardMapperDialog() {
        if (latestProcessedFrame == null) {
            JOptionPane.showMessageDialog(this, "No hay señal de vídeo activa para mapear la placa.",
                    "Aviso", JOptionPane.WARNING_MESSAGE);
            return;
        }

        BoardMapperDialog dialog = new BoardMapperDialog(this, config, () -> latestProcessedFrame);
        dialog.setVisible(true); // Espera hasta que se exporte o cierre el mapeador

        File mapFile = dialog.getSavedMapFile();
        if (mapFile != null && mapFile.exists()) {
            this.latestCaptureFile = mapFile;
            btnLatestCapture.setText("Último mapa: " + mapFile.getName() + " (Abrir)");

            int choice = JOptionPane.showConfirmDialog(this,
                    "Mapa panorámico guardado correctamente:\n" + mapFile.getName()
                    + "\n\n¿Deseas abrir ahora el Inspector Interactivo para marcar componentes, añadir fotos macro y guardar como proyecto (.ioum)?",
                    "Mapa Completado",
                    JOptionPane.YES_NO_OPTION,
                    JOptionPane.QUESTION_MESSAGE);

            if (choice == JOptionPane.YES_OPTION) {
                BufferedImage mapImg = dialog.getCompositeImage();
                if (mapImg == null) {
                    try {
                        mapImg = ImageIO.read(mapFile);
                    } catch (IOException ignored) {
                    }
                }
                openBoardInspectorDialog(mapImg);
            }
        }
    }

    private void openBoardInspectorDialog(BufferedImage initialMap) {
        BoardProject initialProj = (initialMap != null)
                ? new BoardProject("Inspección Placa", "", "", initialMap)
                : null;
        BoardInspectorDialog dialog = new BoardInspectorDialog(this, config, () -> latestProcessedFrame, initialProj);
        dialog.setVisible(true);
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
