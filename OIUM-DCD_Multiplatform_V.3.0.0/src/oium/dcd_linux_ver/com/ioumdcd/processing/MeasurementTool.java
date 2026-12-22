package oium.dcd_linux_ver.com.ioumdcd.processing;

import java.awt.*;
import java.awt.image.BufferedImage;

public class MeasurementTool {

    private boolean enabled = false;
    private Point startPoint; // En coordenadas sin zoom (1.0x)
    private Point endPoint;   // En coordenadas sin zoom (1.0x)

    // Calibración: cuántos píxeles equivalen a 1 mm (por defecto 0 = sin calibrar, muestra px)
    private double pixelsPerMm = 0.0;
    private String unit = "mm";

    public void setStartPoint(Point viewPoint, double currentZoom) {
        this.startPoint = toBaseCoordinates(viewPoint, currentZoom);
        this.endPoint = null;
    }

    public void setEndPoint(Point viewPoint, double currentZoom) {
        if (this.startPoint != null) {
            this.endPoint = toBaseCoordinates(viewPoint, currentZoom);
        }
    }

    public void clear() {
        this.startPoint = null;
        this.endPoint = null;
    }

    private Point toBaseCoordinates(Point p, double zoom) {
        int x = (int) Math.round(p.x / zoom);
        int y = (int) Math.round(p.y / zoom);
        return new Point(x, y);
    }

    public double getPixelDistance() {
        if (startPoint == null || endPoint == null) {
            return 0.0;
        }
        return startPoint.distance(endPoint);
    }

    public String getFormattedDistance() {
        double px = getPixelDistance();
        if (pixelsPerMm > 0) {
            double realDistance = px / pixelsPerMm;
            return String.format("%.2f %s (%.1f px) [⚠ Válido solo sin mover enfoque/zoom óptico]", realDistance, unit, px);
        }
        return String.format("%.1f px (Sin calibrar)", px);
    }

    public void calibrateWithKnownDistance(double knownRealLength, String unitName) {
        double px = getPixelDistance();
        if (px > 0 && knownRealLength > 0) {
            this.pixelsPerMm = px / knownRealLength;
            this.unit = unitName;
        }
    }

    public void resetCalibration() {
        this.pixelsPerMm = 0.0;
        this.unit = "mm";
    }

    public BufferedImage drawOverlay(BufferedImage img, double currentZoom) {
        if (!enabled || startPoint == null) {
            return img;
        }

        int w = img.getWidth();
        int h = img.getHeight();
        BufferedImage canvas = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = canvas.createGraphics();
        g2d.drawImage(img, 0, 0, null);
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        int x1 = (int) Math.round(startPoint.x * currentZoom);
        int y1 = (int) Math.round(startPoint.y * currentZoom);

        // Dibujar punto inicial
        drawAnchor(g2d, x1, y1);

        if (endPoint != null) {
            int x2 = (int) Math.round(endPoint.x * currentZoom);
            int y2 = (int) Math.round(endPoint.y * currentZoom);

            // Sombra oscura para contraste
            g2d.setColor(new Color(0, 0, 0, 170));
            g2d.setStroke(new BasicStroke(4f));
            g2d.drawLine(x1, y1, x2, y2);

            // Línea de medición amarilla de alta visibilidad
            g2d.setColor(new Color(255, 220, 0));
            g2d.setStroke(new BasicStroke(2f));
            g2d.drawLine(x1, y1, x2, y2);

            drawAnchor(g2d, x2, y2);

            // Etiqueta flotante con la medida en el centro de la línea
            String label = getFormattedDistance();
            g2d.setFont(new Font("SansSerif", Font.BOLD, 13));
            FontMetrics fm = g2d.getFontMetrics();
            int textW = fm.stringWidth(label);
            int textH = fm.getHeight();

            int midX = (x1 + x2) / 2;
            int midY = (y1 + y2) / 2 - 10;

            g2d.setColor(new Color(0, 0, 0, 190));
            g2d.fillRoundRect(midX - textW / 2 - 6, midY - textH + 4, textW + 12, textH + 2, 6, 6);

            g2d.setColor(new Color(255, 220, 0));
            g2d.drawString(label, midX - textW / 2, midY);
        }

        g2d.dispose();
        return canvas;
    }

    private void drawAnchor(Graphics2D g2d, int x, int y) {
        g2d.setColor(Color.BLACK);
        g2d.fillOval(x - 5, y - 5, 10, 10);
        g2d.setColor(new Color(255, 220, 0));
        g2d.fillOval(x - 3, y - 3, 6, 6);
    }

    // Getters y Setters
    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled) {
            clear();
        }
    }

    public boolean isCalibrated() {
        return pixelsPerMm > 0;
    }

    public void loadCalibration(double savedPixelsPerMm, String savedUnit) {
        if (savedPixelsPerMm > 0) {
            this.pixelsPerMm = savedPixelsPerMm;
            this.unit = (savedUnit != null && !savedUnit.isEmpty()) ? savedUnit : "mm";
        }
    }

    public double getPixelsPerMm() {
        return pixelsPerMm;
    }

    public String getUnit() {
        return unit;
    }
}
