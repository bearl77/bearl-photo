package pl.bearl.photo.ui;

import java.util.EnumMap;
import java.util.Map;
import pl.bearl.photo.app.archive.TargetKind;
import pl.bearl.photo.app.port.Settings;

/** Ustawienia w pamięci, do testów modeli widoków. */
public final class MemorySettings implements Settings {

    public boolean respectOrientation = true;
    public TargetKind targetKind = TargetKind.LOCAL;
    public final Map<TargetKind, String> targetPaths = new EnumMap<>(TargetKind.class);
    public String planFolder = "";
    public String language = "";
    public String colorMode = "";

    @Override
    public boolean respectOrientation() {
        return respectOrientation;
    }

    @Override
    public void setRespectOrientation(boolean value) {
        respectOrientation = value;
    }

    @Override
    public TargetKind targetKind() {
        return targetKind;
    }

    @Override
    public void setTargetKind(TargetKind kind) {
        targetKind = kind;
    }

    @Override
    public String targetPath(TargetKind kind) {
        return targetPaths.getOrDefault(kind, "");
    }

    @Override
    public void setTargetPath(TargetKind kind, String path) {
        targetPaths.put(kind, path);
    }

    @Override
    public String planFolder() {
        return planFolder;
    }

    @Override
    public void setPlanFolder(String folder) {
        planFolder = folder;
    }

    @Override
    public String language() {
        return language;
    }

    @Override
    public void setLanguage(String code) {
        language = code;
    }

    @Override
    public String colorMode() {
        return colorMode;
    }

    @Override
    public void setColorMode(String code) {
        colorMode = code;
    }
}
