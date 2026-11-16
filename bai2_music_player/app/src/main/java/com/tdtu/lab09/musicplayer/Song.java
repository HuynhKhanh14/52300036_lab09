package com.tdtu.lab09.musicplayer;

import android.net.Uri;

public class Song {
    private final long id;
    private final String title;
    private final String fileName;
    private final String artist;
    private final String path;
    private final Uri contentUri;
    private final long duration;

    public Song(long id, String title, String fileName, String artist, String path, Uri contentUri, long duration) {
        this.id = id;
        this.title = title;
        this.fileName = fileName;
        this.artist = artist;
        this.path = path;
        this.contentUri = contentUri;
        this.duration = duration;
    }

    public long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getFileName() {
        return fileName;
    }

    public String getArtist() {
        return artist;
    }

    public String getPath() {
        return path;
    }

    public Uri getContentUri() {
        return contentUri;
    }

    public long getDuration() {
        return duration;
    }
}
