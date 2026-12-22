package oium.dcd_linux_ver.com.ioumdcd.processing;

import oium.dcd_linux_ver.com.ioumdcd.model.BoardPin;
import oium.dcd_linux_ver.com.ioumdcd.model.BoardProject;
import oium.dcd_linux_ver.com.ioumdcd.model.MeasurementRecord;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Base64;
import java.util.Date;
import java.util.Locale;

public class ReportExporter {

    private static String tag(String t) {
        return "\u003c" + t + "\u003e";
    }

    public static File exportHtmlAndCsvReport(
            File outputDir,
            String boardReference,
            String technician,
            String notes,
            String deviceName,
            double pixelsPerUnit,
            String unit,
            BufferedImage overviewImage,
            java.util.List<MeasurementRecord> measurements) throws IOException {

        if (!outputDir.exists() && !outputDir.mkdirs()) {
            throw new IOException("No se pudo crear el directorio: " + outputDir.getAbsolutePath());
        }

        String fileStamp = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
        String humanDate = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss").format(new Date());

        String safeRef = (boardReference == null || boardReference.trim().isEmpty())
                ? "Inspeccion_Microscopio"
                : boardReference.trim().replaceAll("[^a-zA-Z0-9._-]", "_");

        File htmlFile = new File(outputDir, "informe_" + safeRef + "_" + fileStamp + ".html");
        File csvFile = new File(outputDir, "informe_" + safeRef + "_" + fileStamp + ".csv");

        writeCsv(csvFile, boardReference, technician, humanDate, pixelsPerUnit, unit, measurements);
        writeHtml(htmlFile, csvFile.getName(), boardReference, technician, notes, deviceName, humanDate, pixelsPerUnit, unit, overviewImage, measurements);

        return htmlFile;
    }

    public static File exportBoardProjectHtmlReport(
            File outputDir,
            BoardProject project,
            String technicianOrNull,
            String deviceName) throws IOException {

        if (!outputDir.exists() && !outputDir.mkdirs()) {
            throw new IOException("No se pudo crear el directorio: " + outputDir.getAbsolutePath());
        }

        String fileStamp = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
        String humanDate = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss").format(new Date());

        String safeRef = project.getProjectTitle().replaceAll("[^a-zA-Z0-9._-]", "_");
        if (safeRef.isEmpty()) {
            safeRef = "Proyecto_Placa";
        }

        File htmlFile = new File(outputDir, "informe_placa_" + safeRef + "_" + fileStamp + ".html");

        BufferedImage mapImg = project.getBoardMapImage();
        int mapW = Math.max(1, mapImg.getWidth());
        int mapH = Math.max(1, mapImg.getHeight());

        StringBuilder sb = new StringBuilder();
        sb.append(tag("!DOCTYPE html")).append(tag("html lang='es'")).append(tag("head")).append(tag("meta charset='UTF-8'"));
        sb.append(tag("title")).append(escapeHtml(project.getProjectTitle())).append(tag("/title"));
        sb.append(tag("style"));
        sb.append("html{scroll-behavior:smooth;}");
        sb.append("body{font-family:'Segoe UI',Roboto,Arial,sans-serif;color:#1f2937;background:#f1f5f9;margin:0;padding:24px;}");
        sb.append(".page{max-width:1080px;margin:0 auto;background:#fff;padding:32px;border-radius:10px;box-shadow:0 4px 16px rgba(0,0,0,.08);}");
        sb.append("header{border-bottom:3px solid #0284c7;padding-bottom:16px;margin-bottom:20px;display:flex;justify-content:space-between;align-items:flex-end;}");
        sb.append("h1{margin:6px 0 0 0;font-size:24px;color:#0f172a;}");
        sb.append(".badge{background:#e0f2fe;color:#0369a1;padding:4px 10px;border-radius:4px;font-size:12px;font-weight:700;letter-spacing:.4px;}");
        sb.append(".meta{display:grid;grid-template-columns:1fr 1fr;gap:10px 24px;background:#f8fafc;border:1px solid #e2e8f0;padding:14px;border-radius:8px;font-size:13px;margin-bottom:22px;}");
        sb.append("h2{font-size:17px;color:#0f172a;border-left:4px solid #0284c7;padding-left:10px;margin-top:28px;}");
        sb.append(".hint{font-size:12px;color:#475569;margin-bottom:10px;}");
        sb.append(".map-wrapper{position:relative;display:inline-block;width:100%;border:2px solid #cbd5e1;border-radius:8px;overflow:hidden;background:#0f172a;}");
        sb.append(".map-wrapper img{width:100%;height:auto;display:block;}");
        sb.append(".pin-link{position:absolute;transform:translate(-14px,-14px);display:inline-flex;align-items:center;text-decoration:none;z-index:10;transition:transform .15s ease;}");
        sb.append(".pin-link:hover{transform:translate(-14px,-14px) scale(1.12);z-index:20;}");
        sb.append(".pin-dot{width:26px;height:26px;border-radius:50%;border:2px solid #000;box-shadow:0 0 0 2px #fff,0 2px 6px rgba(0,0,0,.6);color:#000;font-weight:800;font-size:12px;display:flex;align-items:center;justify-content:center;}");
        sb.append(".pin-tag{margin-left:6px;background:rgba(15,23,42,.88);color:#fff;padding:3px 8px;border-radius:5px;font-size:11px;font-weight:600;white-space:nowrap;border:1px solid rgba(255,255,255,.25);box-shadow:0 2px 5px rgba(0,0,0,.4);}");
        sb.append(".pin-link:hover .pin-tag{background:#0284c7;color:#fff;}");
        sb.append("table{width:100%;border-collapse:collapse;margin-top:12px;font-size:13px;}");
        sb.append("th,td{border:1px solid #cbd5e1;padding:9px 10px;text-align:left;}");
        sb.append("th{background:#f1f5f9;color:#0f172a;}");
        sb.append("td a{color:#0284c7;font-weight:700;text-decoration:none;}");
        sb.append("td a:hover{text-decoration:underline;}");
        sb.append(".comp-card{border:1px solid #cbd5e1;border-radius:8px;padding:18px;margin-top:20px;background:#f8fafc;page-break-inside:avoid;}");
        sb.append(".comp-header{display:flex;justify-content:space-between;align-items:center;border-bottom:1px solid #cbd5e1;padding-bottom:10px;margin-bottom:12px;}");
        sb.append(".comp-title{font-size:16px;font-weight:700;color:#0f172a;display:flex;align-items:center;gap:10px;}");
        sb.append(".status-pill{padding:3px 10px;border-radius:999px;font-size:11px;font-weight:700;color:#000;}");
        sb.append(".back-top{font-size:12px;color:#0284c7;text-decoration:none;font-weight:600;}");
        sb.append(".comp-notes{background:#fff;border:1px solid #e2e8f0;padding:10px 12px;border-radius:6px;font-size:13px;line-height:1.5;margin-bottom:14px;}");
        sb.append(".photo-grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(280px,1fr));gap:12px;}");
        sb.append(".photo-box{border:1px solid #cbd5e1;border-radius:6px;overflow:hidden;background:#0f172a;}");
        sb.append(".photo-box img{width:100%;height:auto;display:block;}");
        sb.append(".photo-cap{background:#fff;color:#334155;padding:6px 10px;font-size:12px;font-weight:600;border-top:1px solid #e2e8f0;}");
        sb.append("footer{margin-top:32px;padding-top:12px;border-top:1px solid #e2e8f0;font-size:11px;color:#64748b;display:flex;justify-content:space-between;}");
        sb.append("@media print{body{background:#fff;padding:0;}.page{box-shadow:none;padding:10px;}.back-top{display:none;}}");
        sb.append(tag("/style")).append(tag("/head")).append(tag("body id='top'")).append(tag("div class='page'"));

        sb.append(tag("header")).append(tag("div")).append(tag("span class='badge'")).append("IOUM-DCD | INFORME INTERACTIVO DE PLACA").append(tag("/span"))
                .append(tag("h1")).append(escapeHtml(project.getProjectTitle())).append(tag("/h1")).append(tag("/div"));
        sb.append(tag("div style='font-size:12px;color:#475569;'")).append(tag("b")).append("Fecha:").append(tag("/b")).append(" ").append(humanDate).append(tag("/div")).append(tag("/header"));

        sb.append(tag("div class='meta'"));
        sb.append(tag("div")).append(tag("b")).append("Proyecto:").append(tag("/b")).append(" ").append(escapeHtml(project.getProjectTitle())).append(tag("/div"));
        sb.append(tag("div")).append(tag("b")).append("Modelo PCB:").append(tag("/b")).append(" ").append(project.getBoardModel().isEmpty() ? "No especificado" : escapeHtml(project.getBoardModel())).append(tag("/div"));
        if (technicianOrNull != null && !technicianOrNull.trim().isEmpty()) {
            sb.append(tag("div")).append(tag("b")).append("Técnico responsable:").append(tag("/b")).append(" ").append(escapeHtml(technicianOrNull.trim())).append(tag("/div"));
        }
        sb.append(tag("div")).append(tag("b")).append("Equipo óptico:").append(tag("/b")).append(" ").append(escapeHtml(deviceName)).append(tag("/div"));
        sb.append(tag("/div"));

        // Mapa general interactivo
        sb.append(tag("h2")).append("Visión General de la Placa (Mapa Interactivo)").append(tag("/h2"));
        sb.append(tag("p class='hint'")).append("Haz clic sobre cualquier componente marcado en el mapa para saltar directamente a sus fotografías macro y notas técnicas.").append(tag("/p"));
        sb.append(tag("div class='map-wrapper'"));
        sb.append(tag("img src='data:image/png;base64," + toBase64Png(mapImg) + "' alt='Mapa general de la placa'"));

        for (BoardPin p : project.getPins()) {
            double leftPct = (p.getX() * 100.0) / mapW;
            double topPct = (p.getY() * 100.0) / mapH;
            String hexColor = toHexColor(p.getStatus().getColor());

            sb.append(tag(String.format(Locale.US,
                    "a class='pin-link' href='#pin-%d' style='left:%.3f%%;top:%.3f%%;' title='Ir a %s'",
                    p.getId(), leftPct, topPct, escapeHtml(p.getComponentName()))));
            sb.append(tag("span class='pin-dot' style='background:" + hexColor + ";'")).append(p.getId()).append(tag("/span"));
            sb.append(tag("span class='pin-tag'")).append(escapeHtml(p.getComponentName())).append(tag("/span"));
            sb.append(tag("/a"));
        }
        sb.append(tag("/div"));
// Índice rápido de componentes
        if (!project.getPins().isEmpty()) {
            sb.append(tag("h2")).append("Índice de Componentes Inspeccionados").append(tag("/h2"));
            sb.append(tag("table")).append(tag("thead")).append(tag("tr"))
                    .append(tag("th")).append("#").append(tag("/th"))
                    .append(tag("th")).append("Componente").append(tag("/th"))
                    .append(tag("th")).append("Estado").append(tag("/th"))
                    .append(tag("th")).append("Notas resumidas").append(tag("/th"))
                    .append(tag("th")).append("Fotos").append(tag("/th"))
                    .append(tag("/tr")).append(tag("/thead")).append(tag("tbody"));
            for (BoardPin p : project.getPins()) {
                sb.append(tag("tr"));
                sb.append(tag("td")).append("#").append(p.getId()).append(tag("/td"));
                sb.append(tag("td")).append(tag("a href='#pin-" + p.getId() + "'")).append(escapeHtml(p.getComponentName())).append(tag("/a")).append(tag("/td"));
                sb.append(tag("td")).append(escapeHtml(p.getStatus().getLabel())).append(tag("/td"));
                sb.append(tag("td")).append(escapeHtml(p.getNotes())).append(tag("/td"));
                sb.append(tag("td")).append(p.getImageCount()).append(tag("/td"));
                sb.append(tag("/tr"));
            }
            sb.append(tag("/tbody")).append(tag("/table"));
// Fichas individuales con enlace de vuelta al mapa
            sb.append(tag("h2")).append("Detalle Fotográfico por Componente").append(tag("/h2"));
            for (BoardPin p : project.getPins()) {
                String hexColor = toHexColor(p.getStatus().getColor());
                sb.append(tag("div class='comp-card' id='pin-" + p.getId() + "'"));
                sb.append(tag("div class='comp-header'"));
                sb.append(tag("div class='comp-title'")).append(tag("span")).append("#").append(p.getId()).append(" — ").append(escapeHtml(p.getComponentName())).append(tag("/span"));
                sb.append(tag("span class='status-pill' style='background:" + hexColor + ";'")).append(escapeHtml(p.getStatus().getLabel())).append(tag("/span")).append(tag("/div"));
                sb.append(tag("a class='back-top' href='#top'")).append("↑ Volver al mapa general").append(tag("/a"));
                sb.append(tag("/div"));

                String pinNotes = p.getNotes().trim().isEmpty()
                        ? "Sin observaciones registradas."
                        : escapeHtml(p.getNotes().trim()).replace("\n", tag("br"));
                sb.append(tag("div class='comp-notes'")).append(tag("b")).append("Observaciones:").append(tag("/b")).append(" ").append(pinNotes).append(tag("/div"));

                java.util.List imgs = p.getAllNonNullImages();
                if (!imgs.isEmpty()) {
                    sb.append(tag("div class='photo-grid'"));
                    for (int i = 0; i < imgs.size(); i++) {
                        BufferedImage imgItem = (BufferedImage) imgs.get(i);
                        sb.append(tag("div class='photo-box'"));
                        sb.append(tag("img src='data:image/png;base64," + toBase64Png(imgItem) + "'"));
                        sb.append(tag("div class='photo-cap'")).append(escapeHtml(p.getComponentName())).append(" — Toma ").append(i + 1).append(tag("/div"));
                        sb.append(tag("/div"));
                    }
                    sb.append(tag("/div"));
                }
                sb.append(tag("/div"));
            }
        }

        sb.append(tag("footer")).append(tag("span")).append("Generado por IOUM-DCD USB Microscope Interface").append(tag("/span"))
                .append(tag("span")).append("Archivo autónomo con mapa interactivo").append(tag("/span")).append(tag("/footer"));
        sb.append(tag("/div")).append(tag("/body")).append(tag("/html"));

        try (Writer w = new OutputStreamWriter(new FileOutputStream(htmlFile), StandardCharsets.UTF_8)) {
            w.write(sb.toString());
        }
        return htmlFile;
    }

    private static void writeCsv(File csvFile, String ref, String tech, String date,
            double pxPerUnit, String unit, java.util.List list) throws IOException {
        try (PrintWriter pw = new PrintWriter(new OutputStreamWriter(new FileOutputStream(csvFile), StandardCharsets.UTF_8))) {
            pw.println("Referencia;Tecnico;Fecha;Escala_px_por_unidad;Unidad");
            pw.printf("%s;%s;%s;%.4f;%s%n%n",
                    escapeCsv(ref), escapeCsv(tech != null ? tech : "Omitido"), date, pxPerUnit, escapeCsv(unit));

            pw.println("N;Etiqueta;Medida_Real;Unidad;Distancia_Pixeles;Hora");
            for (Object item : list) {
                MeasurementRecord r = (MeasurementRecord) item;
                pw.printf("%d;%s;%s;%s;%.2f;%s%n",
                        r.getIndex(),
                        escapeCsv(r.getLabel()),
                        r.isCalibrated() ? String.format("%.4f", r.getRealDistance()) : "N/A",
                        escapeCsv(r.getUnit()),
                        r.getPixelDistance(),
                        r.getTimestamp());
            }
        }
    }

    private static void writeHtml(File htmlFile, String csvFileName, String ref, String tech, String notes,
            String device, String date, double pxPerUnit, String unit,
            BufferedImage overview, java.util.List list) throws IOException {

        String title = (ref == null || ref.trim().isEmpty()) ? "Informe Técnico de Inspección Óptica" : escapeHtml(ref.trim());
        String notesText = (notes == null || notes.trim().isEmpty()) ? "Sin observaciones adicionales." : escapeHtml(notes.trim()).replace("\n", tag("br"));
        String calText = (pxPerUnit > 0)
                ? String.format("%.2f px / %s (Válido sin alterar enfoque/zoom óptico)", pxPerUnit, escapeHtml(unit))
                : "Sin calibrar (medidas expresadas en píxeles)";

        StringBuilder sb = new StringBuilder();
        sb.append(tag("!DOCTYPE html")).append(tag("html lang='es'")).append(tag("head")).append(tag("meta charset='UTF-8'"));
        sb.append(tag("title")).append(title).append(tag("/title"));
        sb.append(tag("style"));
        sb.append("body{font-family:'Segoe UI',Roboto,Arial,sans-serif;color:#1f2937;background:#f3f4f6;margin:0;padding:24px;}");
        sb.append(".page{max-width:960px;margin:0 auto;background:#fff;padding:32px;border-radius:8px;box-shadow:0 2px 10px rgba(0,0,0,.08);}");
        sb.append("header{border-bottom:3px solid #0284c7;padding-bottom:16px;margin-bottom:20px;display:flex;justify-content:space-between;align-items:flex-end;}");
        sb.append("h1{margin:0;font-size:22px;color:#0f172a;}");
        sb.append(".badge{background:#e0f2fe;color:#0369a1;padding:4px 10px;border-radius:4px;font-size:12px;font-weight:600;}");
        sb.append(".meta{display:grid;grid-template-columns:1fr 1fr;gap:10px 24px;background:#f8fafc;border:1px solid #e2e8f0;padding:14px;border-radius:6px;font-size:13px;margin-bottom:20px;}");
        sb.append("h2{font-size:16px;color:#0f172a;border-left:4px solid #0284c7;padding-left:10px;margin-top:24px;}");
        sb.append("table{width:100%;border-collapse:collapse;margin-top:10px;font-size:13px;}");
        sb.append("th,td{border:1px solid #cbd5e1;padding:8px 10px;text-align:left;}");
        sb.append("th{background:#f1f5f9;color:#0f172a;}");
        sb.append(".num{text-align:right;font-variant-numeric:tabular-nums;font-weight:600;}");
        sb.append(".notes{background:#fffbeb;border:1px solid #fde68a;padding:12px;border-radius:6px;font-size:13px;line-height:1.5;}");
        sb.append(".gallery{display:grid;grid-template-columns:repeat(auto-fit,minmax(400px,1fr));gap:16px;margin-top:12px;}");
        sb.append(".card{border:1px solid #cbd5e1;border-radius:6px;overflow:hidden;background:#000;}");
        sb.append(".card img{width:100%;display:block;}");
        sb.append(".card .cap{background:#f8fafc;color:#1e293b;padding:8px 10px;font-size:12px;border-top:1px solid #cbd5e1;}");
        sb.append("footer{margin-top:28px;padding-top:12px;border-top:1px solid #e2e8f0;font-size:11px;color:#64748b;display:flex;justify-content:space-between;}");
        sb.append("@media print{body{background:#fff;padding:0;}.page{box-shadow:none;padding:12px;}}");
        sb.append(tag("/style")).append(tag("/head")).append(tag("body")).append(tag("div class='page'"));

        sb.append(tag("header")).append(tag("div")).append(tag("span class='badge'")).append("IOUM-DCD | MICROSCOPÍA ELECTRÓNICA").append(tag("/span"))
                .append(tag("h1")).append(title).append(tag("/h1")).append(tag("/div"));
        sb.append(tag("div style='font-size:12px;color:#475569;'")).append(tag("b")).append("Fecha:").append(tag("/b")).append(" ").append(date).append(tag("/div")).append(tag("/header"));

        sb.append(tag("div class='meta'"));
        sb.append(tag("div")).append(tag("b")).append("Referencia / Placa:").append(tag("/b")).append(" ").append(title).append(tag("/div"));
        if (tech != null && !tech.trim().isEmpty()) {
            sb.append(tag("div")).append(tag("b")).append("Técnico:").append(tag("/b")).append(" ").append(escapeHtml(tech.trim())).append(tag("/div"));
        }
        sb.append(tag("div")).append(tag("b")).append("Sensor / Cámara:").append(tag("/b")).append(" ").append(escapeHtml(device)).append(tag("/div"));
        sb.append(tag("div")).append(tag("b")).append("Calibración óptica:").append(tag("/b")).append(" ").append(calText).append(tag("/div"));
        sb.append(tag("/div"));

        sb.append(tag("h2")).append("Observaciones Técnicas").append(tag("/h2")).append(tag("div class='notes'")).append(notesText).append(tag("/div"));

        if (!list.isEmpty()) {
            sb.append(tag("h2")).append("Tabla de Mediciones Registradas").append(tag("/h2"));
            sb.append(tag("table")).append(tag("thead")).append(tag("tr"))
                    .append(tag("th")).append("#").append(tag("/th"))
                    .append(tag("th")).append("Cota / Descripción").append(tag("/th"))
                    .append(tag("th class='num'")).append("Medida Real").append(tag("/th"))
                    .append(tag("th class='num'")).append("Distancia (px)").append(tag("/th"))
                    .append(tag("th")).append("Hora").append(tag("/th"))
                    .append(tag("/tr")).append(tag("/thead")).append(tag("tbody"));

            for (Object item : list) {
                MeasurementRecord r = (MeasurementRecord) item;
                sb.append(tag("tr"));
                sb.append(tag("td")).append(r.getIndex()).append(tag("/td"));
                sb.append(tag("td")).append(escapeHtml(r.getLabel())).append(tag("/td"));
                sb.append(tag("td class='num'")).append(escapeHtml(r.getFormattedReal())).append(tag("/td"));
                sb.append(tag("td class='num'")).append(escapeHtml(r.getFormattedPixels())).append(tag("/td"));
                sb.append(tag("td")).append(r.getTimestamp()).append(tag("/td"));
                sb.append(tag("/tr"));
            }
            sb.append(tag("/tbody")).append(tag("/table"));
        }

        sb.append(tag("h2")).append("Evidencia Visual").append(tag("/h2")).append(tag("div class='gallery'"));
        if (overview != null) {
            sb.append(tag("div class='card'")).append(tag("img src='data:image/png;base64," + toBase64Png(overview) + "'"));
            sb.append(tag("div class='cap'")).append(tag("b")).append("Vista General").append(tag("/b")).append(" — Capturada al generar el informe").append(tag("/div")).append(tag("/div"));
        }
        for (Object item : list) {
            MeasurementRecord r = (MeasurementRecord) item;
            if (r.getSnapshot() != null) {
                sb.append(tag("div class='card'")).append(tag("img src='data:image/png;base64," + toBase64Png(r.getSnapshot()) + "'"));
                sb.append(tag("div class='cap'")).append(tag("b")).append("#").append(r.getIndex()).append(" ").append(escapeHtml(r.getLabel()))
                        .append(":").append(tag("/b")).append(" ").append(escapeHtml(r.getFormattedReal())).append(" (").append(escapeHtml(r.getFormattedPixels())).append(")").append(tag("/div")).append(tag("/div"));
            }
        }
        sb.append(tag("/div"));

        sb.append(tag("footer")).append(tag("span")).append("Generado por IOUM-DCD USB Microscope Interface").append(tag("/span"))
                .append(tag("span")).append("Datos tabulados adjuntos: ").append(escapeHtml(csvFileName)).append(tag("/span")).append(tag("/footer"));
        sb.append(tag("/div")).append(tag("/body")).append(tag("/html"));

        try (Writer w = new OutputStreamWriter(new FileOutputStream(htmlFile), StandardCharsets.UTF_8)) {
            w.write(sb.toString());
        }
    }

    private static String toBase64Png(BufferedImage img) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", baos);
        return Base64.getEncoder().encodeToString(baos.toByteArray());
    }

    private static String escapeHtml(String s) {
        if (s == null) {
            return "";
        }
        String q = String.valueOf((char) 34);
        return s.replace("&", "\u0026amp;")
                .replace("\u003c", "\u0026lt;")
                .replace("\u003e", "\u0026gt;")
                .replace(q, "\u0026quot;");
    }

    private static String escapeCsv(String s) {
        if (s == null) {
            return "";
        }
        String q = String.valueOf((char) 34);
        return q + s.replace(q, q + q) + q;
    }

    private static String toHexColor(java.awt.Color c) {
        if (c == null) {
            return "#00b4ff";
        }
        return String.format("#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue());
    }
}
