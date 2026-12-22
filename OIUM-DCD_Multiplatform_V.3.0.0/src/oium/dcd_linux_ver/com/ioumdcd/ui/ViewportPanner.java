package oium.dcd_linux_ver.com.ioumdcd.ui;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

public class ViewportPanner extends MouseAdapter {
    private final JViewport viewport;
    private final Component targetComponent;
    private Point origin;

    public ViewportPanner(JScrollPane scrollPane, Component targetComponent) {
        this.viewport = scrollPane.getViewport();
        this.targetComponent = targetComponent;
    }

    public static void attach(JScrollPane scrollPane, Component targetComponent) {
        ViewportPanner panner = new ViewportPanner(scrollPane, targetComponent);
        targetComponent.addMouseListener(panner);
        targetComponent.addMouseMotionListener(panner);
    }

    @Override
    public void mousePressed(MouseEvent e) {
        if (SwingUtilities.isMiddleMouseButton(e)) {
            origin = new Point(e.getPoint());
            targetComponent.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        }
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        if (origin != null && SwingUtilities.isMiddleMouseButton(e)) {
            Point viewPos = viewport.getViewPosition();
            int deltaX = origin.x - e.getX();
            int deltaY = origin.y - e.getY();

            int newX = viewPos.x + deltaX;
            int newY = viewPos.y + deltaY;

            // Limitar el desplazamiento a los bordes reales de la imagen
            int maxX = Math.max(0, targetComponent.getWidth() - viewport.getWidth());
            int maxY = Math.max(0, targetComponent.getHeight() - viewport.getHeight());

            newX = Math.max(0, Math.min(newX, maxX));
            newY = Math.max(0, Math.min(newY, maxY));

            viewport.setViewPosition(new Point(newX, newY));
        }
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        if (SwingUtilities.isMiddleMouseButton(e)) {
            origin = null;
            targetComponent.setCursor(Cursor.getDefaultCursor());
        }
    }
}
