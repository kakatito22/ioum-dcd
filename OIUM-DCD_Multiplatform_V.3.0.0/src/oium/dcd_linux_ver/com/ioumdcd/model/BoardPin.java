package oium.dcd_linux_ver.com.ioumdcd.model;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

public class BoardPin {

    public static final int MAX_IMAGES = 3;

    public enum Status {
        INFO("Inspección / Info", 0, 180, 255),
        OK("Verificado OK", 0, 200, 90),
        SUSPECT("Sospechoso / Revisar", 255, 190, 0),
        FAULTY("Defectuoso / Corto", 235, 50, 50),
        REPAIRED("Reparado", 170, 90, 255);

        private final String label;
        private final int r, g, b;

        Status(String label, int r, int g, int b) {
            this.label = label;
            this.r = r;
            this.g = g;
            this.b = b;
        }

        public String getLabel() { return label; }
        public Color getColor() { return new Color(r, g, b); }

        @Override
        public String toString() { return label; }
    }

    private int id;
    private int x;
    private int y;
    private String componentName;
    private Status status;
    private String notes;
    private final BufferedImage[] detailImages = new BufferedImage[MAX_IMAGES];

    public BoardPin(int id, int x, int y, String componentName, Status status, String notes, BufferedImage initialImage) {
        this.id = id;
        this.x = x;
        this.y = y;
        this.componentName = (componentName == null || componentName.trim().isEmpty()) ? ("Punto #" + id) : componentName.trim();
        this.status = (status != null) ? status : Status.INFO;
        this.notes = (notes != null) ? notes : "";
        if (initialImage != null) {
            this.detailImages[0] = initialImage;
        }
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public int getX() { return x; }
    public void setX(int x) { this.x = x; }
    public int getY() { return y; }
    public void setY(int y) { this.y = y; }
    public String getComponentName() { return componentName; }
    public void setComponentName(String componentName) { this.componentName = componentName; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public BufferedImage getDetailImage(int slot) {
        if (slot < 0 || slot >= MAX_IMAGES) return null;
        return detailImages[slot];
    }

    public void setDetailImage(int slot, BufferedImage img) {
        if (slot >= 0 && slot < MAX_IMAGES) {
            detailImages[slot] = img;
        }
    }

    public List<BufferedImage> getAllNonNullImages() {
        List<BufferedImage> list = new ArrayList<>();
        for (BufferedImage img : detailImages) {
            if (img != null) {
                list.add(img);
            }
        }
        return list;
    }

    public int getImageCount() {
        int count = 0;
        for (BufferedImage img : detailImages) {
            if (img != null) count++;
        }
        return count;
    }

    @Override
    public String toString() {
        return String.format("#%d — %s [%s] (%d/3 fotos)", id, componentName, status.getLabel(), getImageCount());
    }
}
