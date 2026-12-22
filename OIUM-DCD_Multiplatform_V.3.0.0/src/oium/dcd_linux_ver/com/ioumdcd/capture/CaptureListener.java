package oium.dcd_linux_ver.com.ioumdcd.capture;

import java.awt.image.BufferedImage;

public interface CaptureListener {
    void onFrameReceived(BufferedImage frame, int width, int height);
    void onFpsUpdated(double fps);
    void onCaptureError(String errorMessage);
}
