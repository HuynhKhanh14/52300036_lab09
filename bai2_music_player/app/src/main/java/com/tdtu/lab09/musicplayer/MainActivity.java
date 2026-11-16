package com.tdtu.lab09.musicplayer;

import android.Manifest;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends AppCompatActivity implements MusicService.PlaybackListener {

    private static final int REQUEST_AUDIO_PERMISSION = 2001;

    private RecyclerView rvSongs;
    private TextView tvEmptySongs;
    private LinearLayout layoutMediaControl;
    private TextView tvCurrentTime;
    private TextView tvCurrentSong;
    private TextView tvTotalTime;
    private SeekBar seekBar;
    private Button btnBack;
    private Button btnPlayPause;
    private Button btnNext;

    private final List<Song> songList = new ArrayList<>();
    private SongAdapter songAdapter;

    private MusicService musicService;
    private boolean isServiceBound = false;
    private boolean isUserSeeking = false;

    private final Handler seekBarHandler = new Handler(Looper.getMainLooper());
    private final Runnable updateSeekBarRunnable = new Runnable() {
        @Override
        public void run() {
            updateSeekBarProgress();
            seekBarHandler.postDelayed(this, 400);
        }
    };

    private final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            MusicService.MusicBinder binder = (MusicService.MusicBinder) service;
            musicService = binder.getService();
            isServiceBound = true;
            musicService.setPlaybackListener(MainActivity.this);
            if (!songList.isEmpty()) {
                musicService.setPlaylist(songList);
            }
            syncControlPanelWithService();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            isServiceBound = false;
            musicService = null;
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        rvSongs = findViewById(R.id.rvSongs);
        tvEmptySongs = findViewById(R.id.tvEmptySongs);
        layoutMediaControl = findViewById(R.id.layoutMediaControl);
        tvCurrentTime = findViewById(R.id.tvCurrentTime);
        tvCurrentSong = findViewById(R.id.tvCurrentSong);
        tvTotalTime = findViewById(R.id.tvTotalTime);
        seekBar = findViewById(R.id.seekBar);
        btnBack = findViewById(R.id.btnBack);
        btnPlayPause = findViewById(R.id.btnPlayPause);
        btnNext = findViewById(R.id.btnNext);

        songAdapter = new SongAdapter(songList, position -> {
            if (isServiceBound && musicService != null) {
                musicService.setPlaylist(songList);
                musicService.playSong(position);
                layoutMediaControl.setVisibility(View.VISIBLE);
            }
        });
        rvSongs.setLayoutManager(new LinearLayoutManager(this));
        rvSongs.setAdapter(songAdapter);

        btnBack.setOnClickListener(v -> {
            if (isServiceBound && musicService != null) {
                musicService.playPrevious();
            }
        });

        btnPlayPause.setOnClickListener(v -> {
            if (isServiceBound && musicService != null) {
                musicService.togglePlayPause();
            }
        });

        btnNext.setOnClickListener(v -> {
            if (isServiceBound && musicService != null) {
                musicService.playNext();
            }
        });

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    tvCurrentTime.setText(formatDuration(progress));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                isUserSeeking = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                isUserSeeking = false;
                if (isServiceBound && musicService != null) {
                    musicService.seekTo(seekBar.getProgress());
                }
            }
        });

        checkAndRequestAudioPermission();
    }

    @Override
    protected void onStart() {
        super.onStart();
        Intent serviceIntent = new Intent(this, MusicService.class);
        startService(serviceIntent);
        bindService(serviceIntent, serviceConnection, Context.BIND_AUTO_CREATE);
        seekBarHandler.post(updateSeekBarRunnable);
    }

    @Override
    protected void onStop() {
        super.onStop();
        seekBarHandler.removeCallbacks(updateSeekBarRunnable);
        if (isServiceBound) {
            if (musicService != null) {
                musicService.setPlaybackListener(null);
            }
            unbindService(serviceConnection);
            isServiceBound = false;
        }
    }

    private void checkAndRequestAudioPermission() {
        List<String> neededPermissions = new ArrayList<>();
        String audioPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ? Manifest.permission.READ_MEDIA_AUDIO
                : Manifest.permission.READ_EXTERNAL_STORAGE;

        if (ContextCompat.checkSelfPermission(this, audioPermission) != PackageManager.PERMISSION_GRANTED) {
            neededPermissions.add(audioPermission);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                neededPermissions.add(Manifest.permission.POST_NOTIFICATIONS);
            }
        }

        if (neededPermissions.isEmpty()) {
            loadMp3Songs();
        } else {
            new AlertDialog.Builder(this)
                    .setTitle("Yêu cầu quyền đọc bộ nhớ ngoài")
                    .setMessage("Ứng dụng cần quyền truy cập bộ nhớ ngoài để quét và phát các tập tin nhạc (.mp3) trên thiết bị của bạn.")
                    .setPositiveButton("Cấp quyền", (dialog, which) -> ActivityCompat.requestPermissions(
                            MainActivity.this,
                            neededPermissions.toArray(new String[0]),
                            REQUEST_AUDIO_PERMISSION
                    ))
                    .setNegativeButton("Hủy", (dialog, which) -> {
                        updateEmptyState();
                        Toast.makeText(MainActivity.this, "Chưa được cấp quyền đọc nhạc", Toast.LENGTH_SHORT).show();
                    })
                    .setCancelable(false)
                    .show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_AUDIO_PERMISSION) {
            String audioPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    ? Manifest.permission.READ_MEDIA_AUDIO
                    : Manifest.permission.READ_EXTERNAL_STORAGE;

            if (ContextCompat.checkSelfPermission(this, audioPermission) == PackageManager.PERMISSION_GRANTED) {
                loadMp3Songs();
            } else {
                updateEmptyState();
                new AlertDialog.Builder(this)
                        .setTitle("Không có quyền truy cập nhạc")
                        .setMessage("Bạn đã từ chối quyền đọc bộ nhớ ngoài nên không thể hiển thị danh sách bài hát.")
                        .setPositiveButton("Đóng", null)
                        .show();
            }
        }
    }

    private void loadMp3Songs() {
        songList.clear();
        Set<String> seenPaths = new HashSet<>();

        String[] projection = new String[]{
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.DISPLAY_NAME,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.DATA,
                MediaStore.Audio.Media.DURATION
        };

        String selection = MediaStore.Audio.Media.DISPLAY_NAME + " LIKE ? OR " + MediaStore.Audio.Media.MIME_TYPE + " = ?";
        String[] selectionArgs = new String[]{"%.mp3", "audio/mpeg"};
        String sortOrder = MediaStore.Audio.Media.TITLE + " ASC";

        try (Cursor cursor = getContentResolver().query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
        )) {
            if (cursor != null) {
                int idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID);
                int titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE);
                int displayCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME);
                int artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST);
                int dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA);
                int durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION);

                while (cursor.moveToNext()) {
                    long id = cursor.getLong(idCol);
                    String title = cursor.getString(titleCol);
                    String displayName = cursor.getString(displayCol);
                    String artist = cursor.getString(artistCol);
                    String path = cursor.getString(dataCol);
                    long duration = cursor.getLong(durationCol);

                    if (displayName == null) {
                        displayName = (title != null ? title : "song_" + id) + ".mp3";
                    }
                    if (title == null || title.trim().isEmpty()) {
                        title = displayName.replaceFirst("(?i)\\.mp3$", "");
                    }
                    if (path != null) {
                        seenPaths.add(path);
                    }

                    Uri contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id);
                    songList.add(new Song(id, title, displayName, artist, path, contentUri, duration));
                }
            }
        } catch (Exception ignored) {
        }

        // Also scan standard Music & Download directories for unindexed .mp3 files
        scanFolderForMp3(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), seenPaths);
        scanFolderForMp3(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), seenPaths);

        songAdapter.notifyDataSetChanged();
        updateEmptyState();

        if (isServiceBound && musicService != null) {
            musicService.setPlaylist(songList);
            syncControlPanelWithService();
        }
    }

    private void scanFolderForMp3(File folder, Set<String> seenPaths) {
        if (folder == null || !folder.exists() || !folder.isDirectory()) {
            return;
        }
        File[] files = folder.listFiles();
        if (files == null) {
            return;
        }
        for (File file : files) {
            if (file.isDirectory()) {
                scanFolderForMp3(file, seenPaths);
            } else if (file.getName().toLowerCase(Locale.ROOT).endsWith(".mp3")) {
                String path = file.getAbsolutePath();
                if (!seenPaths.contains(path)) {
                    seenPaths.add(path);
                    String fileName = file.getName();
                    String title = fileName.replaceFirst("(?i)\\.mp3$", "");
                    songList.add(new Song(
                            path.hashCode(),
                            title,
                            fileName,
                            "Unknown Artist",
                            path,
                            Uri.fromFile(file),
                            0
                    ));
                }
            }
        }
    }

    private void updateEmptyState() {
        if (songList.isEmpty()) {
            tvEmptySongs.setVisibility(View.VISIBLE);
            rvSongs.setVisibility(View.GONE);
        } else {
            tvEmptySongs.setVisibility(View.GONE);
            rvSongs.setVisibility(View.VISIBLE);
        }
    }

    @Override
    public void onPlaybackStateChanged() {
        runOnUiThread(this::syncControlPanelWithService);
    }

    private void syncControlPanelWithService() {
        if (!isServiceBound || musicService == null) {
            return;
        }
        if (!musicService.hasActiveSong()) {
            layoutMediaControl.setVisibility(View.GONE);
            songAdapter.setActiveIndex(-1);
            return;
        }

        layoutMediaControl.setVisibility(View.VISIBLE);
        Song current = musicService.getCurrentSong();
        if (current != null) {
            tvCurrentSong.setText(current.getFileName());
        }
        songAdapter.setActiveIndex(musicService.getCurrentIndex());

        if (musicService.isPlaying()) {
            btnPlayPause.setText(R.string.btn_pause);
        } else {
            btnPlayPause.setText(R.string.btn_play);
        }

        updateSeekBarProgress();
    }

    private void updateSeekBarProgress() {
        if (!isServiceBound || musicService == null || !musicService.hasActiveSong()) {
            return;
        }
        int duration = musicService.getDuration();
        int position = musicService.getCurrentPosition();

        if (duration > 0) {
            seekBar.setMax(duration);
            tvTotalTime.setText(formatDuration(duration));
        }
        if (!isUserSeeking) {
            seekBar.setProgress(Math.max(0, position));
            tvCurrentTime.setText(formatDuration(position));
        }
    }

    private String formatDuration(long millis) {
        if (millis < 0) {
            millis = 0;
        }
        long totalSeconds = millis / 1000;
        long minutes = totalSeconds / 60;
        long seconds = totalSeconds % 60;
        return String.format(Locale.US, "%02d:%02d", minutes, seconds);
    }
}
