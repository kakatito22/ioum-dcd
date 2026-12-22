package oium.dcd_linux_ver.com.ioumdcd.model;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

public class BoardProject {

    private String projectTitle;
    private String boardModel;
    private String generalNotes;
    private BufferedImage boardMapImage;
    private final List<BoardPin> pins = new ArrayList<>();

    public BoardProject(String projectTitle, String boardModel, String generalNotes, BufferedImage boardMapImage) {
        this.projectTitle = (projectTitle == null || projectTitle.trim().isEmpty()) ? "Proyecto Placa PCB" : projectTitle.trim();
        this.boardModel = (boardModel != null) ? boardModel.trim() : "";
        this.generalNotes = (generalNotes != null) ? generalNotes : "";
        this.boardMapImage = boardMapImage;
    }

    public String getProjectTitle() { return projectTitle; }
    public void setProjectTitle(String projectTitle) { this.projectTitle = projectTitle; }
    public String getBoardModel() { return boardModel; }
    public void setBoardModel(String boardModel) { this.boardModel = boardModel; }
    public String getGeneralNotes() { return generalNotes; }
    public void setGeneralNotes(String generalNotes) { this.generalNotes = generalNotes; }
    public BufferedImage getBoardMapImage() { return boardMapImage; }
    public void setBoardMapImage(BufferedImage boardMapImage) { this.boardMapImage = boardMapImage; }
    public List<BoardPin> getPins() { return pins; }

    public int getNextPinId() {
        int max = 0;
        for (BoardPin p : pins) {
            max = Math.max(max, p.getId());
        }
        return max + 1;
    }
}