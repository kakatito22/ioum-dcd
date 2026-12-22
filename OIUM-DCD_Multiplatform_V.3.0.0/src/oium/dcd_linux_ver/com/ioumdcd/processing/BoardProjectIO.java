package oium.dcd_linux_ver.com.ioumdcd.processing;

import oium.dcd_linux_ver.com.ioumdcd.model.BoardPin;
import oium.dcd_linux_ver.com.ioumdcd.model.BoardProject;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public class BoardProjectIO {

    public static void saveProject(BoardProject project, File targetFile) throws IOException {
        if (!targetFile.getName().toLowerCase().endsWith(".ioum")) {
            targetFile = new File(targetFile.getAbsolutePath() + ".ioum");
        }

        Properties props = new Properties();
        props.setProperty("project.title", project.getProjectTitle());
        props.setProperty("project.model", project.getBoardModel());
        props.setProperty("project.notes", project.getGeneralNotes());
        props.setProperty("pins.count", String.valueOf(project.getPins().size()));

        for (int i = 0; i < project.getPins().size(); i++) {
            BoardPin pin = project.getPins().get(i);
            String prefix = "pin." + i + ".";
            props.setProperty(prefix + "id", String.valueOf(pin.getId()));
            props.setProperty(prefix + "x", String.valueOf(pin.getX()));
            props.setProperty(prefix + "y", String.valueOf(pin.getY()));
            props.setProperty(prefix + "name", pin.getComponentName());
            props.setProperty(prefix + "status", pin.getStatus().name());
            props.setProperty(prefix + "notes", pin.getNotes());
        }

        try (ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(targetFile)))) {
            zos.putNextEntry(new ZipEntry("manifest.properties"));
            ByteArrayOutputStream propOut = new ByteArrayOutputStream();
            props.store(new OutputStreamWriter(propOut, StandardCharsets.UTF_8), "IOUM-DCD Board Project");
            zos.write(propOut.toByteArray());
            zos.closeEntry();

            if (project.getBoardMapImage() != null) {
                zos.putNextEntry(new ZipEntry("board_map.png"));
                ImageIO.write(project.getBoardMapImage(), "png", zos);
                zos.closeEntry();
            }

            for (int i = 0; i < project.getPins().size(); i++) {
                BoardPin pin = project.getPins().get(i);
                for (int slot = 0; slot < BoardPin.MAX_IMAGES; slot++) {
                    BufferedImage img = pin.getDetailImage(slot);
                    if (img != null) {
                        zos.putNextEntry(new ZipEntry("pin_" + i + "_" + slot + ".png"));
                        ImageIO.write(img, "png", zos);
                        zos.closeEntry();
                    }
                }
            }
        }
    }

    public static BoardProject loadProject(File sourceFile) throws IOException {
        Properties props = new Properties();
        BufferedImage boardMap = null;
        Map<String, BufferedImage> pinImages = new HashMap<>();

        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(sourceFile)))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String name = entry.getName();
                byte[] data = readAllBytes(zis);

                if ("manifest.properties".equals(name)) {
                    props.load(new InputStreamReader(new ByteArrayInputStream(data), StandardCharsets.UTF_8));
                } else if ("board_map.png".equals(name)) {
                    boardMap = ImageIO.read(new ByteArrayInputStream(data));
                } else if (name.startsWith("pin_") && name.endsWith(".png")) {
                    BufferedImage img = ImageIO.read(new ByteArrayInputStream(data));
                    if (img != null) {
                        pinImages.put(name, img);
                    }
                }
                zis.closeEntry();
            }
        }

        if (boardMap == null) {
            throw new IOException("El archivo de proyecto no contiene un mapa de placa válido.");
        }

        BoardProject project = new BoardProject(
                props.getProperty("project.title", sourceFile.getName()),
                props.getProperty("project.model", ""),
                props.getProperty("project.notes", ""),
                boardMap
        );

        int count = Integer.parseInt(props.getProperty("pins.count", "0"));
        for (int i = 0; i < count; i++) {
            String prefix = "pin." + i + ".";
            int id = Integer.parseInt(props.getProperty(prefix + "id", String.valueOf(i + 1)));
            int x = Integer.parseInt(props.getProperty(prefix + "x", "0"));
            int y = Integer.parseInt(props.getProperty(prefix + "y", "0"));
            String compName = props.getProperty(prefix + "name", "Punto #" + id);
            String statusStr = props.getProperty(prefix + "status", "INFO");
            BoardPin.Status status;
            try {
                status = BoardPin.Status.valueOf(statusStr);
            } catch (Exception e) {
                status = BoardPin.Status.INFO;
            }
            String notes = props.getProperty(prefix + "notes", "");

            BoardPin pin = new BoardPin(id, x, y, compName, status, notes, null);
            for (int slot = 0; slot < BoardPin.MAX_IMAGES; slot++) {
                BufferedImage slotImg = pinImages.get("pin_" + i + "_" + slot + ".png");
                if (slotImg != null) {
                    pin.setDetailImage(slot, slotImg);
                }
            }
            // Compatibilidad con proyectos .ioum antiguos de 1 sola foto (pin_i.png)
            if (pin.getDetailImage(0) == null && pinImages.containsKey("pin_" + i + ".png")) {
                pin.setDetailImage(0, pinImages.get("pin_" + i + ".png"));
            }

            project.getPins().add(pin);
        }

        return project;
    }

    private static byte[] readAllBytes(InputStream is) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) != -1) {
            baos.write(buf, 0, n);
        }
        return baos.toByteArray();
    }
}
