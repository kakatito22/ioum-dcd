# IOUM-DCD — USB Microscope Capture & PCB Inspection Interface

<img width="398" height="409" alt="image_56a6d5b4" src="https://github.com/user-attachments/assets/82753e58-ba16-4f84-a3a6-9dcdbc0dc3f9" />

![Java](https://shields.io)
![Platform](https://shields.io)
![Engine](https://shields.io)

**IOUM-DCD** es una interfaz de escritorio multiplataforma (Linux y Windows) desarrollada en **Java Swing** sobre motor **FFmpeg**, diseñada específicamente para **microscopía digital, reparación electrónica, inspección de placas PCB y documentación técnica**.

---

## Características principales

### 1. Captura y procesamiento óptico en tiempo real
* **Detección automática multiplataforma:**
  * **Linux (V4L2):** Escanea nodos `/dev/video*` reales y extrae resoluciones/códecs soportados (`MJPEG`, `YUYV`).
  * **Windows (DirectShow):** Detecta cámaras USB y perfiles nativos (`dshow`).
* **Controles de imagen en vivo:** Zoom digital (`1.0x` – `4.0x` con `Ctrl + Rueda`), paneo fluido con ratón, rotación rápida (`0°`, `90°`, `180°`, `270°`), brillo, contraste y retícula central de precisión (*crosshair*).

### 2. Grabación de vídeo MP4 con narración y silenciado al vuelo
* Codificación en tiempo real a **MP4 (`H.264 + AAC`)** conservando todos los ajustes visuales aplicados en pantalla (rotación, brillo, zoom y cotas).
* **Detección automática de micrófonos:**
  * **Linux:** Lee tarjetas hardware directamente vía ALSA (`/proc/asound/pcm` -> `plughw:X,Y`) y servidores `PulseAudio / PipeWire`.
  * **Windows:** Captura de audio mediante `DirectShow`.
* **Silenciado instantáneo (`Mute`):** Permite mutear y reactivar el micrófono en caliente (`F10`) durante la grabación sin cortar el vídeo ni perder sincronía.

### 3. Regla óptica calibrada y exportación de informes
* Medición directa sobre la imagen en píxeles o unidades reales (`mm`, `µm`) tras calibrar con una referencia conocida.
* Registro acumulativo de múltiples cotas (`Ctrl + M`) y exportación a **Informe Técnico HTML autocontenido** (listo para imprimir o guardar como PDF) + **archivo de datos `.csv`**.

### 4. Mapeado panorámico de placas completas (*Board Stitching*)
* Asistente guiado para ensamblar placas base grandes que no caben en una sola toma:
  * **Flujo en 2 etapas:** avance horizontal fila por fila (`Mapear en fila →`) y salto automático a nueva fila inferior (`Nueva fila debajo ↓`).
  * **Vista previa tipo papel cebolla (50 % de opacidad)** para alinear pistas y soldaduras con precisión.
  * **Auto-encaje por correlación de píxeles**, fusión suave de bordes (*feather blending*) y ajuste fino píxel a píxel con ratón o teclado sobre cualquier captura ya fijada.

### 5. Inspector interactivo de placas y proyectos portátiles (`.ioum`)
* Crea proyectos de inspección sobre el mapa completo de una PCB o abre mapas guardados.
* Coloca **marcadores numerados por estado** (*Inspección*, *Verificado OK*, *Sospechoso*, *Defectuoso / Corto*, *Reparado*).
* Asocia **hasta 3 fotografías macro** por componente (capturadas directamente desde el microscopio o importadas) junto con notas técnicas.
* Guarda y comparte todo en un único archivo portátil **`.ioum`**.
* Exporta un **Informe HTML Interactivo** donde cada punto marcado sobre el mapa general de la placa enlaza directamente con sus fotografías macro y observaciones.

---

## Requisitos e instalación

### En Arch Linux
1. Instala **OpenJDK**, **FFmpeg** y utilidades V4L2:
   ```bash
   sudo pacman -S jdk-openjdk ffmpeg v4l-utils
   ```
2. Asegúrate de tener permisos de acceso a dispositivos de vídeo:
   ```bash
   sudo usermod -aG video $USER
   ```
   *(Cierra sesión y vuelve a entrar tras ejecutar este comando).*
3. Ejecuta el archivo `.jar`:
   ```bash
   java -jar oium-dcd_linux_ver.jar
   ```

### En Windows
1. Instala **Java JDK/JRE 17+**.
2. Descarga **FFmpeg** (por ejemplo, en `C:\ffmpeg\bin\ffmpeg.exe`) o indica su ruta desde **Configuración → Ajustes de captura...**.
3. Ejecuta `oium-dcd_linux_ver.jar` con doble clic o desde consola:
   ```cmd
   java -jar oium-dcd_linux_ver.jar
   ```

---

## Atajos de teclado

| Atajo | Acción |
| :--- | :--- |
| **`F5`** | Abrir Inspector Interactivo de Placa / Proyectos (`.ioum`) |
| **`F6`** | Abrir Mapeado Panorámico de Placa Completa (*Board Stitching*) |
| **`F7`** | Mostrar / ocultar retícula central (*Crosshair*) |
| **`F8`** | Mostrar / ocultar panel lateral de controles de imagen |
| **`F9`** | Iniciar / detener grabación de vídeo MP4 |
| **`F10`** | Silenciar / reactivar micrófono durante la grabación |
| **`F11`** | Exportar informe técnico de mediciones (HTML + CSV) |
| **`F12`** | Tomar captura instantánea (PNG) |
| **`Ctrl + M`** | Registrar la medición actual en el informe |
| **`Ctrl + Rueda`** | Zoom digital sobre el visor principal |

---

## Estructura del proyecto

```text
src/oium/dcd_linux_ver/com/ioumdcd/
├── capture/        # Escaneo de dispositivos (V4L2/dshow/ALSA) y motor FFmpeg
├── config/         # Persistencia de ajustes en config.properties
├── model/          # Modelos de perfiles, cotas, pines y proyectos de placa
├── processing/     # Procesado de imagen, regla, ensamblado panorámico y exportación HTML/CSV/IOUM
├── resources/      # Icono de la aplicación (IOUM-DCD.png)
└── ui/             # Interfaz gráfica Swing (visor principal, ajustes, mapeador e inspector)
```
