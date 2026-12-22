package oium.dcd_linux_ver.com.ioumdcd.ui;

import oium.dcd_linux_ver.com.ioumdcd.config.AppConfig;
import oium.dcd_linux_ver.com.ioumdcd.model.BoardPin;
import oium.dcd_linux_ver.com.ioumdcd.model.BoardProject;
import oium.dcd_linux_ver.com.ioumdcd.model.MeasurementRecord;
import oium.dcd_linux_ver.com.ioumdcd.processing.BoardProjectIO;
import oium.dcd_linux_ver.com.ioumdcd.processing.ReportExporter;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class BoardInspectorDialog extends JDialog {

    private final AppConfig config;
    private final Supplier<BufferedImage> liveFrameSupplier;

    private BoardProject project;
    private File currentProjectFile;
    private BoardPin selectedPin;
    private int activePhotoSlot = 0; // 0, 1 o 2 (hasta 3 fotografías por componente)
    private boolean isUpdatingUI = false;

    private double zoom = 0.65;
    private Point panStart;
    private boolean addPinMode = false;

    private final JPanel mapCanvas;
    private final JScrollPane mapScrollPane;
    private final DefaultListModel<BoardPin> pinListModel = new DefaultListModel<>();
    private final JList<BoardPin> pinList = new JList<>(pinListModel);

    // Campos de edición del punto seleccionado
    private final JTextField txtProjectTitle = new JTextField();
    private final JTextField txtBoardModel = new JTextField();
    private final JTextField txtCompName = new JTextField();
    private final JComboBox<BoardPin.Status> comboStatus = new JComboBox<>(BoardPin.Status.values());
    private final JTextArea txtPinNotes = new JTextArea(4, 22);
    private final JToggleButton[] slotButtons = new JToggleButton[BoardPin.MAX_IMAGES];
//    private final JLabel lblMacroPreview = new JLabel("Sin fotografía en esta ranura", SwingConstants.CENTER);
    private final JToggleButton btnToggleAddPin = new JToggleButton("+ Añadir Punto en Mapa");
    private final JLabel lblStatusBar = new JLabel("Listo.");
    private BufferedImage currentPreviewImage;
    private final JPanel macroPreviewPanel = new JPanel() {
        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2d = (Graphics2D) g;
            g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            int pw = getWidth();
            int ph = getHeight();
            g2d.setColor(new Color(20, 22, 26));
            g2d.fillRect(0, 0, pw, ph);

            if (currentPreviewImage == null) {
                g2d.setColor(Color.LIGHT_GRAY);
                String msg = "Sin fotografía en Foto " + (activePhotoSlot + 1);
                FontMetrics fm = g2d.getFontMetrics();
                g2d.drawString(msg, (pw - fm.stringWidth(msg)) / 2, ph / 2);
                return;
            }

            double scale = Math.min((double) pw / currentPreviewImage.getWidth(), (double) ph / currentPreviewImage.getHeight());
            int dw = Math.max(1, (int) Math.round(currentPreviewImage.getWidth() * scale));
            int dh = Math.max(1, (int) Math.round(currentPreviewImage.getHeight() * scale));
            int dx = (pw - dw) / 2;
            int dy = (ph - dh) / 2;
            g2d.drawImage(currentPreviewImage, dx, dy, dw, dh, null);
        }
    };

    public BoardInspectorDialog(Frame owner, AppConfig config, Supplier<BufferedImage> liveFrameSupplier, BoardProject initialProject) {
        super(owner, "Inspector Interactivo de Placa y Proyectos (.ioum)", false);
        this.config = config;
        this.liveFrameSupplier = liveFrameSupplier;
        this.project = initialProject;

        mapCanvas = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                renderBoardCanvas((Graphics2D) g);
            }
        };
        mapCanvas.setBackground(new Color(22, 24, 28));

        mapScrollPane = new JScrollPane(mapCanvas);
        mapScrollPane.getVerticalScrollBar().setUnitIncrement(20);
        mapScrollPane.getHorizontalScrollBar().setUnitIncrement(20);

        setupUI();
        setupInteractions();

        if (this.project != null) {
            loadProjectIntoUI(this.project);
        }

        // Abrir a pantalla completa
        Rectangle screenBounds = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setBounds(screenBounds);
    }

    private void setupUI() {
        setLayout(new BorderLayout());

        // Barra superior CENTRADA
        JToolBar topBar = new JToolBar();
        topBar.setFloatable(false);
        topBar.setBorder(BorderFactory.createEmptyBorder(5, 8, 5, 8));

        JButton btnLoadMapImage = new JButton("Nuevo desde Imagen/Mapa...");
        btnLoadMapImage.addActionListener(e -> createNewFromImageFile());

        JButton btnOpenProject = new JButton("Abrir Proyecto (.ioum)");
        btnOpenProject.addActionListener(e -> openProjectFile());

        JButton btnSaveProject = new JButton("Guardar Proyecto (.ioum)");
        btnSaveProject.setFont(btnSaveProject.getFont().deriveFont(Font.BOLD));
        btnSaveProject.addActionListener(e -> saveProjectFile());

        btnToggleAddPin.setFont(btnToggleAddPin.getFont().deriveFont(Font.BOLD));
        btnToggleAddPin.setForeground(new Color(0, 115, 0));
        btnToggleAddPin.addActionListener(e -> {
            if (project == null || project.getBoardMapImage() == null) {
                btnToggleAddPin.setSelected(false);
                JOptionPane.showMessageDialog(this, "Carga primero un mapa de placa o abre un proyecto (.ioum).", "Aviso", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            addPinMode = btnToggleAddPin.isSelected();
            mapCanvas.setCursor(addPinMode ? Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR) : Cursor.getDefaultCursor());
            lblStatusBar.setText(addPinMode
                    ? "MODO AÑADIR PUNTO ACTIVO: Haz clic sobre el componente en el mapa de la placa."
                    : "Haz clic en un marcador para ver sus fotos y notas, o arrastra para mover el mapa.");
        });

        JButton btnZoomOut = new JButton("Zoom -");
        btnZoomOut.addActionListener(e -> setCanvasZoom(zoom - 0.15));

        JButton btnZoomIn = new JButton("Zoom +");
        btnZoomIn.addActionListener(e -> setCanvasZoom(zoom + 0.15));

        JButton btnExportHtml = new JButton("Exportar Informe HTML");
        btnExportHtml.addActionListener(e -> exportProjectReport());

        topBar.add(Box.createHorizontalGlue());
        topBar.add(btnLoadMapImage);
        topBar.add(Box.createHorizontalStrut(6));
        topBar.add(btnOpenProject);
        topBar.add(Box.createHorizontalStrut(6));
        topBar.add(btnSaveProject);
        topBar.add(Box.createHorizontalStrut(14));
        topBar.add(btnToggleAddPin);
        topBar.add(Box.createHorizontalStrut(14));
        topBar.add(btnZoomOut);
        topBar.add(Box.createHorizontalStrut(4));
        topBar.add(btnZoomIn);
        topBar.add(Box.createHorizontalStrut(14));
        topBar.add(btnExportHtml);
        topBar.add(Box.createHorizontalGlue());

        // Panel Derecho
        JPanel rightPanel = new JPanel(new BorderLayout(8, 8));
        rightPanel.setPreferredSize(new Dimension(415, 0));
        rightPanel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 10));

        // 1. Cabecera del proyecto
        JPanel projHeader = new JPanel(new GridLayout(0, 1, 3, 3));
        projHeader.setBorder(BorderFactory.createTitledBorder("Datos de la Placa / Proyecto"));
        projHeader.add(new JLabel("Título del proyecto:"));
        projHeader.add(txtProjectTitle);
        projHeader.add(new JLabel("Modelo de placa / PCB:"));
        projHeader.add(txtBoardModel);

        // 2. Lista de puntos registrados
        pinList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        pinList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && !isUpdatingUI) {
                BoardPin sel = pinList.getSelectedValue();
                if (sel != null && sel != selectedPin) {
                    selectPin(sel, true);
                }
            }
        });
        JScrollPane listScroll = new JScrollPane(pinList);
        listScroll.setPreferredSize(new Dimension(0, 115));
        listScroll.setBorder(BorderFactory.createTitledBorder("Componentes marcados en placa"));

        // 3. Ficha del componente seleccionado
        JPanel detailPanel = new JPanel(new BorderLayout(6, 6));
        detailPanel.setBorder(BorderFactory.createTitledBorder("Ficha del Componente (Hasta 3 fotos)"));

        JPanel fieldsPanel = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(2, 3, 2, 3);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        txtPinNotes.setLineWrap(true);
        txtPinNotes.setWrapStyleWord(true);

        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 0;
        fieldsPanel.add(new JLabel("Componente:"), gbc);
        gbc.gridx = 1;
        gbc.weightx = 1;
        fieldsPanel.add(txtCompName, gbc);

        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.weightx = 0;
        fieldsPanel.add(new JLabel("Estado:"), gbc);
        gbc.gridx = 1;
        gbc.weightx = 1;
        fieldsPanel.add(comboStatus, gbc);

        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.weightx = 0;
        gbc.anchor = GridBagConstraints.NORTHWEST;
        fieldsPanel.add(new JLabel("Notas:"), gbc);
        gbc.gridx = 1;
        gbc.weightx = 1;
        fieldsPanel.add(new JScrollPane(txtPinNotes), gbc);

        // Selector de ranura de fotografía (Foto 1, Foto 2, Foto 3)
        JPanel slotBar = new JPanel(new GridLayout(1, BoardPin.MAX_IMAGES, 5, 0));
        ButtonGroup slotGroup = new ButtonGroup();
        for (int i = 0; i < BoardPin.MAX_IMAGES; i++) {
            final int slotIndex = i;
            JToggleButton btnSlot = new JToggleButton("Foto " + (i + 1));
            btnSlot.setFocusPainted(false);
            btnSlot.addActionListener(e -> switchPhotoSlot(slotIndex));
            slotButtons[i] = btnSlot;
            slotGroup.add(btnSlot);
            slotBar.add(btnSlot);
        }
        slotButtons[0].setSelected(true);

//        lblMacroPreview.setOpaque(true);
//        lblMacroPreview.setBackground(Color.BLACK);
//        lblMacroPreview.setForeground(Color.LIGHT_GRAY);
//        lblMacroPreview.setPreferredSize(new Dimension(370, 195));
//        lblMacroPreview.setBorder(BorderFactory.createLineBorder(Color.DARK_GRAY));
        macroPreviewPanel.setPreferredSize(new Dimension(370, 200));
        macroPreviewPanel.setBorder(BorderFactory.createLineBorder(Color.DARK_GRAY));

        JButton btnCaptureLiveMacro = new JButton("Capturar Macro (Microscopio)");
        btnCaptureLiveMacro.setFont(btnCaptureLiveMacro.getFont().deriveFont(Font.BOLD));
        btnCaptureLiveMacro.setForeground(new Color(0, 100, 180));
        btnCaptureLiveMacro.addActionListener(e -> openLiveMacroCapturePopup());

        JButton btnLoadMacroFile = new JButton("Importar Foto...");
        btnLoadMacroFile.addActionListener(e -> importMacroFromFileForSelectedPin());

        JButton btnClearPhotoSlot = new JButton("Quitar Foto Actual");
        btnClearPhotoSlot.addActionListener(e -> clearCurrentPhotoSlot());
        JButton btnApplyPinChanges = new JButton("Guardar Ficha");
        btnApplyPinChanges.addActionListener(e -> {
            saveCurrentPinEdits();
            lblStatusBar.setText("Ficha actualizada.");
        });
        JButton btnDeletePin = new JButton("Eliminar Punto");
        btnDeletePin.setForeground(new Color(180, 0, 0));
        btnDeletePin.addActionListener(e -> deleteSelectedPin());
        JPanel macroButtons = new JPanel(new GridLayout(3, 2, 5, 4));
        macroButtons.add(btnCaptureLiveMacro);
        macroButtons.add(btnLoadMacroFile);
        macroButtons.add(btnClearPhotoSlot);
        macroButtons.add(btnApplyPinChanges);
        macroButtons.add(new JLabel(""));
        macroButtons.add(btnDeletePin);
        JPanel photoSection = new JPanel(new BorderLayout(4, 4));
        photoSection.add(slotBar, BorderLayout.NORTH);
//        photoSection.add(lblMacroPreview, BorderLayout.CENTER);
        photoSection.add(macroPreviewPanel, BorderLayout.CENTER);

        photoSection.add(macroButtons, BorderLayout.SOUTH);
        detailPanel.add(fieldsPanel, BorderLayout.NORTH);
        detailPanel.add(photoSection, BorderLayout.CENTER);
        JPanel topRightStack = new JPanel(new BorderLayout(0, 6));
        topRightStack.add(projHeader, BorderLayout.NORTH);
        topRightStack.add(listScroll, BorderLayout.CENTER);
        rightPanel.add(topRightStack, BorderLayout.NORTH);
        rightPanel.add(detailPanel, BorderLayout.CENTER);
// Barra inferior
        JPanel bottomBar = new JPanel(new BorderLayout());
        bottomBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, Color.LIGHT_GRAY),
                BorderFactory.createEmptyBorder(4, 10, 4, 10)
        ));
        bottomBar.add(lblStatusBar, BorderLayout.CENTER);
        add(topBar, BorderLayout.NORTH);
        add(mapScrollPane, BorderLayout.CENTER);
        add(rightPanel, BorderLayout.EAST);
        add(bottomBar, BorderLayout.SOUTH);
    }

    private void switchPhotoSlot(int slotIndex) {
        this.activePhotoSlot = slotIndex;
        slotButtons[slotIndex].setSelected(true);
        refreshSlotButtonsAndPreview();
    }

    private void refreshSlotButtonsAndPreview() {
        for (int i = 0; i < BoardPin.MAX_IMAGES; i++) {
            boolean hasImg = (selectedPin != null && selectedPin.getDetailImage(i) != null);
            slotButtons[i].setText("Foto " + (i + 1) + (hasImg ? " ✓" : ""));
        }
        BufferedImage activeImg = (selectedPin != null) ? selectedPin.getDetailImage(activePhotoSlot) : null;
        updateMacroPreview(activeImg);
    }

    private void setupInteractions() {
        mapScrollPane.addMouseWheelListener(e -> {
            double step = (e.getWheelRotation() < 0) ? 0.12 : -0.12;
            setCanvasZoom(zoom + step);
            e.consume();
        });
        mapCanvas.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                panStart = e.getPoint();
                if (project == null || project.getBoardMapImage() == null) {
                    return;
                }
                int imgX = (int) Math.round(e.getX() / zoom);
                int imgY = (int) Math.round(e.getY() / zoom);
                if (SwingUtilities.isLeftMouseButton(e)) {
                    if (addPinMode) {
                        createNewPinAt(imgX, imgY);
                        return;
                    }
                    BoardPin hit = findPinNear(imgX, imgY, (int) Math.round(18 / zoom));
                    if (hit != null) {
                        selectPin(hit, false);
                    }
                }
            }
        });
        mapCanvas.addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseDragged(MouseEvent e) {
                if (panStart != null && !addPinMode) {
                    JViewport vp = mapScrollPane.getViewport();
                    Point viewPos = vp.getViewPosition();
                    viewPos.translate(panStart.x - e.getX(), panStart.y - e.getY());
                    mapCanvas.scrollRectToVisible(new Rectangle(viewPos, vp.getSize()));
                }
            }
        });
    }

    private void createNewPinAt(int imgX, int imgY) {
        BufferedImage map = project.getBoardMapImage();
        if (imgX < 0 || imgY < 0 || imgX >= map.getWidth() || imgY >= map.getHeight()) {
            return;
        }
        saveCurrentPinEdits();
        int nextId = project.getNextPinId();
        String enteredName = JOptionPane.showInputDialog(this,
                "Nombre o designador del componente (ej. U12, BIOS, Mosfet PQ4):",
                "Nuevo Punto de Inspección #" + nextId,
                JOptionPane.PLAIN_MESSAGE);
        if (enteredName == null) {
            return;
        }
        String finalName = enteredName.trim().isEmpty() ? ("Punto #" + nextId) : enteredName.trim();
        BoardPin newPin = new BoardPin(nextId, imgX, imgY, finalName, BoardPin.Status.INFO, "", null);
        project.getPins().add(newPin);
        btnToggleAddPin.setSelected(false);
        addPinMode = false;
        mapCanvas.setCursor(Cursor.getDefaultCursor());
        isUpdatingUI = true;
        try {
            this.selectedPin = newPin;
            this.activePhotoSlot = 0;
            slotButtons[0].setSelected(true);
            pinListModel.addElement(newPin);
            pinList.setSelectedValue(newPin, true);
            txtCompName.setText(newPin.getComponentName());
            comboStatus.setSelectedItem(newPin.getStatus());
            txtPinNotes.setText("");
            refreshSlotButtonsAndPreview();
        } finally {
            isUpdatingUI = false;
        }
        mapCanvas.repaint();
        lblStatusBar.setText("Punto #" + nextId + " (" + finalName + ") creado. Puedes capturar hasta 3 fotos macro para este punto.");
    }

    private BoardPin findPinNear(int imgX, int imgY, int radius) {
        for (BoardPin p : project.getPins()) {
            if (Math.hypot(p.getX() - imgX, p.getY() - imgY) <= Math.max(14, radius)) {
                return p;
            }
        }
        return null;
    }

    private void selectPin(BoardPin pin, boolean centerMapOnPin) {
        if (this.selectedPin != null && this.selectedPin != pin) {
            saveCurrentPinEdits();
        }
        isUpdatingUI = true;
        try {
            this.selectedPin = pin;
            this.activePhotoSlot = 0;
            slotButtons[0].setSelected(true);
            pinList.setSelectedValue(pin, true);
            txtCompName.setText(pin.getComponentName());
            comboStatus.setSelectedItem(pin.getStatus());
            txtPinNotes.setText(pin.getNotes());
            refreshSlotButtonsAndPreview();
        } finally {
            isUpdatingUI = false;
        }
        mapCanvas.repaint();
        if (centerMapOnPin) {
            int vx = (int) Math.round(pin.getX() * zoom);
            int vy = (int) Math.round(pin.getY() * zoom);
            Rectangle visible = mapCanvas.getVisibleRect();
            mapCanvas.scrollRectToVisible(new Rectangle(
                    Math.max(0, vx - visible.width / 2),
                    Math.max(0, vy - visible.height / 2),
                    visible.width, visible.height
            ));
        }
    }

    private void saveCurrentPinEdits() {
        if (selectedPin == null) {
            return;
        }
        String name = txtCompName.getText().trim();
        if (!name.isEmpty()) {
            selectedPin.setComponentName(name);
        }
        selectedPin.setStatus((BoardPin.Status) comboStatus.getSelectedItem());
        selectedPin.setNotes(txtPinNotes.getText());
        pinList.repaint();
        mapCanvas.repaint();
    }

    private void openLiveMacroCapturePopup() {
        if (selectedPin == null) {
            JOptionPane.showMessageDialog(this, "Selecciona o crea primero un punto en el mapa.", "Aviso", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        if (liveFrameSupplier == null || liveFrameSupplier.get() == null) {
            JOptionPane.showMessageDialog(this, "No hay señal en vivo del microscopio disponible.", "Aviso", JOptionPane.WARNING_MESSAGE);
            return;
        }
        int slotNumber = activePhotoSlot + 1;
        JDialog livePopup = new JDialog(this, "Visor Macro — " + selectedPin.getComponentName() + " (Foto " + slotNumber + " de 3)", true);
        livePopup.setLayout(new BorderLayout(8, 8));
        JLabel liveView = new JLabel("", SwingConstants.CENTER);
        liveView.setOpaque(true);
        liveView.setBackground(Color.BLACK);
        liveView.setPreferredSize(new Dimension(820, 560));
        final BufferedImage[] capturedHolder = new BufferedImage[1];
        Timer liveTimer = new Timer(50, e -> {
            BufferedImage frame = liveFrameSupplier.get();
            if (frame != null) {
                int vw = Math.max(1, liveView.getWidth());
                int vh = Math.max(1, liveView.getHeight());
                double scale = Math.min((double) vw / frame.getWidth(), (double) vh / frame.getHeight());
                int sw = Math.max(1, (int) Math.round(frame.getWidth() * scale));
                int sh = Math.max(1, (int) Math.round(frame.getHeight() * scale));
                Image scaled = frame.getScaledInstance(sw, sh, Image.SCALE_FAST);
                liveView.setIcon(new ImageIcon(scaled));
            }
        });
        liveTimer.start();
        JButton btnSnap = new JButton("Guardar en Foto " + slotNumber + " (Espacio)");
        btnSnap.setFont(btnSnap.getFont().deriveFont(Font.BOLD, 14f));
        btnSnap.setForeground(new Color(0, 120, 0));
        Runnable doCapture = () -> {
            BufferedImage frame = liveFrameSupplier.get();
            if (frame != null) {
                BufferedImage copy = new BufferedImage(frame.getWidth(), frame.getHeight(), BufferedImage.TYPE_INT_RGB);
                Graphics2D g = copy.createGraphics();
                g.drawImage(frame, 0, 0, null);
                g.dispose();
                capturedHolder[0] = copy;
            }
            liveTimer.stop();
            livePopup.dispose();
        };
        btnSnap.addActionListener(e -> doCapture.run());
        JButton btnCancel = new JButton("Cancelar (Esc)");
        btnCancel.addActionListener(e -> {
            liveTimer.stop();
            livePopup.dispose();
        });
        JRootPane root = livePopup.getRootPane();
        root.registerKeyboardAction(e -> doCapture.run(), KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        root.registerKeyboardAction(e -> {
            liveTimer.stop();
            livePopup.dispose();
        }, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        JPanel bottomBar = new JPanel(new FlowLayout(FlowLayout.CENTER, 15, 8));
        bottomBar.add(btnSnap);
        bottomBar.add(btnCancel);
        livePopup.add(new JLabel("  Enfoca el componente bajo el microscopio y pulsa Guardar en Foto " + slotNumber + " (o Espacio):"), BorderLayout.NORTH);
        livePopup.add(liveView, BorderLayout.CENTER);
        livePopup.add(bottomBar, BorderLayout.SOUTH);
        livePopup.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                liveTimer.stop();
            }
        });
        livePopup.pack();
        livePopup.setLocationRelativeTo(this);
        livePopup.setVisible(true);
        if (capturedHolder[0] != null) {
            selectedPin.setDetailImage(activePhotoSlot, capturedHolder[0]);
            refreshSlotButtonsAndPreview();
            pinList.repaint();
            lblStatusBar.setText("Foto " + slotNumber + " guardada para #" + selectedPin.getId() + " (" + selectedPin.getComponentName() + ").");
        }
    }

    private void importMacroFromFileForSelectedPin() {
        if (selectedPin == null) {
            return;
        }
        JFileChooser chooser = new JFileChooser(config.getCapturesFolder());
        chooser.setFileFilter(new FileNameExtensionFilter("Imágenes (PNG, JPG)", "png", "jpg", "jpeg"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                BufferedImage img = ImageIO.read(chooser.getSelectedFile());
                if (img != null) {
                    selectedPin.setDetailImage(activePhotoSlot, img);
                    refreshSlotButtonsAndPreview();
                    pinList.repaint();
                }
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Error cargando imagen: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void clearCurrentPhotoSlot() {
        if (selectedPin == null) {
            return;
        }
        selectedPin.setDetailImage(activePhotoSlot, null);
        refreshSlotButtonsAndPreview();
        pinList.repaint();
    }

    private void deleteSelectedPin() {
        if (selectedPin == null || project == null) {
            return;
        }
        isUpdatingUI = true;
        try {
            project.getPins().remove(selectedPin);
            pinListModel.removeElement(selectedPin);
            selectedPin = null;
            txtCompName.setText("");
            txtPinNotes.setText("");
            refreshSlotButtonsAndPreview();
        } finally {
            isUpdatingUI = false;
        }
        mapCanvas.repaint();
    }

//    private void updateMacroPreview(BufferedImage img) {
//        if (img == null) {
//            lblMacroPreview.setIcon(null);
//            lblMacroPreview.setText("Sin fotografía en Foto " + (activePhotoSlot + 1));
//            return;
//        }
//        int targetW = 360;
//        int targetH = (int) Math.round((double) img.getHeight() / img.getWidth() * targetW);
//        if (targetH > 190) {
//            targetH = 190;
//            targetW = (int) Math.round((double) img.getWidth() / img.getHeight() * targetH);
//        }
//        Image scaled = img.getScaledInstance(Math.max(1, targetW), Math.max(1, targetH), Image.SCALE_SMOOTH);
//        lblMacroPreview.setText(null);
//        lblMacroPreview.setIcon(new ImageIcon(scaled));
//    }
    
    private void updateMacroPreview(BufferedImage img) {
    this.currentPreviewImage = img;
    macroPreviewPanel.repaint();
}


    private void setCanvasZoom(double newZoom) {
        this.zoom = Math.max(0.15, Math.min(3.0, newZoom));
        updateCanvasSize();
        mapCanvas.repaint();
    }

    private void updateCanvasSize() {
        if (project == null || project.getBoardMapImage() == null) {
            mapCanvas.setPreferredSize(new Dimension(900, 650));
        } else {
            BufferedImage map = project.getBoardMapImage();
            int w = (int) Math.round(map.getWidth() * zoom);
            int h = (int) Math.round(map.getHeight() * zoom);
            mapCanvas.setPreferredSize(new Dimension(w, h));
        }
        mapCanvas.revalidate();
    }

    private void loadProjectIntoUI(BoardProject proj) {
        isUpdatingUI = true;
        try {
            this.project = proj;
            this.selectedPin = null;
            this.activePhotoSlot = 0;
            slotButtons[0].setSelected(true);
            txtProjectTitle.setText(proj.getProjectTitle());
            txtBoardModel.setText(proj.getBoardModel());
            pinListModel.clear();
            for (BoardPin p : proj.getPins()) {
                pinListModel.addElement(p);
            }
            updateCanvasSize();
        } finally {
            isUpdatingUI = false;
        }
        mapCanvas.repaint();
        if (!proj.getPins().isEmpty()) {
            selectPin(proj.getPins().get(0), false);
        } else {
            txtCompName.setText("");
            txtPinNotes.setText("");
            refreshSlotButtonsAndPreview();
        }
    }

    private void createNewFromImageFile() {
        JFileChooser chooser = new JFileChooser(config.getCapturesFolder());
        chooser.setDialogTitle("Seleccionar mapa o imagen general de la placa");
        chooser.setFileFilter(new FileNameExtensionFilter("Imágenes (PNG, JPG)", "png", "jpg", "jpeg"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                BufferedImage img = ImageIO.read(chooser.getSelectedFile());
                if (img != null) {
                    BoardProject newProj = new BoardProject(
                            chooser.getSelectedFile().getName().replaceFirst("[^.]+$", ""),
                            "",
                            "",
                            img
                    );
                    this.currentProjectFile = null;
                    loadProjectIntoUI(newProj);
                    lblStatusBar.setText("Mapa cargado. Pulsa '+ Añadir Punto en Mapa' para marcar componentes.");
                }
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Error abriendo imagen: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void openProjectFile() {
        JFileChooser chooser = new JFileChooser(config.getCapturesFolder());
        chooser.setDialogTitle("Abrir Proyecto de Placa (.ioum)");
        chooser.setFileFilter(new FileNameExtensionFilter("Proyectos IOUM-DCD (*.ioum)", "ioum"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                File f = chooser.getSelectedFile();
                BoardProject loaded = BoardProjectIO.loadProject(f);
                this.currentProjectFile = f;
                loadProjectIntoUI(loaded);
                lblStatusBar.setText("Proyecto cargado: " + f.getName());
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Error abriendo proyecto: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void saveProjectFile() {
        if (project == null || project.getBoardMapImage() == null) {
            JOptionPane.showMessageDialog(this, "No hay ningún mapa de placa cargado para guardar.", "Aviso", JOptionPane.WARNING_MESSAGE);
            return;
        }
        saveCurrentPinEdits();
        project.setProjectTitle(txtProjectTitle.getText().trim());
        project.setBoardModel(txtBoardModel.getText().trim());
        JFileChooser chooser = new JFileChooser(config.getCapturesFolder());
        chooser.setDialogTitle("Guardar Proyecto de Placa (.ioum)");
        chooser.setFileFilter(new FileNameExtensionFilter("Proyectos IOUM-DCD (*.ioum)", "ioum"));
        if (currentProjectFile != null) {
            chooser.setSelectedFile(currentProjectFile);
        } else {
            String safeName = project.getProjectTitle().replaceAll("[^a-zA-Z0-9.-]", "");
            chooser.setSelectedFile(new File(config.getCapturesFolder(), safeName + ".ioum"));
        }
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                File dest = chooser.getSelectedFile();
                if (!dest.getName().toLowerCase().endsWith(".ioum")) {
                    dest = new File(dest.getAbsolutePath() + ".ioum");
                }
                BoardProjectIO.saveProject(project, dest);
                this.currentProjectFile = dest;
                lblStatusBar.setText("Proyecto guardado correctamente: " + dest.getName());
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Error guardando proyecto: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

//    private void exportProjectReport() {
//        if (project == null || project.getBoardMapImage() == null) {
//            return;
//        }
//        saveCurrentPinEdits();
//        BufferedImage mapImg = project.getBoardMapImage();
//        BufferedImage annotatedMap = new BufferedImage(mapImg.getWidth(), mapImg.getHeight(), BufferedImage.TYPE_INT_RGB);
//        Graphics2D g = annotatedMap.createGraphics();
//        g.drawImage(mapImg, 0, 0, null);
//        drawPinsOnGraphics(g, 1.0);
//        g.dispose();
//        List records = new ArrayList<>();
//        StringBuilder notesSummary = new StringBuilder();
//        if (!txtBoardModel.getText().trim().isEmpty()) {
//            notesSummary.append("Modelo PCB: ").append(txtBoardModel.getText().trim()).append("\n\n");
//        }
//        for (BoardPin p : project.getPins()) {
//            notesSummary.append(String.format("• #%d %s (%s): %s\n", p.getId(), p.getComponentName(), p.getStatus().getLabel(), p.getNotes()));
//            int photoNum = 1;
//            for (BufferedImage img : p.getAllNonNullImages()) {
//                String label = String.format("%s (Foto %d) [%s] — %s",
//                        p.getComponentName(), photoNum, p.getStatus().getLabel(), p.getNotes());
//                records.add(new MeasurementRecord(p.getId(), label, 0, 0, "mm", false, 0, img));
//                photoNum++;
//            }
//        }
//        try {
//            File html = ReportExporter.exportHtmlAndCsvReport(
//                    new File(config.getCapturesFolder()),
//                    txtProjectTitle.getText().trim(),
//                    System.getProperty("user.name", ""),
//                    notesSummary.toString(),
//                    config.getDeviceName(),
//                    0,
//                    "mm",
//                    annotatedMap,
//                    records
//            );
//            Desktop.getDesktop().open(html);
//        } catch (Exception ex) {
//            JOptionPane.showMessageDialog(this, "Error exportando informe: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
//        }
//    }
    
    private void exportProjectReport() {
    if (project == null || project.getBoardMapImage() == null) {
        return;
    }
    saveCurrentPinEdits();
    project.setProjectTitle(txtProjectTitle.getText().trim());
    project.setBoardModel(txtBoardModel.getText().trim());

    String technician = config.isIncludeTechnicianInReports()
            ? config.getReportTechnicianName()
            : null;

    try {
        File html = ReportExporter.exportBoardProjectHtmlReport(
                new File(config.getCapturesFolder()),
                project,
                technician,
                config.getDeviceName()
        );
        Desktop.getDesktop().open(html);
    } catch (Exception ex) {
        JOptionPane.showMessageDialog(this, "Error exportando informe: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
    }
}


    private void renderBoardCanvas(Graphics2D g2d) {
        if (project == null || project.getBoardMapImage() == null) {
            g2d.setColor(Color.LIGHT_GRAY);
            g2d.drawString("Carga una imagen de placa o abre un proyecto (.ioum) desde la barra superior.", 40, 50);
            return;
        }
        g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        BufferedImage map = project.getBoardMapImage();
        int dw = (int) Math.round(map.getWidth() * zoom);
        int dh = (int) Math.round(map.getHeight() * zoom);
        g2d.drawImage(map, 0, 0, dw, dh, null);
        drawPinsOnGraphics(g2d, zoom);
    }

    private void drawPinsOnGraphics(Graphics2D g2d, double scale) {
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        for (BoardPin p : project.getPins()) {
            int cx = (int) Math.round(p.getX() * scale);
            int cy = (int) Math.round(p.getY() * scale);
            boolean isSelected = (p == selectedPin);
            int radius = isSelected ? 15 : 12;
            g2d.setColor(isSelected ? Color.WHITE : new Color(0, 0, 0, 200));
            g2d.fillOval(cx - radius - 3, cy - radius - 3, (radius + 3) * 2, (radius + 3) * 2);
            g2d.setColor(p.getStatus().getColor());
            g2d.fillOval(cx - radius, cy - radius, radius * 2, radius * 2);
            g2d.setColor(Color.BLACK);
            g2d.setFont(new Font("SansSerif", Font.BOLD, 12));
            String num = String.valueOf(p.getId());
            FontMetrics fm = g2d.getFontMetrics();
            g2d.drawString(num, cx - fm.stringWidth(num) / 2, cy + fm.getAscent() / 2 - 2);
            String tag = p.getComponentName();
            int tagW = fm.stringWidth(tag);
            int tx = cx + radius + 6;
            int ty = cy + 4;
            g2d.setColor(new Color(0, 0, 0, 185));
            g2d.fillRoundRect(tx - 4, ty - fm.getAscent(), tagW + 8, fm.getHeight(), 6, 6);
            g2d.setColor(isSelected ? Color.YELLOW : Color.WHITE);
            g2d.drawString(tag, tx, ty);
        }
    }
}
