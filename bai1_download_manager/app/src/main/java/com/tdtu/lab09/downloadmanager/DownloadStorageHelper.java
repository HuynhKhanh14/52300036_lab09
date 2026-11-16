package com.tdtu.lab09.downloadmanager;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class DownloadStorageHelper {
    private static final String PREF_NAME = "download_manager_prefs";
    private static final String KEY_HISTORY = "download_history";

    public static void saveHistory(Context context, List<DownloadItem> items) {
        JSONArray array = new JSONArray();
        for (DownloadItem item : items) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("id", item.getId());
                obj.put("fileName", item.getFileName());
                obj.put("url", item.getUrl());
                obj.put("filePath", item.getFilePath());
                obj.put("contentUri", item.getContentUri());
                obj.put("totalBytes", item.getTotalBytes());
                obj.put("downloadedBytes", item.getDownloadedBytes());
                obj.put("progress", item.getProgress());
                obj.put("status", item.getStatus());
                obj.put("createdAt", item.getCreatedAt());
                array.put(obj);
            } catch (JSONException ignored) {
            }
        }
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_HISTORY, array.toString()).apply();
    }

    public static List<DownloadItem> loadHistory(Context context) {
        List<DownloadItem> items = new ArrayList<>();
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        String json = prefs.getString(KEY_HISTORY, "[]");
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.getJSONObject(i);
                DownloadItem item = new DownloadItem(
                        obj.optString("id", String.valueOf(System.currentTimeMillis() + i)),
                        obj.optString("fileName", "unknown_file"),
                        obj.optString("url", "")
                );
                item.setFilePath(obj.optString("filePath", ""));
                item.setContentUri(obj.optString("contentUri", ""));
                item.setTotalBytes(obj.optLong("totalBytes", -1));
                item.setDownloadedBytes(obj.optLong("downloadedBytes", 0));
                item.setProgress(obj.optInt("progress", 0));
                int savedStatus = obj.optInt("status", DownloadItem.STATUS_FAILED);
                // If app was killed mid-download, mark interrupted tasks as failed so user can retry
                if (savedStatus == DownloadItem.STATUS_DOWNLOADING || savedStatus == DownloadItem.STATUS_WAITING) {
                    savedStatus = DownloadItem.STATUS_FAILED;
                }
                item.setStatus(savedStatus);
                item.setCreatedAt(obj.optLong("createdAt", System.currentTimeMillis()));
                items.add(item);
            }
        } catch (JSONException ignored) {
        }
        return items;
    }

    public static String formatFileSize(long bytes) {
        if (bytes < 0) {
            return "Unknown size";
        }
        if (bytes < 1024) {
            return bytes + " B";
        }
        double kb = bytes / 1024.0;
        if (kb < 1024) {
            return String.format(Locale.US, "%.2f KB", kb);
        }
        double mb = kb / 1024.0;
        if (mb < 1024) {
            return String.format(Locale.US, "%.2f MB", mb);
        }
        double gb = mb / 1024.0;
        return String.format(Locale.US, "%.2f GB", gb);
    }

    public static int getIconResForFileName(String fileName) {
        if (fileName == null) {
            return R.drawable.ic_file_other;
        }
        String lower = fileName.toLowerCase(Locale.ROOT);
        int dotIndex = lower.lastIndexOf('.');
        String ext = dotIndex >= 0 ? lower.substring(dotIndex + 1) : "";

        switch (ext) {
            case "zip":
            case "rar":
            case "7z":
            case "tar":
            case "gz":
            case "bz2":
                return R.drawable.ic_file_archive;

            case "bmp":
            case "png":
            case "jpg":
            case "jpeg":
            case "gif":
            case "webp":
            case "svg":
                return R.drawable.ic_file_image;

            case "mp3":
            case "wav":
            case "midi":
            case "mid":
            case "aac":
            case "flac":
            case "ogg":
            case "m4a":
                return R.drawable.ic_file_music;

            case "mp4":
            case "avi":
            case "mkv":
            case "mov":
            case "wmv":
            case "flv":
            case "3gp":
            case "webm":
                return R.drawable.ic_file_movie;

            case "doc":
            case "docx":
            case "xls":
            case "xlsx":
            case "ppt":
            case "pptx":
            case "pdf":
                return R.drawable.ic_file_office;

            case "txt":
            case "csv":
            case "json":
            case "xml":
            case "html":
            case "htm":
            case "log":
            case "md":
                return R.drawable.ic_file_text;

            default:
                return R.drawable.ic_file_other;
        }
    }
}
