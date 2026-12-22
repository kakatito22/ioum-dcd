package com.ioumdcd.ui;

import com.ioumdcd.capture.DeviceScanner;
import com.ioumdcd.config.AppConfig;
import com.ioumdcd.model.CaptureOption;

import javax.swing.*;
import java.awt.*;
import java.util.List;

public class SettingsDialog extends JDialog {
    private final AppConfig config;
    private final DeviceScanner scanner;
    private boolean saved = false;

    private JTextField txtFfmpegPath;
    private JComboBox<String> comboDevices;
    private JButton btnScan;
    private JComboBox<CaptureOption> comboOptions;
    private JTextField txtOutputCodecs;
    private JTextField txtCapturesFolder;
    private JLabel lblStatus;

    public SettingsDialog(Frame owner, AppConfig config, DeviceScanner scanner) {
        super(owner, "Configuración de Captura", true);
        this.config = config;
        this.scanner = scanner;
        initComponents();
        scanDevicesAsync();
    }

    public boolean isSaved() {
        return saved;
    }

    private void initComponents() {
        setLayout(new BorderLayout(10, 10));

        // 1. FFmpeg Path
        txtFfmpegPath = new JTextField(config.getFfmpegPath(), 28);
        JButton btnBrowseFfmpeg = new JButton("...");
        btnBrowseFfmpeg.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser();
            if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                txtFfmpegPath.setText(chooser.getSelectedFile().getAbsolutePath());
            }
        });
        JPanel panelPath = new JPanel(new BorderLayout(5, 0));
        panelPath.add(txtFfmpegPath, BorderLayout.CENTER);
        panelPath.add(btnBrowseFfmpeg, BorderLayout.EAST);

        // 2. Capture Device
        comboDevices = new JComboBox<>();
        comboDevices.setEditable(true);
        comboDevices.setSelectedItem(config.getDeviceName());
        btnScan = new JButton("Detectar cámaras");
        btnScan.addActionListener(e -> scanDevicesAsync());
        comboDevices.addActionListener(e -> {
            if (comboDevices.isPopupVisible()) {
                loadDeviceOptionsAsync();
            }
        });
        JPanel panelDevice = new JPanel(new BorderLayout(5, 0));
        panelDevice.add(comboDevices, BorderLayout.CENTER);
        panelDevice.add(btnScan, BorderLayout.EAST);

        // 3. Native Profile
        comboOptions = new JComboBox<>();
        comboOptions.addItem(new CaptureOption("Automático (valores por defecto)", "", "", ""));

        // 4. Output Codecs
        txtOutputCodecs = new JTextField(config.getOutputCodecs(), 28);

        // 5. Captures Folder
        txtCapturesFolder = new JTextField(config.getCapturesFolder(), 28);
        JButton btnBrowseFolder = new JButton("...");
        btnBrowseFolder.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser(txtCapturesFolder.getText());
            chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            chooser.setAcceptAllFileFilterUsed(false);
            if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                txtCapturesFolder.setText(chooser.getSelectedFile().getAbsolutePath());
            }
        });
        JPanel panelFolder = new JPanel(new BorderLayout(5, 0));
        panelFolder.add(txtCapturesFolder, BorderLayout.CENTER);
        panelFolder.add(btnBrowseFolder, BorderLayout.EAST);

        // Status Label
        lblStatus = new JLabel(" ");
        lblStatus.setForeground(new Color(0, 102, 153));

        // Form Layout
        JPanel form = new JPanel(new GridLayout(0, 1, 5, 5));
        form.setBorder(BorderFactory.createEmptyBorder(10, 15, 5, 15));
        form.add(new JLabel("Ruta ejecutable FFmpeg:"));
        form.add(panelPath);
        form.add(new JLabel("Dispositivo de captura (DirectShow):"));
        form.add(panelDevice);
        form.add(new JLabel("Perfil nativo (Códec / Resolución / FPS):"));
        form.add(comboOptions);
        form.add(new JLabel("Parámetros de salida (Pipe hacia Java):"));
        form.add(txtOutputCodecs);
        form.add(new JLabel("Carpeta de destino para capturas:"));
        form.add(panelFolder);
        form.add(lblStatus);

        // Action Buttons
        JButton btnSave = new JButton("Guardar y aplicar");
        btnSave.addActionListener(e -> saveAndClose());

        JButton btnCancel = new JButton("Cancelar");
        btnCancel.addActionListener(e -> dispose());

        JPanel panelButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        panelButtons.add(btnCancel);
        panelButtons.add(btnSave);

        add(form, BorderLayout.CENTER);
        add(panelButtons, BorderLayout.SOUTH);
        pack();
        setLocationRelativeTo(getOwner());
    }

    private void scanDevicesAsync() {
        String ffmpegPath = txtFfmpegPath.getText().trim();
        lblStatus.setText("Buscando dispositivos de vídeo...");
        btnScan.setEnabled(false);

        new SwingWorker<List<String>, Void>() {
            @Override
            protected List<String> doInBackground() {
                return scanner.getVideoDevices(ffmpegPath);
            }

            @Override
            protected void done() {
                try {
                    List<String> devices = get();
                    String current = config.getDeviceName();
                    comboDevices.removeAllItems();
                    for (String d : devices) {
                        comboDevices.addItem(d);
                    }
                    if (!current.isEmpty()) {
                        comboDevices.setSelectedItem(current);
                    } else if (!devices.isEmpty()) {
                        comboDevices.setSelectedIndex(0);
                    }
                    loadDeviceOptionsAsync();
                } catch (Exception ex) {
                    lblStatus.setText("No se pudo ejecutar FFmpeg para detectar dispositivos.");
                } finally {
                    btnScan.setEnabled(true);
                }
            }
        }.execute();
    }

    private void loadDeviceOptionsAsync() {
        Object sel = comboDevices.getSelectedItem();
        if (sel == null || sel.toString().trim().isEmpty()) {
            return;
        }
        String device = sel.toString().trim();
        String ffmpegPath = txtFfmpegPath.getText().trim();

        lblStatus.setText("Consultando modos soportados por " + device + "...");
        comboOptions.setEnabled(false);

        new SwingWorker<List<CaptureOption>, Void>() {
            @Override
            protected List<CaptureOption> doInBackground() {
                return scanner.getDeviceOptions(ffmpegPath, device);
            }

            @Override
            protected void done() {
                try {
                    List<CaptureOption> options = get();
                    comboOptions.removeAllItems();
                    CaptureOption defaultOpt = new CaptureOption("Automático (valores por defecto)", "", "", "");
                    comboOptions.addItem(defaultOpt);

                    String savedCodec = config.getInputVcodec();
                    String savedSize = config.getInputSize();
                    String savedFps = config.getInputFps();
                    CaptureOption toSelect = defaultOpt;

                    for (CaptureOption op : options) {
                        comboOptions.addItem(op);
                        if (op.getVcodec().equals(savedCodec) && op.getSize().equals(savedSize) && op.getFps().equals(savedFps)) {
                            toSelect = op;
                        }
                    }
                    comboOptions.setSelectedItem(toSelect);
                    lblStatus.setText(options.isEmpty()
                            ? "No se detectaron perfiles extra (se usará Automático)."
                            : "Se encontraron " + options.size() + " perfiles compatibles.");
                } catch (Exception ex) {
                    lblStatus.setText("Error consultando opciones.");
                } finally {
                    comboOptions.setEnabled(true);
                }
            }
        }.execute();
    }

    private void saveAndClose() {
        Object devSel = comboDevices.getSelectedItem();
        config.setFfmpegPath(txtFfmpegPath.getText().trim());
        config.setDeviceName(devSel != null ? devSel.toString().trim() : "");

        CaptureOption optSel = (CaptureOption) comboOptions.getSelectedItem();
        if (optSel != null) {
            config.setInputVcodec(optSel.getVcodec());
            config.setInputSize(optSel.getSize());
            config.setInputFps(optSel.getFps());

            if (!optSel.getSize().isEmpty() && !optSel.getFps().isEmpty()) {
                String scale = optSel.getSize().replace("x", ":");
                config.setOutputCodecs("-vf scale=" + scale + " -r " + optSel.getFps() + " -f image2pipe -vcodec mjpeg -q:v 5");
            } else {
                config.setOutputCodecs("-f image2pipe -vcodec mjpeg -q:v 5");
            }
        }

        config.setCapturesFolder(txtCapturesFolder.getText().trim());
        try {
            config.save();
            saved = true;
            dispose();
        } catch (RuntimeException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }
}
