package oium.dcd_linux_ver.com.ioumdcd.processing;

import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.RescaleOp;

public class ImageProcessor {

    private double zoom = 1.0;          // 1.0x a 4.0x
    private int rotationDegrees = 0;    // 0, 90, 180, 270
    private float contrast = 1.0f;      // 0.5f a 2.0f (1.0 = normal)
    private float brightness = 0.0f;    // -100f a +100f (0.0 = normal)
    private boolean showCrosshair = false;
    private final MeasurementTool measurementTool = new MeasurementTool();

    public MeasurementTool getMeasurementTool() {
        return measurementTool;
    }

    public BufferedImage process(BufferedImage source) {
        if (source == null) return null;

        BufferedImage current = source;

        if (contrast != 1.0f || brightness != 0.0f) {
            RescaleOp op = new RescaleOp(contrast, brightness, null);
            BufferedImage adjusted = new BufferedImage(current.getWidth(), current.getHeight(), BufferedImage.TYPE_INT_RGB);
            op.filter(current, adjusted);
            current = adjusted;
        }

        if (rotationDegrees != 0) {
            current = rotateImage(current, rotationDegrees);
        }

        if (zoom > 1.0) {
            current = zoomImage(current, zoom);
        }

        if (showCrosshair) {
            current = drawCrosshair(current);
        }

        if (measurementTool != null) {
            current = measurementTool.drawOverlay(current, zoom);
        }        
        return current;
        
    }


    private BufferedImage rotateImage(BufferedImage img, int degrees) {
        int w = img.getWidth();
        int h = img.getHeight();
        boolean swapDimensions = (degrees == 90 || degrees == 270);
        int newW = swapDimensions ? h : w;
        int newH = swapDimensions ? w : h;

        BufferedImage rotated = new BufferedImage(newW, newH, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = rotated.createGraphics();
        g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);

        AffineTransform at = new AffineTransform();
        at.translate(newW / 2.0, newH / 2.0);
        at.rotate(Math.toRadians(degrees));
        at.translate(-w / 2.0, -h / 2.0);

        g2d.drawImage(img, at, null);
        g2d.dispose();
        return rotated;
    }

    private BufferedImage zoomImage(BufferedImage img, double scale) {
        int w = img.getWidth();
        int h = img.getHeight();
        int newW = (int) Math.round(w * scale);
        int newH = (int) Math.round(h * scale);

        BufferedImage zoomed = new BufferedImage(newW, newH, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = zoomed.createGraphics();
        g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2d.drawImage(img, 0, 0, newW, newH, null);
        g2d.dispose();
        return zoomed;
    }

    private BufferedImage drawCrosshair(BufferedImage img) {
        int w = img.getWidth();
        int h = img.getHeight();
        int cx = w / 2;
        int cy = h / 2;

        // Asegurar copia editable si no se ha creado una nueva imagen en pasos previos
        BufferedImage canvas = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = canvas.createGraphics();
        g2d.drawImage(img, 0, 0, null);

        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Sombra sutil oscura para visibilidad sobre fondos blancos (soldaduras, papel, luz LED)
        g2d.setColor(new Color(0, 0, 0, 140));
        g2d.setStroke(new BasicStroke(3f));
        g2d.drawLine(0, cy, w, cy);
        g2d.drawLine(cx, 0, cx, h);

        // Línea principal verde técnico semitransparente
        g2d.setColor(new Color(0, 255, 100, 210));
        g2d.setStroke(new BasicStroke(1.2f));
        g2d.drawLine(0, cy, w, cy);
        g2d.drawLine(cx, 0, cx, h);

        // Anillo central de precisión
        int radius = 35;
        g2d.drawOval(cx - radius, cy - radius, radius * 2, radius * 2);

        // Marcas de graduación (ticks cada 40px)
        int tickSpacing = 40;
        int tickHalfSize = 5;
        for (int x = cx + tickSpacing; x < w; x += tickSpacing) {
            g2d.drawLine(x, cy - tickHalfSize, x, cy + tickHalfSize);
        }
        for (int x = cx - tickSpacing; x > 0; x -= tickSpacing) {
            g2d.drawLine(x, cy - tickHalfSize, x, cy + tickHalfSize);
        }
        for (int y = cy + tickSpacing; y < h; y += tickSpacing) {
            g2d.drawLine(cx - tickHalfSize, y, cx + tickHalfSize, y);
        }
        for (int y = cy - tickSpacing; y > 0; y -= tickSpacing) {
            g2d.drawLine(cx - tickHalfSize, y, cx + tickHalfSize, y);
        }

        g2d.dispose();
        return canvas;
    }

    public void reset() {
        this.zoom = 1.0;
        this.rotationDegrees = 0;
        this.contrast = 1.0f;
        this.brightness = 0.0f;
    }

    // Getters y Setters
    public double getZoom() {
        return zoom;
    }

    public void setZoom(double zoom) {
        this.zoom = Math.max(1.0, Math.min(4.0, zoom));
    }

    public int getRotationDegrees() {
        return rotationDegrees;
    }

    public void rotateClockwise() {
        this.rotationDegrees = (this.rotationDegrees + 90) % 360;
    }

    public float getContrast() {
        return contrast;
    }

    public void setContrast(float contrast) {
        this.contrast = contrast;
    }

    public float getBrightness() {
        return brightness;
    }

    public void setBrightness(float brightness) {
        this.brightness = brightness;
    }

    public boolean isShowCrosshair() {
        return showCrosshair;
    }

    public void setShowCrosshair(boolean showCrosshair) {
        this.showCrosshair = showCrosshair;
    }
}
