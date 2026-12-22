package oium.dcd_linux_ver.com.ioumdcd.model;

public class CaptureOption {
    private final String label;
    private final String vcodec;
    private final String size;
    private final String fps;

    public CaptureOption(String label, String vcodec, String size, String fps) {
        this.label = label;
        this.vcodec = vcodec;
        this.size = size;
        this.fps = fps;
    }

    public String getLabel() {
        return label;
    }

    public String getVcodec() {
        return vcodec;
    }

    public String getSize() {
        return size;
    }

    public String getFps() {
        return fps;
    }

    @Override
    public String toString() {
        return label;
    }
}
