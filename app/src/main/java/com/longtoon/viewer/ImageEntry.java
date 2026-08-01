package com.longtoon.viewer;

import android.net.Uri;

import java.io.File;

final class ImageEntry {
    final Uri uri;
    final String fileName;
    final String displayName;
    final String seriesTitle;
    final long size;
    final int episode;
    final boolean novel;
    final File pageBundleDirectory;
    final boolean internal;
    final String seriesDescription;
    final File seriesCoverFile;

    ImageEntry(Uri uri, String fileName, String seriesTitle, long size, int episode, boolean novel) {
        this.uri = uri;
        this.fileName = fileName;
        this.displayName = stripExtension(fileName);
        this.seriesTitle = seriesTitle;
        this.size = size;
        this.episode = episode;
        this.novel = novel;
        this.pageBundleDirectory = null;
        this.internal = false;
        this.seriesDescription = "";
        this.seriesCoverFile = null;
    }

    ImageEntry(File pageBundleDirectory, String displayName, String seriesTitle, long size, int episode,
               String seriesDescription, File seriesCoverFile) {
        this.uri = Uri.fromFile(new File(pageBundleDirectory, "episode.properties"));
        this.fileName = displayName;
        this.displayName = stripExtension(displayName);
        this.seriesTitle = seriesTitle;
        this.size = size;
        this.episode = episode;
        this.novel = false;
        this.pageBundleDirectory = pageBundleDirectory;
        this.internal = true;
        this.seriesDescription = seriesDescription == null ? "" : seriesDescription;
        this.seriesCoverFile = seriesCoverFile;
    }

    ImageEntry(File novelFile, String displayName, String seriesTitle, long size, int episode,
               boolean novel, String seriesDescription, File seriesCoverFile) {
        this.uri = Uri.fromFile(novelFile);
        this.fileName = displayName;
        this.displayName = stripExtension(displayName);
        this.seriesTitle = seriesTitle;
        this.size = size;
        this.episode = episode;
        this.novel = novel;
        this.pageBundleDirectory = null;
        this.internal = true;
        this.seriesDescription = seriesDescription == null ? "" : seriesDescription;
        this.seriesCoverFile = seriesCoverFile;
    }

    boolean isPageBundle() {
        return pageBundleDirectory != null;
    }

    boolean isInternal() {
        return internal;
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }
}
