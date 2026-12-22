package oium.dcd_linux_ver.com.ioumdcd.model;

public class AudioDeviceOption {

    private final String label;
    private final String id;

    public AudioDeviceOption(String label, String id) {
        this.label = label;
        this.id = id;
    }

    public String getLabel() {
        return label;
    }

    public String getId() {
        return id;
    }

    @Override
    public String toString() {
        return label;
    }
}
