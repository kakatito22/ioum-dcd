package oium.dcd_linux_ver.com.ioumdcd.model;

import java.awt.image.BufferedImage;
import java.text.SimpleDateFormat;
import java.util.Date;

public class MeasurementRecord {

    private final int index;
    private final String label;
    private final double pixelDistance;
    private final double realDistance;
    private final String unit;
    private final boolean calibrated;
    private final double pixelsPerUnit;
    private final String timestamp;
    private final BufferedImage snapshot;

    public MeasurementRecord(int index, String label, double pixelDistance, double realDistance,
                             String unit, boolean calibrated, double pixelsPerUnit, BufferedImage snapshot) {
        this.index = index;
        this.label = (label == null || label.trim().isEmpty()) ? ("Cota #" + index) : label.trim();
        this.pixelDistance = pixelDistance;
        this.realDistance = realDistance;
        this.unit = (unit == null || unit.isEmpty()) ? "mm" : unit;
        this.calibrated = calibrated;
        this.pixelsPerUnit = pixelsPerUnit;
        this.timestamp = new SimpleDateFormat("HH:mm:ss").format(new Date());
        this.snapshot = snapshot;
    }

    public int getIndex() { return index; }
    public String getLabel() { return label; }
    public double getPixelDistance() { return pixelDistance; }
    public double getRealDistance() { return realDistance; }
    public String getUnit() { return unit; }
    public boolean isCalibrated() { return calibrated; }
    public double getPixelsPerUnit() { return pixelsPerUnit; }
    public String getTimestamp() { return timestamp; }
    public BufferedImage getSnapshot() { return snapshot; }

    public String getFormattedReal() {
        return calibrated ? String.format("%.3f %s", realDistance, unit) : "Sin calibrar";
    }

    public String getFormattedPixels() {
        return String.format("%.1f px", pixelDistance);
    }

    @Override
    public String toString() {
        return String.format("#%d [%s] — %s (%s) @ %s",
                index, label, getFormattedReal(), getFormattedPixels(), timestamp);
    }
}
