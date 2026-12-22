package oium.dcd_linux_ver.com.ioumdcd.processing;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

public class BoardMapper {

    public static class Tile {
        public final BufferedImage image;
        public int x;
        public int y;

        public Tile(BufferedImage image, int x, int y) {
            this.image = image;
            this.x = x;
            this.y = y;
        }
    }

    private final List<Tile> tiles = new ArrayList<>();

    public void reset() {
        tiles.clear();
    }

    public int getTileCount() {
        return tiles.size();
    }

    public List<Tile> getTiles() {
        return tiles;
    }

    public Tile getLastTile() {
        return tiles.isEmpty() ? null : tiles.get(tiles.size() - 1);
    }

    public Tile addFirstTile(BufferedImage img) {
        tiles.clear();
        Tile first = new Tile(copyRgb(img), 0, 0);
        tiles.add(first);
        return first;
    }

    public Tile addTileAt(BufferedImage img, int x, int y) {
        Tile t = new Tile(copyRgb(img), x, y);
        tiles.add(t);
        return t;
    }

    public void undoLastTile() {
        if (!tiles.isEmpty()) {
            tiles.remove(tiles.size() - 1);
        }
    }

    public Point autoAlignNear(BufferedImage newImg, int estX, int estY, int radiusX, int radiusY) {
        if (tiles.isEmpty()) {
            return new Point(0, 0);
        }

        int bestX = estX;
        int bestY = estY;
        double bestScore = Double.MAX_VALUE;

        // Búsqueda gruesa
        for (int dy = -radiusY; dy <= radiusY; dy += 4) {
            for (int dx = -radiusX; dx <= radiusX; dx += 4) {
                int candX = estX + dx;
                int candY = estY + dy;
                double score = computeOverlapError(newImg, candX, candY, 4);
                if (score < bestScore) {
                    bestScore = score;
                    bestX = candX;
                    bestY = candY;
                }
            }
        }

        // Refinamiento fino (1 px)
        int refineX = bestX;
        int refineY = bestY;
        int fineRx = Math.min(4, radiusX);
        int fineRy = Math.min(4, radiusY);
        for (int dy = -fineRy; dy <= fineRy; dy++) {
            for (int dx = -fineRx; dx <= fineRx; dx++) {
                int candX = refineX + dx;
                int candY = refineY + dy;
                double score = computeOverlapError(newImg, candX, candY, 2);
                if (score < bestScore) {
                    bestScore = score;
                    bestX = candX;
                    bestY = candY;
                }
            }
        }

        return new Point(bestX, bestY);
    }

    private double computeOverlapError(BufferedImage newImg, int candX, int candY, int step) {
        int nw = newImg.getWidth();
        int nh = newImg.getHeight();
        long totalDiff = 0;
        int samples = 0;

        for (Tile existing : tiles) {
            int ew = existing.image.getWidth();
            int eh = existing.image.getHeight();

            int overlapLeft = Math.max(candX, existing.x);
            int overlapTop = Math.max(candY, existing.y);
            int overlapRight = Math.min(candX + nw, existing.x + ew);
            int overlapBottom = Math.min(candY + nh, existing.y + eh);

            int ow = overlapRight - overlapLeft;
            int oh = overlapBottom - overlapTop;

            if (ow < 35 || oh < 35) {
                continue;
            }

            for (int y = overlapTop; y < overlapBottom; y += step) {
                for (int x = overlapLeft; x < overlapRight; x += step) {
                    int rgb1 = newImg.getRGB(x - candX, y - candY);
                    int rgb2 = existing.image.getRGB(x - existing.x, y - existing.y);

                    int rDiff = Math.abs(((rgb1 >> 16) & 0xFF) - ((rgb2 >> 16) & 0xFF));
                    int gDiff = Math.abs(((rgb1 >> 8) & 0xFF) - ((rgb2 >> 8) & 0xFF));
                    int bDiff = Math.abs((rgb1 & 0xFF) - (rgb2 & 0xFF));

                    totalDiff += (rDiff + gDiff + bDiff);
                    samples++;
                }
            }
        }

        if (samples < 80) {
            return Double.MAX_VALUE;
        }
        return (double) totalDiff / samples;
    }

    /**
     * Renderiza el mapa final dibujando desde la última captura hasta la primera,
     * garantizando que cada antecesor quede siempre POR ENCIMA de las capturas posteriores.
     */
    public BufferedImage renderComposite() {
        if (tiles.isEmpty()) {
            return null;
        }

        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;

        for (Tile t : tiles) {
            minX = Math.min(minX, t.x);
            minY = Math.min(minY, t.y);
            maxX = Math.max(maxX, t.x + t.image.getWidth());
            maxY = Math.max(maxY, t.y + t.image.getHeight());
        }

        int fullW = Math.max(1, maxX - minX);
        int fullH = Math.max(1, maxY - minY);

        BufferedImage result = new BufferedImage(fullW, fullH, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = result.createGraphics();
        g2d.setColor(new Color(20, 20, 24));
        g2d.fillRect(0, 0, fullW, fullH);

        // Dibujar de atrás hacia adelante: el tile #0 (antecesor) queda siempre encima
        for (int i = tiles.size() - 1; i >= 0; i--) {
            Tile t = tiles.get(i);
            int drawX = t.x - minX;
            int drawY = t.y - minY;
            if (i == tiles.size() - 1) {
                g2d.drawImage(t.image, drawX, drawY, null);
            } else {
                BufferedImage feathered = createFeatheredTile(t.image, 24);
                g2d.drawImage(feathered, drawX, drawY, null);
            }
        }

        g2d.dispose();
        return result;
    }

    private BufferedImage createFeatheredTile(BufferedImage src, int borderPx) {
        int w = src.getWidth();
        int h = src.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);

        for (int y = 0; y < h; y++) {
            float ay = 1.0f;
            if (y < borderPx) ay = (float) y / borderPx;
            else if (y >= h - borderPx) ay = (float) (h - 1 - y) / borderPx;

            for (int x = 0; x < w; x++) {
                float ax = 1.0f;
                if (x < borderPx) ax = (float) x / borderPx;
                else if (x >= w - borderPx) ax = (float) (w - 1 - x) / borderPx;

                float alpha = Math.max(0f, Math.min(1f, Math.min(ax, ay)));
                int alphaByte = Math.round(alpha * 255);
                int rgb = src.getRGB(x, y) & 0x00FFFFFF;
                out.setRGB(x, y, (alphaByte << 24) | rgb);
            }
        }
        return out;
    }

    private BufferedImage copyRgb(BufferedImage src) {
        BufferedImage copy = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = copy.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return copy;
    }
}
