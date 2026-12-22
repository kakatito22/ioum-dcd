package oium.dcd_linux_ver.com.ioumdcd.ui;

import oium.dcd_linux_ver.com.ioumdcd.config.AppConfig;
import oium.dcd_linux_ver.com.ioumdcd.processing.BoardMapper;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.function.Supplier;

public class BoardMapperDialog extends JDialog {

    private final AppConfig config;
    private final Supplier<BufferedImage> liveFrameSupplier;
    private final BoardMapper mapper = new BoardMapper();

    private File savedMapFile;
    private BufferedImage compositeImage;
    private int cursorX = 0;
    private int cursorY = 0;
    private int rowStartX = 0;
    private boolean startingNewRow = false;
    private int selectedTileIndex = -1;

    private double previewScale = 0.5;
    private Point dragStart;
    private int currentMinX = 0;
    private int currentMinY = 0;
    private static final int MARGIN = 50;

    private final JPanel canvasPanel;
    private final JScrollPane scrollPane;
    private final JPanel initialGuideBanner;
    private final JButton btnMapRow;
    private final JButton btnNewRowBelow;
    private final JButton btnAutoAlign;
    private final JButton btnUndoLast;
    private final JLabel lblInfo = new JLabel("Listo para iniciar mapeado.");
    private final JCheckBox chkLiveGhost = new JCheckBox("Mostrar vista previa en vivo", true);
    private final Timer refreshTimer;

    public BoardMapperDialog(Frame owner, AppConfig config, Supplier<BufferedImage> liveFrameSupplier) {
        super(owner, "Mapeado Panorámico de Placa Completa (Board Stitching)", true);
        this.config = config;
        this.liveFrameSupplier = liveFrameSupplier;

        // Aviso inicial visible únicamente antes de la primera captura
        initialGuideBanner = new JPanel(new BorderLayout(10, 0));
        initialGuideBanner.setBackground(new Color(255, 248, 220));
        initialGuideBanner.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(218, 185, 80)),
                BorderFactory.createEmptyBorder(8, 14, 8, 14)
        ));
        JLabel lblGuide = new JLabel("<html><b>Orden de mapeado:</b> Sitúa el microscopio en la <b>esquina superior izquierda</b> del componente y pulsa <b>Mapear en fila →</b>. Avanza horizontalmente capturando la fila y pulsa <b>Nueva fila debajo ↓</b> cuando quieras saltar al inicio izquierdo de la siguiente fila inferior.</html>");
        lblGuide.setForeground(new Color(80, 60, 0));
        initialGuideBanner.add(lblGuide, BorderLayout.CENTER);

        canvasPanel = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                renderCanvas((Graphics2D) g);
            }
        };
        canvasPanel.setBackground(new Color(24, 26, 30));
        canvasPanel.setPreferredSize(new Dimension(1000, 700));

        scrollPane = new JScrollPane(canvasPanel);
        scrollPane.getVerticalScrollBar().setUnitIncrement(20);
        scrollPane.getHorizontalScrollBar().setUnitIncrement(20);

        btnMapRow = new JButton("Mapear en fila →");
        btnNewRowBelow = new JButton("Nueva fila debajo ↓");
        btnAutoAlign = new JButton("Auto-encajar");
        btnUndoLast = new JButton("Deshacer última captura");

        setupControls();
        setupMouseAndKeys();
        updateUiState();

        refreshTimer = new Timer(60, e -> {
            updateCanvasPreferredSize();
            canvasPanel.repaint();
        });
        refreshTimer.start();

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                refreshTimer.stop();
            }
        });

        Rectangle screenBounds = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setBounds(screenBounds);

    }

    public File getSavedMapFile() {
        return savedMapFile;
    }

    public BufferedImage getCompositeImage() {
        return compositeImage;
    }

    private void setupControls() {
        setLayout(new BorderLayout());

        JToolBar topBar = new JToolBar();
        topBar.setFloatable(false);
        topBar.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));

        btnMapRow.setFont(btnMapRow.getFont().deriveFont(Font.BOLD));
        btnMapRow.setForeground(new Color(0, 110, 0));
        btnMapRow.addActionListener(e -> mapNextInRow());

        btnNewRowBelow.setFont(btnNewRowBelow.getFont().deriveFont(Font.BOLD));
        btnNewRowBelow.setForeground(new Color(0, 90, 170));
        btnNewRowBelow.addActionListener(e -> prepareNewRowBelow());

        btnAutoAlign.setToolTipText("Ajusta automáticamente la captura seleccionada o el marco en vivo");
        btnAutoAlign.addActionListener(e -> autoAlignActiveTarget());

        btnUndoLast.addActionListener(e -> {
            mapper.undoLastTile();
            selectedTileIndex = -1;
            startingNewRow = false;
            BoardMapper.Tile last = mapper.getLastTile();
            if (last != null) {
                cursorX = last.x + (int) Math.round(last.image.getWidth() * 0.75);
                cursorY = last.y;
            } else {
                cursorX = 0;
                cursorY = 0;
                rowStartX = 0;
            }
            updateUiState();
        });

        topBar.add(Box.createHorizontalGlue());
        topBar.add(btnMapRow);
        topBar.add(Box.createHorizontalStrut(10));
        topBar.add(btnNewRowBelow);
        topBar.add(Box.createHorizontalStrut(16));
        topBar.add(new JSeparator(SwingConstants.VERTICAL) {
            @Override
            public Dimension getMaximumSize() {
                return new Dimension(2, 24);
            }
        });
        topBar.add(Box.createHorizontalStrut(16));
        topBar.add(btnAutoAlign);
        topBar.add(Box.createHorizontalStrut(10));
        topBar.add(btnUndoLast);
        topBar.add(Box.createHorizontalGlue());

        JPanel northContainer = new JPanel(new BorderLayout());
        northContainer.add(topBar, BorderLayout.NORTH);
        northContainer.add(initialGuideBanner, BorderLayout.SOUTH);

        // Barra inferior
        JPanel bottomBar = new JPanel(new BorderLayout(10, 0));
        bottomBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, Color.LIGHT_GRAY),
                BorderFactory.createEmptyBorder(5, 10, 5, 10)
        ));

        JPanel rightBottom = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        JButton btnZoomOut = new JButton("Vista -");
        btnZoomOut.addActionListener(e -> {
            previewScale = Math.max(0.15, previewScale - 0.1);
            updateCanvasPreferredSize();
        });
        JButton btnZoomIn = new JButton("Vista +");
        btnZoomIn.addActionListener(e -> {
            previewScale = Math.min(1.5, previewScale + 0.1);
            updateCanvasPreferredSize();
        });

        JButton btnExportPng = new JButton("Exportar Mapa Completo (PNG)");
        btnExportPng.setFont(btnExportPng.getFont().deriveFont(Font.BOLD));
        btnExportPng.addActionListener(e -> exportFullMap());

        rightBottom.add(chkLiveGhost);
        rightBottom.add(btnZoomOut);
        rightBottom.add(btnZoomIn);
        rightBottom.add(btnExportPng);

        bottomBar.add(lblInfo, BorderLayout.CENTER);
        bottomBar.add(rightBottom, BorderLayout.EAST);

        add(northContainer, BorderLayout.NORTH);
        add(scrollPane, BorderLayout.CENTER);
        add(bottomBar, BorderLayout.SOUTH);
    }

    private void setupMouseAndKeys() {
        canvasPanel.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                canvasPanel.requestFocusInWindow();
                dragStart = e.getPoint();

                if (mapper.getTileCount() == 0) {
                    return;
                }

                int clickWorldX = currentMinX + (int) Math.round((e.getX() - MARGIN) / previewScale);
                int clickWorldY = currentMinY + (int) Math.round((e.getY() - MARGIN) / previewScale);

                // Buscar de menor a mayor índice porque los antecesores (0, 1, 2...) están encima
                List<BoardMapper.Tile> tiles = mapper.getTiles();
                int hitIndex = -1;
                for (int i = 0; i < tiles.size(); i++) {
                    BoardMapper.Tile t = tiles.get(i);
                    Rectangle r = new Rectangle(t.x, t.y, t.image.getWidth(), t.image.getHeight());
                    if (r.contains(clickWorldX, clickWorldY)) {
                        hitIndex = i;
                        break;
                    }
                }

                selectedTileIndex = hitIndex;
                updateUiState();
            }
        });

        canvasPanel.addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseDragged(MouseEvent e) {
                if (dragStart == null || mapper.getTileCount() == 0) {
                    return;
                }
                int dx = (int) Math.round((e.getX() - dragStart.x) / previewScale);
                int dy = (int) Math.round((e.getY() - dragStart.y) / previewScale);

                if (selectedTileIndex >= 0 && selectedTileIndex < mapper.getTileCount()) {
                    BoardMapper.Tile selected = mapper.getTiles().get(selectedTileIndex);
                    selected.x += dx;
                    selected.y += dy;
                } else {
                    cursorX += dx;
                    cursorY += dy;
                }
                dragStart = e.getPoint();
            }
        });

        canvasPanel.setFocusable(true);
        canvasPanel.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                int step = e.isShiftDown() ? 15 : 1;
                int dx = 0, dy = 0;

                switch (e.getKeyCode()) {
                    case KeyEvent.VK_LEFT ->
                        dx = -step;
                    case KeyEvent.VK_RIGHT ->
                        dx = step;
                    case KeyEvent.VK_UP ->
                        dy = -step;
                    case KeyEvent.VK_DOWN ->
                        dy = step;
                    case KeyEvent.VK_ESCAPE -> {
                        selectedTileIndex = -1;
                        updateUiState();
                        return;
                    }
                    default -> {
                        return;
                    }
                }
                if (selectedTileIndex >= 0 && selectedTileIndex < mapper.getTileCount()) {
                    BoardMapper.Tile selected = mapper.getTiles().get(selectedTileIndex);
                    selected.x += dx;
                    selected.y += dy;
                    updateUiState();
                } else if (mapper.getTileCount() > 0) {
                    cursorX += dx;
                    cursorY += dy;
                }
            }
        });
    }

    /**
     * Botón 1: Captura el origen (si es la primera) o añade la siguiente
     * sección de la fila hacia la derecha.
     */
    private void mapNextInRow() {
        BufferedImage frame = liveFrameSupplier.get();
        if (frame == null) {
            return;
        }
// Caso 1: Primera captura (Origen superior izquierdo)
        if (mapper.getTileCount() == 0) {
            mapper.addFirstTile(frame);
            rowStartX = 0;
            cursorX = (int) Math.round(frame.getWidth() * 0.75);
            cursorY = 0;
            startingNewRow = false;
            selectedTileIndex = -1;
            updateUiState();
            canvasPanel.requestFocusInWindow();
            return;
        }
// Caso 2: Primera captura de una nueva fila inferior (saltada previamente con 'Nueva fila debajo ↓')
        if (startingNewRow) {
// Alineamos verticalmente con solape superior del 25% respecto a la fila anterior, manteniendo X en rowStartX
            int estX = rowStartX;
            int estY = getMaxBottomY() - (int) Math.round(frame.getHeight() * 0.25);
            Point aligned = mapper.autoAlignNear(frame, estX, estY, 25, 75);
            BoardMapper.Tile added = mapper.addTileAt(frame, aligned.x, aligned.y);
            rowStartX = added.x;
            startingNewRow = false;
            selectedTileIndex = mapper.getTileCount() - 1;
// Preparar siguiente preview a la derecha de esta nueva fila
            cursorX = added.x + (int) Math.round(added.image.getWidth() * 0.75);
            cursorY = added.y;
            updateUiState();
            scrollToWorldPoint(added.x + added.image.getWidth() / 2, added.y + added.image.getHeight() / 2);
            canvasPanel.requestFocusInWindow();
            return;
        }
// Caso 3: Continuación horizontal normal en la fila actual (tolerancia Y estricta para que no suba)
        BoardMapper.Tile last = mapper.getLastTile();
        int estX = last.x + (int) Math.round(last.image.getWidth() * 0.75);
        int estY = last.y;
        Point aligned = mapper.autoAlignNear(frame, estX, estY, 80, 16);
// Asegurar que la fila no sube por encima de su antecesora ni queda más arriba de rowStartY
        int finalY = Math.max(last.y - 12, aligned.y);
        BoardMapper.Tile added = mapper.addTileAt(frame, aligned.x, finalY);
        selectedTileIndex = mapper.getTileCount() - 1;
        cursorX = added.x + (int) Math.round(added.image.getWidth() * 0.75);
        cursorY = added.y;
        updateUiState();
        scrollToWorldPoint(added.x + added.image.getWidth() / 2, added.y + added.image.getHeight() / 2);
        canvasPanel.requestFocusInWindow();
    }

    /**
     * Botón 2: Salta el preview en vivo justo debajo de la fila actual (en la
     * columna izquierda) sin solapar aún las imágenes para que puedas
     * posicionar la placa cómodamente.
     */
    private void prepareNewRowBelow() {
        BufferedImage frame = liveFrameSupplier.get();
        if (frame == null || mapper.getTileCount() == 0) {
            return;
        }
        int bottomOfRows = getMaxBottomY();
        cursorX = rowStartX;
//        cursorY = bottomOfRows + 12; // Justo debajo de la fila anterior, sin solapar
        cursorY = bottomOfRows - (int) Math.round(frame.getHeight() * 0.20);
        startingNewRow = true;
        selectedTileIndex = -1;
        updateUiState();
        scrollToWorldPoint(cursorX + frame.getWidth() / 2, cursorY + frame.getHeight() / 2);
        canvasPanel.requestFocusInWindow();
    }

    private int getMaxBottomY() {
        int maxBottom = 0;
        for (BoardMapper.Tile t : mapper.getTiles()) {
            maxBottom = Math.max(maxBottom, t.y + t.image.getHeight());
        }
        return maxBottom;
    }

    private void autoAlignActiveTarget() {
        if (mapper.getTileCount() == 0) {
            return;
        }
        if (selectedTileIndex > 0 && selectedTileIndex < mapper.getTileCount()) {
            List<BoardMapper.Tile> all = mapper.getTiles();
            BoardMapper.Tile target = all.get(selectedTileIndex);
            BoardMapper tempMapper = new BoardMapper();
            for (int i = 0; i < all.size(); i++) {
                if (i != selectedTileIndex) {
                    tempMapper.addTileAt(all.get(i).image, all.get(i).x, all.get(i).y);
                }
            }
            Point best = tempMapper.autoAlignNear(target.image, target.x, target.y, 75, 45);
            target.x = best.x;
            target.y = best.y;
            updateUiState();
        } else {
            BufferedImage frame = liveFrameSupplier.get();
            if (frame != null) {
                Point best = mapper.autoAlignNear(frame, cursorX, cursorY, 75, 45);
                cursorX = best.x;
                cursorY = best.y;
                lblInfo.setText("Vista previa auto-alineada en (" + cursorX + ", " + cursorY + ").");
            }
        }
    }

    private void updateUiState() {
        int count = mapper.getTileCount();
        boolean hasOrigin = count > 0;
        initialGuideBanner.setVisible(!hasOrigin);
        btnNewRowBelow.setEnabled(hasOrigin);
        btnAutoAlign.setEnabled(hasOrigin);
        btnUndoLast.setEnabled(hasOrigin);
        if (!hasOrigin) {
            lblInfo.setText("Sitúa el microscopio en la esquina superior izquierda y pulsa 'Mapear en fila →'.");
        } else if (startingNewRow) {
            lblInfo.setText("Nueva fila preparada abajo a la izquierda: alinea la placa dejando ~25% de solape superior y pulsa 'Mapear en fila →'.");
        } else if (selectedTileIndex >= 0 && selectedTileIndex < count) {
            BoardMapper.Tile t = mapper.getTiles().get(selectedTileIndex);
            lblInfo.setText(String.format("Sección #%d seleccionada — Arrastra con ratón o usa Flechas para ajuste fino (Esc = soltar).",
                    selectedTileIndex + 1));
        } else {
            lblInfo.setText(String.format("Secciones mapeadas: %d | Haz clic sobre cualquier captura para seleccionarla y ajustarla.", count));
        }
    }

    private void updateCanvasPreferredSize() {
        int minX = 0, minY = 0;
        int maxX = 800, maxY = 600;
        for (BoardMapper.Tile t : mapper.getTiles()) {
            minX = Math.min(minX, t.x);
            minY = Math.min(minY, t.y);
            maxX = Math.max(maxX, t.x + t.image.getWidth());
            maxY = Math.max(maxY, t.y + t.image.getHeight());
        }
        BufferedImage live = liveFrameSupplier.get();
        if (live != null) {
            minX = Math.min(minX, cursorX);
            minY = Math.min(minY, cursorY);
            maxX = Math.max(maxX, cursorX + live.getWidth());
            maxY = Math.max(maxY, cursorY + live.getHeight());
        }
        this.currentMinX = minX;
        this.currentMinY = minY;
        int prefW = MARGIN * 2 + (int) Math.round((maxX - minX) * previewScale) + 220;
        int prefH = MARGIN * 2 + (int) Math.round((maxY - minY) * previewScale) + 220;
        Dimension current = canvasPanel.getPreferredSize();
        if (Math.abs(current.width - prefW) > 10 || Math.abs(current.height - prefH) > 10) {
            canvasPanel.setPreferredSize(new Dimension(prefW, prefH));
            canvasPanel.revalidate();
        }
    }

    private void scrollToWorldPoint(int worldX, int worldY) {
        updateCanvasPreferredSize();
        int viewX = MARGIN + (int) Math.round((worldX - currentMinX) * previewScale);
        int viewY = MARGIN + (int) Math.round((worldY - currentMinY) * previewScale);
        Rectangle visible = canvasPanel.getVisibleRect();
        Rectangle target = new Rectangle(
                Math.max(0, viewX - visible.width / 2),
                Math.max(0, viewY - visible.height / 2),
                visible.width,
                visible.height
        );
        canvasPanel.scrollRectToVisible(target);
    }

    private void renderCanvas(Graphics2D g2d) {
        g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);

        List<BoardMapper.Tile> tiles = mapper.getTiles();

        // 1. Dibujar las capturas ya fijadas (de atrás hacia adelante: cada antecesora queda POR ENCIMA)
        for (int i = tiles.size() - 1; i >= 0; i--) {
            BoardMapper.Tile t = tiles.get(i);
            int dx = MARGIN + (int) Math.round((t.x - currentMinX) * previewScale);
            int dy = MARGIN + (int) Math.round((t.y - currentMinY) * previewScale);
            int dw = (int) Math.round(t.image.getWidth() * previewScale);
            int dh = (int) Math.round(t.image.getHeight() * previewScale);
            g2d.drawImage(t.image, dx, dy, dw, dh, null);

            if (i == selectedTileIndex) {
                g2d.setColor(new Color(0, 230, 255));
                g2d.setStroke(new BasicStroke(2.5f));
                g2d.drawRect(dx, dy, dw, dh);

                g2d.setColor(new Color(0, 0, 0, 185));
                g2d.fillRect(dx + 4, dy + 4, 62, 18);
                g2d.setColor(new Color(0, 230, 255));
                g2d.setFont(new Font("SansSerif", Font.BOLD, 11));
                g2d.drawString("Tile #" + (i + 1), dx + 9, dy + 17);
            } else {
                g2d.setColor(new Color(255, 255, 255, 55));
                g2d.setStroke(new BasicStroke(1f));
                g2d.drawRect(dx, dy, dw, dh);
            }
        }

        // 2. Dibujar la preview en vivo POR ENCIMA con 50% de opacidad para encajar las pistas fácilmente
        BufferedImage live = liveFrameSupplier.get();
        if (live != null && (tiles.isEmpty() || chkLiveGhost.isSelected())) {
            int lx = MARGIN + (int) Math.round((cursorX - currentMinX) * previewScale);
            int ly = MARGIN + (int) Math.round((cursorY - currentMinY) * previewScale);
            int lw = (int) Math.round(live.getWidth() * previewScale);
            int lh = (int) Math.round(live.getHeight() * previewScale);

            Composite oldComp = g2d.getComposite();
            if (!tiles.isEmpty()) {
                g2d.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.50f));
            }
            g2d.drawImage(live, lx, ly, lw, lh, null);
            g2d.setComposite(oldComp);

            g2d.setColor(new Color(255, 215, 0));
            g2d.setStroke(new BasicStroke(2f));
            g2d.drawRect(lx, ly, lw, lh);
        }
    }

    private void exportFullMap() {
        BufferedImage composite = mapper.renderComposite();
        if (composite == null) {
            JOptionPane.showMessageDialog(this, "Captura al menos una sección antes de exportar.", "Aviso", JOptionPane.WARNING_MESSAGE);
            return;
        }
        try {
            File dir = new File(config.getCapturesFolder());
            if (!dir.exists()) {
                dir.mkdirs();
            }
            String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
            File outFile = new File(dir, "mapa_placa_" + stamp + ".png");
            ImageIO.write(composite, "png", outFile);
            this.savedMapFile = outFile;
            this.compositeImage = composite;
            refreshTimer.stop();
            dispose();

        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Error al guardar el mapa: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

}
