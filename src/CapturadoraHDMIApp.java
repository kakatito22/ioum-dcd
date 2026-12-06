
import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CapturadoraHDMIApp extends JFrame {

    private static final String ARCHIVO_CONFIG = "config.properties";

    private final Properties config = new Properties();
    private final JLabel visorLabel = new JLabel("Iniciando captura...", SwingConstants.CENTER);
    private volatile BufferedImage ultimoFrame;

    private final JButton btnUltimaCaptura = new JButton("Sin capturas recientes");
    private File archivoUltimaCaptura;

    private final JLabel lblEstadoConexion = new JLabel(" ● Conectando...");
    private final JLabel lblResolucion = new JLabel("Resolución: -- x --");
    private final JLabel lblFpsReales = new JLabel("FPS: 0.0");

    private volatile boolean grabandoVideo = false;
    private File archivoVideoActual;
    private JMenuItem itemGrabarVideo;

    private Process procesoCaptura;
    private Thread hiloLectura;
    private volatile boolean ejecutando = false;

    public CapturadoraHDMIApp() {
        super("Visor Capturadora HDMI");
        cargarConfiguracion();
        configurarInterfaz();
        iniciarCaptura();
    }

    private void cargarConfiguracion() {
        File file = new File(ARCHIVO_CONFIG);
        if (file.exists()) {
            try (FileInputStream fis = new FileInputStream(file)) {
                config.load(fis);
            } catch (IOException ignored) {
            }
        }
        config.putIfAbsent("ejecutable.path", "C:\\ffmpeg\\bin\\ffmpeg.exe");
        config.putIfAbsent("dispositivo.nombre", "USB Video");
        config.putIfAbsent("entrada.vcodec", "");
        config.putIfAbsent("entrada.size", "");
        config.putIfAbsent("entrada.fps", "");
        config.putIfAbsent("salida.codecs", "-f image2pipe -vcodec mjpeg -q:v 5");
        config.putIfAbsent("capturas.carpeta", new File("capturas").getAbsolutePath());
        guardarConfiguracion();
    }

    private void guardarConfiguracion() {
        try (FileOutputStream fos = new FileOutputStream(ARCHIVO_CONFIG)) {
            config.store(fos, "Configuracion de Capturadora HDMI");
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "Error guardando configuración: " + e.getMessage());
        }
    }

    private void configurarInterfaz() {

        JMenuBar menuBar = new JMenuBar();
        JMenu menuConfig = new JMenu("Configuración");

        JMenuItem itemAjustes = new JMenuItem("Ajustes de captura...");
        itemAjustes.addActionListener(e -> mostrarDialogoConfiguracion());

        JMenuItem itemReiniciar = new JMenuItem("Reiniciar señal");
        itemReiniciar.addActionListener(e -> reiniciarCaptura());

        menuConfig.add(itemAjustes);
        menuConfig.addSeparator();
        menuConfig.add(itemReiniciar);
        menuBar.add(menuConfig);
        setJMenuBar(menuBar);

        visorLabel.setOpaque(true);
        visorLabel.setBackground(Color.BLACK);
        visorLabel.setForeground(Color.WHITE);
        JScrollPane scrollPane = new JScrollPane(visorLabel);
        scrollPane.setBorder(null);
        scrollPane.getViewport().setBackground(Color.BLACK);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        scrollPane.getHorizontalScrollBar().setUnitIncrement(16);
        add(scrollPane, BorderLayout.CENTER);
        JPanel barraEstado = new JPanel(new BorderLayout(15, 0));
        barraEstado.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, Color.DARK_GRAY),
                BorderFactory.createEmptyBorder(4, 10, 4, 10)
        ));

        lblEstadoConexion.setForeground(new Color(200, 140, 0)); // Ámbar al iniciar

        JPanel panelDerechoEstado = new JPanel(new FlowLayout(FlowLayout.RIGHT, 15, 0));
        panelDerechoEstado.add(lblResolucion);
        panelDerechoEstado.add(new JSeparator(SwingConstants.VERTICAL));
        panelDerechoEstado.add(lblFpsReales);

        barraEstado.add(lblEstadoConexion, BorderLayout.WEST);
        barraEstado.add(panelDerechoEstado, BorderLayout.EAST);
        add(barraEstado, BorderLayout.SOUTH);

        JMenu menuCaptura = new JMenu("Tomar captura (F12)");
        JMenuItem itemTomarFoto = new JMenuItem("Tomar captura (F12)");
        itemTomarFoto.setAccelerator(KeyStroke.getKeyStroke("F12")); // Atajo con tecla F12
        itemTomarFoto.addActionListener(e -> guardarCapturaPantalla());

        menuCaptura.add(itemTomarFoto);
        menuBar.add(menuCaptura);

//        itemGrabarVideo = new JMenuItem("Iniciar grabación (MP4)");
//        itemGrabarVideo.setAccelerator(KeyStroke.getKeyStroke("F9"));
//        itemGrabarVideo.addActionListener(e -> alternarGrabacionVideo());
        itemGrabarVideo = new JMenu("Iniciar Grabacion (F9)");
//        itemGrabarVideo.setText(ARCHIVO_CONFIG);
        JMenuItem iniciarGrabacion = new JMenuItem("Iniciar Grabacion (F9");
        iniciarGrabacion.setAccelerator(KeyStroke.getKeyStroke("F9"));
        iniciarGrabacion.addActionListener(e -> alternarGrabacionVideo());

        itemGrabarVideo.add(iniciarGrabacion);
        menuCaptura.addSeparator();
        menuBar.add(itemGrabarVideo);

        btnUltimaCaptura.setFocusPainted(false);
        btnUltimaCaptura.setBorderPainted(false);
        btnUltimaCaptura.setContentAreaFilled(false);
        btnUltimaCaptura.setForeground(new Color(0, 102, 204));
        btnUltimaCaptura.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btnUltimaCaptura.setToolTipText("Haz clic para abrir la última captura o la carpeta de destino");

        btnUltimaCaptura.addActionListener(e -> {
            try {
                if (archivoUltimaCaptura != null && archivoUltimaCaptura.exists()) {
                    Desktop.getDesktop().open(archivoUltimaCaptura); // Abre la foto en el visor de Windows
                } else {
                    File carpeta = new File(config.getProperty("capturas.carpeta", "capturas"));
                    if (!carpeta.exists()) {
                        carpeta.mkdirs();
                    }
                    Desktop.getDesktop().open(carpeta); // Abre la carpeta si aún no hay captura
                }
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(this, "No se pudo abrir: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        });

// En tu barraEstado existente:
        barraEstado.add(lblEstadoConexion, BorderLayout.WEST);
        barraEstado.add(btnUltimaCaptura, BorderLayout.CENTER); // <-- Añadido en el centro
        barraEstado.add(panelDerechoEstado, BorderLayout.EAST);

//        setSize(1280, 760);
        setExtendedState(MAXIMIZED_BOTH);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                detenerCaptura();
                dispose();
                System.exit(0);
            }
        });

    }

    // Representa una opción válida devuelta por -list_options
    private static class OpcionCaptura {

        final String label;
        final String vcodec;
        final String size;
        final String fps;

        OpcionCaptura(String label, String vcodec, String size, String fps) {
            this.label = label;
            this.vcodec = vcodec;
            this.size = size;
            this.fps = fps;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private void mostrarDialogoConfiguracion() {

        JDialog dialogo = new JDialog(this, "Configuración de Captura", true);
        dialogo.setLayout(new BorderLayout(10, 10));

        JTextField txtPath = new JTextField(config.getProperty("ejecutable.path"), 28);
        JButton btnExaminar = new JButton("...");
        btnExaminar.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser();
            if (chooser.showOpenDialog(dialogo) == JFileChooser.APPROVE_OPTION) {
                txtPath.setText(chooser.getSelectedFile().getAbsolutePath());
            }
        });

        JPanel panelPath = new JPanel(new BorderLayout(5, 0));
        panelPath.add(txtPath, BorderLayout.CENTER);
        panelPath.add(btnExaminar, BorderLayout.EAST);

        JComboBox<String> comboDispositivos = new JComboBox<>();
        comboDispositivos.setEditable(true);
        comboDispositivos.setSelectedItem(config.getProperty("dispositivo.nombre"));

        JButton btnEscanear = new JButton("Detectar cámaras");

        JPanel panelDisp = new JPanel(new BorderLayout(5, 0));
        panelDisp.add(comboDispositivos, BorderLayout.CENTER);
        panelDisp.add(btnEscanear, BorderLayout.EAST);

        JComboBox<OpcionCaptura> comboOpciones = new JComboBox<>();
        comboOpciones.addItem(new OpcionCaptura("Automático (valores por defecto de la capturadora)", "", "", ""));

        JTextField txtSalida = new JTextField(config.getProperty("salida.codecs"), 28);
        JLabel lblEstado = new JLabel(" ");
        lblEstado.setForeground(new Color(0, 102, 153));

        // Acción para consultar opciones de un dispositivo concreto
        Runnable cargarOpcionesDispositivo = () -> {
            Object sel = comboDispositivos.getSelectedItem();
            if (sel == null || sel.toString().trim().isEmpty()) {
                return;
            }
            String dispositivo = sel.toString().trim();
            String ffmpegPath = txtPath.getText().trim();

            lblEstado.setText("Consultando modos soportados por " + dispositivo + "...");
            comboOpciones.setEnabled(false);

            new SwingWorker<List<OpcionCaptura>, Void>() {
                @Override
                protected List<OpcionCaptura> doInBackground() {
                    return obtenerOpcionesDispositivo(ffmpegPath, dispositivo);
                }

                @Override
                protected void done() {
                    try {
                        List<OpcionCaptura> opciones = get();
                        comboOpciones.removeAllItems();
                        OpcionCaptura defecto = new OpcionCaptura("Automático (valores por defecto)", "", "", "");
                        comboOpciones.addItem(defecto);

                        String savedCodec = config.getProperty("entrada.vcodec", "");
                        String savedSize = config.getProperty("entrada.size", "");
                        String savedFps = config.getProperty("entrada.fps", "");
                        OpcionCaptura aSeleccionar = defecto;

                        for (OpcionCaptura op : opciones) {
                            comboOpciones.addItem(op);
                            if (op.vcodec.equals(savedCodec) && op.size.equals(savedSize) && op.fps.equals(savedFps)) {
                                aSeleccionar = op;
                            }
                        }
                        comboOpciones.setSelectedItem(aSeleccionar);
                        lblEstado.setText(opciones.isEmpty()
                                ? "No se detectaron perfiles extra (se usará Automático)."
                                : "Se encontraron " + opciones.size() + " perfiles compatibles.");
                    } catch (Exception ex) {
                        lblEstado.setText("Error consultando opciones.");
                    } finally {
                        comboOpciones.setEnabled(true);
                    }
                }
            }.execute();
        };

        // Acción para escanear cámaras conectadas
        Runnable escanearDispositivos = () -> {
            String ffmpegPath = txtPath.getText().trim();
            lblEstado.setText("Buscando dispositivos de vídeo...");
            btnEscanear.setEnabled(false);

            new SwingWorker<List<String>, Void>() {
                @Override
                protected List<String> doInBackground() {
                    return obtenerDispositivosVideo(ffmpegPath);
                }

                @Override
                protected void done() {
                    try {
                        List<String> dispositivos = get();
                        String actual = config.getProperty("dispositivo.nombre", "");
                        comboDispositivos.removeAllItems();
                        for (String d : dispositivos) {
                            comboDispositivos.addItem(d);
                        }
                        if (!actual.isEmpty()) {
                            comboDispositivos.setSelectedItem(actual);
                        } else if (!dispositivos.isEmpty()) {
                            comboDispositivos.setSelectedIndex(0);
                        }
                        cargarOpcionesDispositivo.run();
                    } catch (Exception ex) {
                        lblEstado.setText("No se pudo ejecutar FFmpeg para detectar dispositivos.");
                    } finally {
                        btnEscanear.setEnabled(true);
                    }
                }
            }.execute();
        };

        btnEscanear.addActionListener(e -> escanearDispositivos.run());
        comboDispositivos.addActionListener(e -> {
            if (comboDispositivos.isPopupVisible()) {
                cargarOpcionesDispositivo.run();
            }
        });

        JPanel formulario = new JPanel(new GridLayout(0, 1, 5, 5));
        formulario.setBorder(BorderFactory.createEmptyBorder(10, 15, 5, 15));
        formulario.add(new JLabel("Ruta ejecutable FFmpeg:"));
        formulario.add(panelPath);
        formulario.add(new JLabel("Dispositivo de captura (DirectShow):"));
        formulario.add(panelDisp);
        formulario.add(new JLabel("Perfil nativo (Códec / Resolución / FPS):"));
        formulario.add(comboOpciones);
        formulario.add(new JLabel("Parámetros de salida (Pipe hacia Java):"));
        formulario.add(txtSalida);
        formulario.add(lblEstado);
        JTextField txtCarpetaCapturas = new JTextField(config.getProperty("capturas.carpeta"), 28);
        JButton btnExaminarCarpeta = new JButton("...");
        btnExaminarCarpeta.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser(txtCarpetaCapturas.getText());
            chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            chooser.setAcceptAllFileFilterUsed(false);
            if (chooser.showOpenDialog(dialogo) == JFileChooser.APPROVE_OPTION) {
                txtCarpetaCapturas.setText(chooser.getSelectedFile().getAbsolutePath());
            }
        });

        JPanel panelCarpeta = new JPanel(new BorderLayout(5, 0));
        panelCarpeta.add(txtCarpetaCapturas, BorderLayout.CENTER);
        panelCarpeta.add(btnExaminarCarpeta, BorderLayout.EAST);

// Añádelo al formulario antes de lblEstado:
        formulario.add(new JLabel("Carpeta de destino para capturas:"));
        formulario.add(panelCarpeta);

        JButton btnGuardar = new JButton("Guardar y aplicar");
        JButton btnCancelar = new JButton("Cancelar");
        btnGuardar.addActionListener(e -> {
            Object dispSel = comboDispositivos.getSelectedItem();
            config.setProperty("ejecutable.path", txtPath.getText().trim());
            config.setProperty("dispositivo.nombre", dispSel != null ? dispSel.toString().trim() : "");

            OpcionCaptura opSel = (OpcionCaptura) comboOpciones.getSelectedItem();
            if (opSel != null) {
                config.setProperty("entrada.vcodec", opSel.vcodec);
                config.setProperty("entrada.size", opSel.size);
                config.setProperty("entrada.fps", opSel.fps);

                // Genera automáticamente los parámetros de salida según la opción elegida
                if (!opSel.size.isEmpty() && !opSel.fps.isEmpty()) {
                    String escala = opSel.size.replace("x", ":"); // Convierte "640x480" en "640:480"
                    config.setProperty("salida.codecs", "-vf scale=" + escala + " -r " + opSel.fps + " -f image2pipe -vcodec mjpeg -q:v 5");
                } else {
                    // Si elige "Automático", usa la resolución nativa sin reescalar
                    config.setProperty("salida.codecs", "-f image2pipe -vcodec mjpeg -q:v 5");
                }
            }

            config.setProperty("capturas.carpeta", txtCarpetaCapturas.getText().trim());
            guardarConfiguracion();
            dialogo.dispose();
            reiniciarCaptura();
        });

        btnCancelar.addActionListener(e -> dialogo.dispose());
        JPanel panelBotones = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        panelBotones.add(btnCancelar);
        panelBotones.add(btnGuardar);
        dialogo.add(formulario, BorderLayout.CENTER);
        dialogo.add(panelBotones, BorderLayout.SOUTH);
        dialogo.pack();
        dialogo.setLocationRelativeTo(this);
// Ejecuta la detección en segundo plano solo al abrir este diálogo
        escanearDispositivos.run();
        dialogo.setVisible(true);
    }
// Ejecuta: ffmpeg -list_devices true -f dshow -i dummy

    private List obtenerDispositivosVideo(String ffmpegPath) {
        List dispositivos = new ArrayList<>();
        String salida = ejecutarComandoTexto(ffmpegPath, "-list_devices", "true", "-f", "dshow", "-i", "dummy");
// En versiones recientes de FFmpeg cada línea de vídeo termina en (video)
        Pattern pattern = Pattern.compile("\"([^\"]+)\"\\s*\\(video\\)");

        Matcher matcher = pattern.matcher(salida);
        while (matcher.find()) {
            String nombre = matcher.group(1);
            if (!dispositivos.contains(nombre)) {
                dispositivos.add(nombre);
            }
        }
        return dispositivos;
    }
// Ejecuta: ffmpeg -list_options true -f dshow -i video="Dispositivo"

    private List obtenerOpcionesDispositivo(String ffmpegPath, String dispositivo) {
        List opciones = new ArrayList<>();
        Set unicos = new LinkedHashSet<>();
        String salida = ejecutarComandoTexto(ffmpegPath, "-list_options", "true", "-f", "dshow", "-i", "video=" + dispositivo);
// Ejemplo línea FFmpeg: vcodec=mjpeg  min s=1920x1080 fps=60 max s=1920x1080 fps=60
        Pattern pattern = Pattern.compile("(?:vcodec|pixel_format)=(\\S+).*?min s=(\\d+x\\d+) fps=([\\d.]+)");
        Matcher matcher = pattern.matcher(salida);
        while (matcher.find()) {
            String codec = matcher.group(1);
            String size = matcher.group(2);
// Redondear FPS si viene como 60.0002 -> 60
            String fpsRaw = matcher.group(3);
            String fps = fpsRaw.contains(".") ? String.valueOf((int) Math.round(Double.parseDouble(fpsRaw))) : fpsRaw;
            String clave = codec + "|" + size + "|" + fps;
            if (unicos.add(clave)) {
                String etiqueta = String.format("%s — %s @ %s FPS", codec.toUpperCase(), size, fps);
                opciones.add(new OpcionCaptura(etiqueta, codec, size, fps));
            }
        }
        return opciones;
    }

    private String ejecutarComandoTexto(String... comando) {
        StringBuilder sb = new StringBuilder();
        try {
            ProcessBuilder pb = new ProcessBuilder(comando);
            pb.redirectErrorStream(true); // FFmpeg imprime list_devices y list_options en stderr
            Process p = pb.start();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String linea;
                while ((linea = br.readLine()) != null) {
                    sb.append(linea).append("\n");
                }
            }
            p.waitFor();
        } catch (Exception ignored) {
        }
        return sb.toString();
    }

    private void reiniciarCaptura() {
        detenerCaptura();
        visorLabel.setIcon(null);
        visorLabel.setText("Reiniciando captura...");
        lblEstadoConexion.setText(" ● Reiniciando señal...");
        lblEstadoConexion.setForeground(new Color(200, 140, 0));
        lblResolucion.setText("Resolución: -- x --");
        lblFpsReales.setText("FPS: 0.0");
        iniciarCaptura();
    }

    private void detenerCaptura() {
        ejecutando = false;
        if (procesoCaptura != null && procesoCaptura.isAlive()) {
            procesoCaptura.destroyForcibly();
        }
        if (hiloLectura != null && hiloLectura.isAlive()) {
            hiloLectura.interrupt();
        }
    }

    private void iniciarCaptura() {

        ejecutando = true;
        hiloLectura = new Thread(() -> {
            try {
                ProcessBuilder pb = new ProcessBuilder(construirComando());
                pb.redirectErrorStream(false);
                procesoCaptura = pb.start();
                // Evita que FFmpeg se congele al llenar el buffer de consola mientras graba MP4
                Thread hiloError = new Thread(() -> {
                    try (BufferedReader br = new BufferedReader(new InputStreamReader(procesoCaptura.getErrorStream()))) {
                        String linea;
                        while ((linea = br.readLine()) != null) {
                            // Si quieres ver errores de FFmpeg en tu consola de IDE, descomenta la siguiente línea:
//                             System.err.println("[FFmpeg] " + linea); // linea de debugeo
                        }
                    } catch (IOException ignored) {
                    }
                }, "Hilo-FFmpeg-Stderr");
                hiloError.setDaemon(true);
                hiloError.start();
                try (InputStream is = procesoCaptura.getInputStream()) {
                    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                    int prev = -1, curr;
                    boolean leyendoJpeg = false;
                    long ultimoTiempoFps = System.nanoTime();
                    int contadorFrames = 0;

                    while (ejecutando && (curr = is.read()) != -1) {
                        if (prev == 0xFF && curr == 0xD8) {
                            buffer.reset();
                            buffer.write(0xFF);
                            buffer.write(0xD8);
                            leyendoJpeg = true;
                        } else if (leyendoJpeg) {
                            buffer.write(curr);
                            if (prev == 0xFF && curr == 0xD9) {
                                leyendoJpeg = false;
                                BufferedImage img = ImageIO.read(new ByteArrayInputStream(buffer.toByteArray()));
                                if (img != null) {
                                    this.ultimoFrame = img;
                                    contadorFrames++;

                                    long ahora = System.nanoTime();
                                    double segundos = (ahora - ultimoTiempoFps) / 1_000_000_000.0;
                                    final String textoFps;
                                    if (segundos >= 1.0) {
                                        double fpsActuales = contadorFrames / segundos;
                                        textoFps = String.format("FPS: %.1f", fpsActuales);
                                        contadorFrames = 0;
                                        ultimoTiempoFps = ahora;
                                    } else {
                                        textoFps = null;
                                    }

                                    final int ancho = img.getWidth();
                                    final int alto = img.getHeight();
                                    final String nombreDisp = config.getProperty("dispositivo.nombre", "HDMI");

                                    SwingUtilities.invokeLater(() -> {
                                        boolean cambioTamano = (visorLabel.getIcon() == null)
                                                || (visorLabel.getIcon().getIconWidth() != ancho)
                                                || (visorLabel.getIcon().getIconHeight() != alto);

                                        visorLabel.setText(null);
                                        visorLabel.setIcon(new ImageIcon(img));

                                        if (cambioTamano) {
                                            visorLabel.setPreferredSize(new Dimension(ancho, alto));
                                            visorLabel.revalidate();
                                            lblResolucion.setText("Resolución: " + ancho + " x " + alto);
                                            lblEstadoConexion.setText(" ● Conectado (" + nombreDisp + ")");
                                            lblEstadoConexion.setForeground(new Color(0, 150, 0)); // Verde
                                            if (grabandoVideo) {
                                                //"""
                                                itemGrabarVideo.setText("Detener grabacion (F9)");

                                                lblEstadoConexion.setText(" ● [REC] Grabando MP4 (" + nombreDisp + ")");
                                                lblEstadoConexion.setForeground(Color.RED);
                                            } else {
                                                lblEstadoConexion.setText(" ● Conectado (" + nombreDisp + ")");
                                                lblEstadoConexion.setForeground(new Color(0, 150, 0));
                                            }

                                        }
                                        if (textoFps != null) {
                                            lblFpsReales.setText(textoFps);
                                        }
                                    });
                                }
                            }
                        }
                        prev = curr;
                    }
                }
            } catch (Exception ex) {
                if (ejecutando) {
                    SwingUtilities.invokeLater(()
                            -> visorLabel.setText("Error en captura: " + ex.getMessage())
                    );
                }
            }
        }, "Hilo-Captura-HDMI");
        hiloLectura.setDaemon(true);
        hiloLectura.start();
    }

    private List<String> construirComando() {
        List<String> cmd = new ArrayList<>();
        cmd.add(config.getProperty("ejecutable.path"));
        cmd.add("-y");
        cmd.add("-f");
        cmd.add("dshow");
        cmd.add("-i");
        cmd.add("video=" + config.getProperty("dispositivo.nombre"));

        // --- SALIDA 1: Visor en vivo hacia Java (pipe:1) ---
        cmd.add("-map");
        cmd.add("0:v");
        String salida = config.getProperty("salida.codecs", "-f image2pipe -vcodec mjpeg -q:v 5");
        if (!salida.isEmpty()) {
            cmd.addAll(Arrays.asList(salida.split("\\s+")));
        }
        cmd.add("pipe:1");

        // --- SALIDA 2: Archivo MP4 en disco ---
        if (grabandoVideo && archivoVideoActual != null) {
            cmd.add("-map");
            cmd.add("0:v");

            String size = config.getProperty("entrada.size", "");
            String fps = config.getProperty("entrada.fps", "");

            if (!size.isEmpty()) {
                cmd.add("-vf");
                cmd.add("scale=" + size.replace("x", ":"));
            }
            if (!fps.isEmpty()) {
                cmd.add("-r");
                cmd.add(fps);
            }
            cmd.add("-c:v");
            cmd.add("libx264");
            cmd.add("-preset");
            cmd.add("ultrafast");
            cmd.add("-tune");
            cmd.add("zerolatency");
            cmd.add("-pix_fmt");
            cmd.add("yuv420p");
            cmd.add(archivoVideoActual.getAbsolutePath());
        }

        return cmd;
    }

    private void guardarCapturaPantalla() {
        BufferedImage imagenAGuardar = this.ultimoFrame;
        if (imagenAGuardar == null) {
            JOptionPane.showMessageDialog(this, "No hay señal de vídeo activa para capturar.", "Aviso", JOptionPane.WARNING_MESSAGE);
            return;
        }

        String rutaCarpeta = config.getProperty("capturas.carpeta", "capturas");
        File directorio = new File(rutaCarpeta);
        if (!directorio.exists() && !directorio.mkdirs()) {
            JOptionPane.showMessageDialog(this, "No se pudo crear la carpeta:\n" + rutaCarpeta, "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        String timestamp = new java.text.SimpleDateFormat("yyyyMMdd_HHmmss_SSS").format(new java.util.Date());
        File archivoDestino = new File(directorio, "captura_" + timestamp + ".png");

        try {
            ImageIO.write(imagenAGuardar, "png", archivoDestino);
            this.archivoUltimaCaptura = archivoDestino;
            btnUltimaCaptura.setText("Última captura: " + archivoDestino.getName() + " (Abrir)");
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Error al guardar la captura: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }

    }

    private void alternarGrabacionVideo() {
        if (!grabandoVideo) {
            String rutaCarpeta = config.getProperty("capturas.carpeta", "capturas");
            File directorio = new File(rutaCarpeta);
            if (!directorio.exists() && !directorio.mkdirs()) {
                JOptionPane.showMessageDialog(this, "No se pudo crear la carpeta:\n" + rutaCarpeta, "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            String timestamp = new java.text.SimpleDateFormat("yyyyMMdd_HHmmss").format(new java.util.Date());
            archivoVideoActual = new File(directorio, "grabacion_" + timestamp + ".mp4");

            grabandoVideo = true;
            itemGrabarVideo.setText("Detener grabacion (F9)");
            reiniciarCaptura();
        } else {
            detenerGrabacionLimpia();
            grabandoVideo = false;
            itemGrabarVideo.setText("Iniciar Grabacion (F9)");
            if (archivoVideoActual != null && archivoVideoActual.exists()) {
                archivoUltimaCaptura = archivoVideoActual;
                btnUltimaCaptura.setText("Último vídeo: " + archivoVideoActual.getName() + " (Abrir)");
            }
            reiniciarCaptura();
        }
    }

    private void detenerGrabacionLimpia() {
        ejecutando = false;
        if (procesoCaptura != null && procesoCaptura.isAlive()) {
            try {
                // Enviar 'q' a FFmpeg permite cerrar el archivo MP4 con su índice moov válido
                OutputStream os = procesoCaptura.getOutputStream();
                os.write('q');
                os.flush();
                if (!procesoCaptura.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) {
                    procesoCaptura.destroyForcibly();
                }
            } catch (Exception e) {
                procesoCaptura.destroyForcibly();
            }
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new CapturadoraHDMIApp().setVisible(true));

    }
}
