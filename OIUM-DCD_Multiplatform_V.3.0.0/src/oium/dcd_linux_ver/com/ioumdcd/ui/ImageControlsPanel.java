package oium.dcd_linux_ver.com.ioumdcd.ui;



import javax.swing.*;
import java.awt.*;
import oium.dcd_linux_ver.com.ioumdcd.config.AppConfig;
import oium.dcd_linux_ver.com.ioumdcd.processing.ImageProcessor;
import oium.dcd_linux_ver.com.ioumdcd.processing.MeasurementTool;

public class ImageControlsPanel extends JPanel {
    private final ImageProcessor processor;
    private final AppConfig config;

    private final JSlider sliderZoom;
    private final JLabel lblZoomValue;
    private final JSlider sliderBrightness;
    private final JLabel lblBrightnessValue;
    private final JSlider sliderContrast;
    private final JLabel lblContrastValue;
    private final JButton btnRotate;
    private final JCheckBox chkCrosshair;
    private final JCheckBox chkRuler;
    private JButton btnCalibrate = null;

    public ImageControlsPanel(ImageProcessor processor, AppConfig config) {
        this.processor = processor;
        this.config = config;

        // Cargar calibración guardada al iniciar
        processor.getMeasurementTool().loadCalibration(config.getPixelsPerMm(), config.getCalibrationUnit());
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 1, 0, 0, Color.DARK_GRAY),
                BorderFactory.createEmptyBorder(12, 12, 12, 12)
        ));
        setPreferredSize(new Dimension(220, 0));

        // Título
        JLabel title = new JLabel("Ajustes de Imagen");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 14f));
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        add(title);
        add(Box.createVerticalStrut(15));

        // 1. Control de Zoom (100% a 400%)
        lblZoomValue = new JLabel("Zoom: 1.0x");
        sliderZoom = new JSlider(100, 400, 100);
        sliderZoom.addChangeListener(e -> {
            double z = sliderZoom.getValue() / 100.0;
            processor.setZoom(z);
            lblZoomValue.setText(String.format("Zoom: %.1fx", z));
        });
        addSliderGroup(lblZoomValue, sliderZoom);

        // 2. Control de Brillo (-100 a +100)
        lblBrightnessValue = new JLabel("Brillo: 0");
        sliderBrightness = new JSlider(-100, 100, 0);
        sliderBrightness.addChangeListener(e -> {
            int b = sliderBrightness.getValue();
            processor.setBrightness(b);
            lblBrightnessValue.setText("Brillo: " + b);
        });
        addSliderGroup(lblBrightnessValue, sliderBrightness);

        // 3. Control de Contraste (50% a 200%)
        lblContrastValue = new JLabel("Contraste: 100%");
        sliderContrast = new JSlider(50, 200, 100);
        sliderContrast.addChangeListener(e -> {
            int c = sliderContrast.getValue();
            processor.setContrast(c / 100.0f);
            lblContrastValue.setText("Contraste: " + c + "%");
        });
        addSliderGroup(lblContrastValue, sliderContrast);

        add(Box.createVerticalStrut(6));

        // 4. Checkbox Retícula (Crosshair)
        chkCrosshair = new JCheckBox("Mostrar retícula (Crosshair)");
        chkCrosshair.setAlignmentX(Component.LEFT_ALIGNMENT);
        chkCrosshair.addActionListener(e -> processor.setShowCrosshair(chkCrosshair.isSelected()));
        add(chkCrosshair);
        add(Box.createVerticalStrut(12));

        chkRuler = new JCheckBox("Activar regla (Clic y arrastrar)");
        chkRuler.setAlignmentX(Component.LEFT_ALIGNMENT);
        chkRuler.addActionListener(e -> {
            boolean active = chkRuler.isSelected();
            processor.getMeasurementTool().setEnabled(active);
            btnCalibrate.setEnabled(active);
        });
        add(chkRuler);
        add(Box.createVerticalStrut(6));

        btnCalibrate = new JButton("Calibrar escala...");
        btnCalibrate.setEnabled(false);
        btnCalibrate.setAlignmentX(Component.LEFT_ALIGNMENT);
        btnCalibrate.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        btnCalibrate.addActionListener(e -> openCalibrationDialog());
        add(btnCalibrate);
        add(Box.createVerticalStrut(12));

        // 5. Botón Rotar 90°
        btnRotate = new JButton("Rotar 90° (0°)");
        btnRotate.setAlignmentX(Component.LEFT_ALIGNMENT);
        btnRotate.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        btnRotate.addActionListener(e -> {
            processor.rotateClockwise();
            btnRotate.setText("Rotar 90° (" + processor.getRotationDegrees() + "°)");
        });
        add(btnRotate);
        add(Box.createVerticalStrut(10));

        // 6. Botón Restablecer
        JButton btnReset = new JButton("Restablecer valores");
        btnReset.setAlignmentX(Component.LEFT_ALIGNMENT);
        btnReset.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        btnReset.addActionListener(e -> resetControls());
        add(btnReset);

        add(Box.createVerticalGlue());
    }

    private void addSliderGroup(JLabel label, JSlider slider) {
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        slider.setAlignmentX(Component.LEFT_ALIGNMENT);
        add(label);
        add(Box.createVerticalStrut(4));
        add(slider);
        add(Box.createVerticalStrut(14));
    }

    public void syncCrosshairState(boolean enabled) {
        chkCrosshair.setSelected(enabled);
    }

    public void syncZoomFromProcessor() {
        int val = (int) Math.round(processor.getZoom() * 100);
        sliderZoom.setValue(val);
    }

    public void resetControls() {
        processor.reset();
        sliderZoom.setValue(100);
        sliderBrightness.setValue(0);
        sliderContrast.setValue(100);
        btnRotate.setText("Rotar 90° (0°)");
    }

    private void openCalibrationDialog() {
        MeasurementTool tool = processor.getMeasurementTool();
        if (tool.getPixelDistance() <= 0) {
            JOptionPane.showMessageDialog(this,
                    "Primero traza una línea sobre un objeto de tamaño conocido\n(manteniendo clic izquierdo y arrastrando en la imagen).",
                    "Calibración de Regla", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        String message = String.format(
                "Distancia medida en pantalla: %.1f píxeles.\n"
                + "Introduce la medida real en milímetros (mm):\n\n"
                + "⚠ AVISO IMPORTANTE:\n"
                + "Esta calibración se guardará para futuras sesiones, pero dejará de ser\n"
                + "realista si modificas manualmente el zoom óptico (rueda física de la lente)\n"
                + "o cambias la distancia entre el microscopio y el objeto.",
                tool.getPixelDistance());

        String input = JOptionPane.showInputDialog(this, message, "Calibrar Escala", JOptionPane.WARNING_MESSAGE);

        if (input != null && !input.trim().isEmpty()) {
            try {
                double realMm = Double.parseDouble(input.trim().replace(",", "."));
                if (realMm > 0) {
                    tool.calibrateWithKnownDistance(realMm, "mm");
                    config.setPixelsPerMm(tool.getPixelsPerMm());
                    config.setCalibrationUnit(tool.getUnit());
                    config.save();

                    JOptionPane.showMessageDialog(this,
                            "Escala calibrada y guardada (" + String.format("%.2f px/mm", tool.getPixelsPerMm()) + ").\n"
                            + "Recuerda recalibrar si mueves el anillo óptico del microscopio.",
                            "Calibración Guardada", JOptionPane.INFORMATION_MESSAGE);
                }
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(this, "Introduce un número válido (ejemplo: 2.54).", "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

}
