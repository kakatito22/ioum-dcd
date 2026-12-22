package oium.dcd_linux_ver.com.ioumdcd.ui;

import oium.dcd_linux_ver.com.ioumdcd.config.AppConfig;
import oium.dcd_linux_ver.com.ioumdcd.model.MeasurementRecord;
import oium.dcd_linux_ver.com.ioumdcd.processing.MeasurementTool;
import oium.dcd_linux_ver.com.ioumdcd.processing.ReportExporter;

import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;

public class ReportDialog extends JDialog {

    private final AppConfig config;
    private final MeasurementTool measurementTool;
    private final BufferedImage currentFrame;
    private final List<MeasurementRecord> sessionMeasurements;
    private File exportedReportFile;

    private JTextField txtReference;
    private JTextField txtTechnician;
    private JTextArea txtNotes;
    private JTextField txtCurrentMeasureLabel;
    private DefaultListModel<MeasurementRecord> listModel;
    private JList<MeasurementRecord> listMeasurements;

    public ReportDialog(Frame owner, AppConfig config, MeasurementTool measurementTool,
            BufferedImage currentFrame, List<MeasurementRecord> sessionMeasurements) {
        super(owner, "Exportar Informe Técnico de Inspección", true);
        this.config = config;
        this.measurementTool = measurementTool;
        this.currentFrame = currentFrame;
        this.sessionMeasurements = sessionMeasurements;
        initComponents();
    }

    public File getExportedReportFile() {
        return exportedReportFile;
    }

    private void initComponents() {
        setLayout(new BorderLayout(10, 10));

        JPanel topPanel = new JPanel(new GridBagLayout());
        topPanel.setBorder(BorderFactory.createEmptyBorder(12, 14, 4, 14));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 4, 4, 4);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        txtReference = new JTextField(24);
//        txtTechnician = new JTextField(System.getProperty("user.name", ""), 24);
        txtTechnician = new JTextField(config.getReportTechnicianName(), 24);
        txtNotes = new JTextArea(4, 24);
        txtNotes.setLineWrap(true);
        txtNotes.setWrapStyleWord(true);

        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 0;
        topPanel.add(new JLabel("Referencia / Placa:"), gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        topPanel.add(txtReference, gbc);

        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.weightx = 0;
        topPanel.add(new JLabel("Técnico:"), gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        topPanel.add(txtTechnician, gbc);

        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.weightx = 0;
        gbc.anchor = GridBagConstraints.NORTHWEST;
        topPanel.add(new JLabel("Observaciones:"), gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        topPanel.add(new JScrollPane(txtNotes), gbc);

        // Panel central: Medición activa + Lista de cotas acumuladas
        JPanel midPanel = new JPanel(new BorderLayout(8, 8));
        midPanel.setBorder(BorderFactory.createTitledBorder("Mediciones incluidas en el informe"));

        JPanel addMeasurePanel = new JPanel(new BorderLayout(6, 0));
        txtCurrentMeasureLabel = new JTextField();
        txtCurrentMeasureLabel.setToolTipText("Nombre de la cota (ej. Ancho pista USB, Paso pines IC...)");
        JButton btnAddCurrent = new JButton("Añadir medición actual");

        double activePx = measurementTool.getPixelDistance();
        btnAddCurrent.setEnabled(activePx > 0 && currentFrame != null);
        if (activePx > 0) {
            btnAddCurrent.setText(String.format("Añadir cota actual (%.1f px)", activePx));
        } else {
            btnAddCurrent.setText("Sin cota activa en pantalla");
        }

        btnAddCurrent.addActionListener(e -> addCurrentMeasurement(btnAddCurrent));

        addMeasurePanel.add(new JLabel("Etiqueta:"), BorderLayout.WEST);
        addMeasurePanel.add(txtCurrentMeasureLabel, BorderLayout.CENTER);
        addMeasurePanel.add(btnAddCurrent, BorderLayout.EAST);

        listModel = new DefaultListModel<>();
        for (MeasurementRecord r : sessionMeasurements) {
            listModel.addElement(r);
        }
        listMeasurements = new JList<>(listModel);
        listMeasurements.setVisibleRowCount(5);

        JButton btnRemoveSelected = new JButton("Quitar seleccionada");
        btnRemoveSelected.addActionListener(e -> {
            int idx = listMeasurements.getSelectedIndex();
            if (idx >= 0) {
                sessionMeasurements.remove(idx);
                listModel.remove(idx);
            }
        });

        JButton btnClearAll = new JButton("Vaciar lista");
        btnClearAll.addActionListener(e -> {
            sessionMeasurements.clear();
            listModel.clear();
        });

        JPanel listActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        listActions.add(btnRemoveSelected);
        listActions.add(btnClearAll);

        midPanel.add(addMeasurePanel, BorderLayout.NORTH);
        midPanel.add(new JScrollPane(listMeasurements), BorderLayout.CENTER);
        midPanel.add(listActions, BorderLayout.SOUTH);

        JPanel centerContainer = new JPanel(new BorderLayout(10, 10));
        centerContainer.setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 14));
        centerContainer.add(midPanel, BorderLayout.CENTER);

        // Botones inferiores
        JButton btnExport = new JButton("Exportar Informe (HTML + CSV)");
        btnExport.addActionListener(e -> exportReport());

        JButton btnClose = new JButton("Cerrar");
        btnClose.addActionListener(e -> dispose());

        JPanel bottomPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        bottomPanel.add(btnClose);
        bottomPanel.add(btnExport);

        add(topPanel, BorderLayout.NORTH);
        add(centerContainer, BorderLayout.CENTER);
        add(bottomPanel, BorderLayout.SOUTH);

        pack();
        setLocationRelativeTo(getOwner());
    }

    private void addCurrentMeasurement(JButton btnAddCurrent) {
        double px = measurementTool.getPixelDistance();
        if (px <= 0 || currentFrame == null) {
            return;
        }
        double pxPerUnit = measurementTool.getPixelsPerMm();
        boolean calibrated = pxPerUnit > 0;
        double realDist = calibrated ? (px / pxPerUnit) : 0.0;

        int nextIdx = sessionMeasurements.size() + 1;
        MeasurementRecord rec = new MeasurementRecord(
                nextIdx,
                txtCurrentMeasureLabel.getText(),
                px,
                realDist,
                measurementTool.getUnit(),
                calibrated,
                pxPerUnit,
                currentFrame
        );
        sessionMeasurements.add(rec);
        listModel.addElement(rec);
        txtCurrentMeasureLabel.setText("");
        btnAddCurrent.setEnabled(false);
        btnAddCurrent.setText("Cota añadida ✓");
    }

    private void exportReport() {
        try {
            File dir = new File(config.getCapturesFolder());
            File htmlFile = ReportExporter.exportHtmlAndCsvReport(
                    dir,
                    txtReference.getText(),
                    //                    txtTechnician.getText(),
                    config.isIncludeTechnicianInReports() ? txtTechnician.getText() : null,
                    txtNotes.getText(),
                    config.getDeviceName(),
                    measurementTool.getPixelsPerMm(),
                    measurementTool.getUnit(),
                    currentFrame,
                    sessionMeasurements
            );
            this.exportedReportFile = htmlFile;
            dispose();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Error exportando informe: " + ex.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }
}
