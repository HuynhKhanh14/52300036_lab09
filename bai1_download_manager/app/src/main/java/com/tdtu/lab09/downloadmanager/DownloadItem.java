package com.tdtu.lab09.downloadmanager;

public class DownloadItem {
    public static final int STATUS_WAITING = 0;
    public static final int STATUS_DOWNLOADING = 1;
    public static final int STATUS_COMPLETE = 2;
    public static final int STATUS_FAILED = 3;

    private String id;
    private String fileName;
    private String url;
    private String filePath;
    private String contentUri;
    private long totalBytes;
    private long downloadedBytes;
    private int progress;
    private int status;
    private long createdAt;

    public DownloadItem(String id, String fileName, String url) {
        this.id = id;
        this.fileName = fileName;
        this.url = url;
        this.filePath = "";
        this.contentUri = "";
        this.totalBytes = -1;
        this.downloadedBytes = 0;
        this.progress = 0;
        this.status = STATUS_WAITING;
        this.createdAt = System.currentTimeMillis();
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getFilePath() {
        return filePath;
    }

    public void setFilePath(String filePath) {
        this.filePath = filePath;
    }

    public String getContentUri() {
        return contentUri;
    }

    public void setContentUri(String contentUri) {
        this.contentUri = contentUri;
    }

    public long getTotalBytes() {
        return totalBytes;
    }

    public void setTotalBytes(long totalBytes) {
        this.totalBytes = totalBytes;
    }

    public long getDownloadedBytes() {
        return downloadedBytes;
    }

    public void setDownloadedBytes(long downloadedBytes) {
        this.downloadedBytes = downloadedBytes;
    }

    public int getProgress() {
        return progress;
    }

    public void setProgress(int progress) {
        this.progress = progress;
    }

    public int getStatus() {
        return status;
    }

    public void setStatus(int status) {
        this.status = status;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public String getStatusText() {
        switch (status) {
            case STATUS_WAITING:
                return "Waiting";
            case STATUS_DOWNLOADING:
                return totalBytes > 0 ? "Downloading (" + progress + "%)" : "Downloading...";
            case STATUS_COMPLETE:
                return "Complete";
            case STATUS_FAILED:
                return "Failed";
            default:
                return "Unknown";
        }
    }
}
