# ioum-dcd

**I**nterface for **O**perating a **U**SB **M**icroscope via a **D**igital **C**apture **D**evice

<img width="796" height="818" alt="image_56a6d5b4" src="https://github.com/user-attachments/assets/82753e58-ba16-4f84-a3a6-9dcdbc0dc3f9" />

# ioum-dcd

**I**nterface for **O**perating a **U**SB **M**icroscope via a **D**igital **C**apture **D**evice

A lightweight, low-latency desktop application built in Java (Swing) that interfaces with FFmpeg via DirectShow to preview, capture high-resolution snapshots, and record MP4 video streams from USB microscopes and HDMI capture devices.

---

## Key Features

* **Real-Time Low-Latency Preview:** Streams MJPEG frames directly from FFmpeg (`image2pipe`) into a scrollable Java Swing viewport with live FPS and resolution telemetry.
* **Hardware Auto-Discovery:** Automatically scans connected DirectShow video devices and queries supported native codecs, resolutions, and frame rates.
* **Instant Snapshots (`F12`):** Captures lossless PNG frames on the fly with timestamped filenames and one-click file/folder access.
* **Simultaneous MP4 Recording (`F9`):** Records H.264 (`libx264`) MP4 video while maintaining the live preview, closing the container cleanly so the `moov` atom remains intact.
* **Persistent Configuration:** Automatically saves executable paths, device profiles, and output directories in a local `config.properties` file.

---

## Project Architecture

The codebase follows the Single Responsibility Principle (SRP), separating hardware communication from the graphical user interface:

```text
src/com/ioumdcd/
├── Main.java                 # Application entry point & system Look-and-Feel setup
├── config/
│   └── AppConfig.java        # Persistent properties management (config.properties)
├── model/
│   └── CaptureOption.java    # Data model for device video profiles (Codec/Size/FPS)
├── capture/
│   ├── DeviceScanner.java    # FFmpeg DirectShow device & capability parser
│   ├── FFmpegEngine.java     # Core subprocess manager, MJPEG stream reader & MP4 recorder
│   └── CaptureListener.java  # Observer interface decoupling engine events from UI
└── ui/
    ├── MainFrame.java        # Main viewer window, status bar & keyboard shortcuts
    └── SettingsDialog.java   # Modal configuration dialog with background device scanning
```

---

## Prerequisites & Setup

1. **Java Development Kit (JDK):** Java 11 or higher.
2. **FFmpeg (Windows):**
   * Download a Windows build of FFmpeg (e.g., from [gyan.dev](https://gyan.dev) or [BtbN](https://github.com)).
   * Extract it to `C:\ffmpeg` (so the binary is located at `C:\ffmpeg\bin\ffmpeg.exe`), or configure a custom path inside the app under **Configuración -> Ajustes de captura...**.

---

## Keyboard Shortcuts

| Shortcut | Action |
| :--- | :--- |
| **`F12`** | Take a PNG screenshot of the current frame |
| **`F9`** | Start / Stop MP4 video recording |

---

## Acknowledgments

* This software was designed, structured, and developed in collaboration with **Google Gemini**, assisting in system architecture, FFmpeg stream handling, and modular Java refactoring.

---

## License

This project is open-source and available under the [MIT License](LICENSE).
