package com.tdtu.lab09.musicplayer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Binder;
import android.os.Build;
import android.os.IBinder;
import android.support.v4.media.session.MediaSessionCompat;
import android.text.TextUtils;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import androidx.media.app.NotificationCompat.MediaStyle;

import java.util.ArrayList;
import java.util.List;

public class MusicService extends Service {

    public static final String CHANNEL_ID = "music_player_channel";
    public static final int NOTIFICATION_ID = 2001;

    public static final String ACTION_PREV = "com.tdtu.lab09.musicplayer.ACTION_PREV";
    public static final String ACTION_PLAY_PAUSE = "com.tdtu.lab09.musicplayer.ACTION_PLAY_PAUSE";
    public static final String ACTION_NEXT = "com.tdtu.lab09.musicplayer.ACTION_NEXT";
    public static final String ACTION_STOP = "com.tdtu.lab09.musicplayer.ACTION_STOP";

    public interface PlaybackListener {
        void onPlaybackStateChanged();
    }

    public class MusicBinder extends Binder {
        public MusicService getService() {
            return MusicService.this;
        }
    }

    private final IBinder binder = new MusicBinder();
    private final List<Song> playlist = new ArrayList<>();
    private MediaPlayer mediaPlayer;
    private MediaSessionCompat mediaSession;
    private PlaybackListener playbackListener;

    private int currentIndex = -1;
    private boolean isPrepared = false;
    private boolean isForeground = false;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        mediaSession = new MediaSessionCompat(this, "Lab09MusicPlayer");
        mediaSession.setActive(true);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.getAction() != null) {
            String action = intent.getAction();
            switch (action) {
                case ACTION_PREV:
                    playPrevious();
                    break;
                case ACTION_PLAY_PAUSE:
                    togglePlayPause();
                    break;
                case ACTION_NEXT:
                    playNext();
                    break;
                case ACTION_STOP:
                    stopPlaybackAndCloseNotification();
                    break;
            }
        }
        return START_STICKY;
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    public void setPlaybackListener(PlaybackListener listener) {
        this.playbackListener = listener;
    }

    public void setPlaylist(List<Song> songs) {
        playlist.clear();
        if (songs != null) {
            playlist.addAll(songs);
        }
    }

    public boolean hasActiveSong() {
        return currentIndex >= 0 && currentIndex < playlist.size() && mediaPlayer != null;
    }

    public Song getCurrentSong() {
        if (currentIndex >= 0 && currentIndex < playlist.size()) {
            return playlist.get(currentIndex);
        }
        return null;
    }

    public int getCurrentIndex() {
        return currentIndex;
    }

    public boolean isPlaying() {
        try {
            return mediaPlayer != null && isPrepared && mediaPlayer.isPlaying();
        } catch (IllegalStateException e) {
            return false;
        }
    }

    public int getCurrentPosition() {
        try {
            if (mediaPlayer != null && isPrepared) {
                return mediaPlayer.getCurrentPosition();
            }
        } catch (IllegalStateException ignored) {
        }
        return 0;
    }

    public int getDuration() {
        try {
            if (mediaPlayer != null && isPrepared) {
                return mediaPlayer.getDuration();
            }
        } catch (IllegalStateException ignored) {
        }
        Song current = getCurrentSong();
        return current != null ? (int) current.getDuration() : 0;
    }

    public void playSong(int index) {
        if (playlist.isEmpty() || index < 0 || index >= playlist.size()) {
            return;
        }

        currentIndex = index;
        Song song = playlist.get(currentIndex);

        releaseMediaPlayer();
        isPrepared = false;

        mediaPlayer = new MediaPlayer();
        mediaPlayer.setAudioAttributes(
                new AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
        );

        try {
            if (song.getContentUri() != null) {
                mediaPlayer.setDataSource(getApplicationContext(), song.getContentUri());
            } else if (!TextUtils.isEmpty(song.getPath())) {
                mediaPlayer.setDataSource(song.getPath());
            }

            mediaPlayer.setOnPreparedListener(mp -> {
                isPrepared = true;
                mp.start();
                showOrUpdateNotification();
                notifyPlaybackChanged();
            });

            mediaPlayer.setOnCompletionListener(mp -> {
                // Auto-play next song until the end of the playlist
                if (currentIndex < playlist.size() - 1) {
                    playSong(currentIndex + 1);
                } else {
                    isPrepared = true;
                    mp.seekTo(0);
                    showOrUpdateNotification();
                    notifyPlaybackChanged();
                }
            });

            mediaPlayer.setOnErrorListener((mp, what, extra) -> {
                isPrepared = false;
                notifyPlaybackChanged();
                return true;
            });

            mediaPlayer.prepareAsync();
            notifyPlaybackChanged();
        } catch (Exception e) {
            releaseMediaPlayer();
            notifyPlaybackChanged();
        }
    }

    public void togglePlayPause() {
        if (mediaPlayer == null || !isPrepared) {
            if (!playlist.isEmpty()) {
                playSong(currentIndex >= 0 ? currentIndex : 0);
            }
            return;
        }

        if (mediaPlayer.isPlaying()) {
            mediaPlayer.pause();
        } else {
            mediaPlayer.start();
        }
        showOrUpdateNotification();
        notifyPlaybackChanged();
    }

    public void playNext() {
        if (playlist.isEmpty()) {
            return;
        }
        int nextIndex = (currentIndex + 1) % playlist.size();
        playSong(nextIndex);
    }

    public void playPrevious() {
        if (playlist.isEmpty()) {
            return;
        }
        int prevIndex = (currentIndex - 1 + playlist.size()) % playlist.size();
        playSong(prevIndex);
    }

    public void seekTo(int msec) {
        try {
            if (mediaPlayer != null && isPrepared) {
                mediaPlayer.seekTo(msec);
                notifyPlaybackChanged();
            }
        } catch (IllegalStateException ignored) {
        }
    }

    public void stopPlaybackAndCloseNotification() {
        releaseMediaPlayer();
        isPrepared = false;
        currentIndex = -1;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } else {
            stopForeground(true);
        }
        isForeground = false;
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.cancel(NOTIFICATION_ID);
        }
        notifyPlaybackChanged();
        stopSelf();
    }

    private void showOrUpdateNotification() {
        Song song = getCurrentSong();
        if (song == null) {
            return;
        }
        Notification notification = buildMediaNotification(song);
        if (!isForeground) {
            startForeground(NOTIFICATION_ID, notification);
            isForeground = true;
        } else {
            NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (manager != null) {
                manager.notify(NOTIFICATION_ID, notification);
            }
        }
    }

    private Notification buildMediaNotification(Song song) {
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(
                this,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        PendingIntent prevIntent = createServicePendingIntent(ACTION_PREV, 1);
        PendingIntent playPauseIntent = createServicePendingIntent(ACTION_PLAY_PAUSE, 2);
        PendingIntent nextIntent = createServicePendingIntent(ACTION_NEXT, 3);
        PendingIntent stopIntent = createServicePendingIntent(ACTION_STOP, 4);

        boolean playing = isPlaying();
        int playPauseIcon = playing ? R.drawable.ic_notif_pause : R.drawable.ic_notif_play;
        String playPauseLabel = playing ? "Pause" : "Play";

        Bitmap albumArt = createAlbumArtworkBitmap();

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_music_note)
                .setLargeIcon(albumArt)
                .setContentTitle(song.getTitle())
                .setContentText(TextUtils.isEmpty(song.getArtist()) ? song.getFileName() : song.getArtist())
                .setContentIntent(contentIntent)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(playing)
                .setShowWhen(false)
                .addAction(R.drawable.ic_notif_prev, "Previous", prevIntent)
                .addAction(playPauseIcon, playPauseLabel, playPauseIntent)
                .addAction(R.drawable.ic_notif_next, "Next", nextIntent)
                .addAction(R.drawable.ic_notif_close, "Close", stopIntent)
                .setStyle(new MediaStyle()
                        .setMediaSession(mediaSession.getSessionToken())
                        .setShowActionsInCompactView(0, 1, 2))
                .build();
    }

    private PendingIntent createServicePendingIntent(String action, int requestCode) {
        Intent intent = new Intent(this, MusicService.class);
        intent.setAction(action);
        return PendingIntent.getService(
                this,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    private Bitmap createAlbumArtworkBitmap() {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);

        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setShader(new LinearGradient(
                0, 0, size, size,
                Color.parseColor("#00897B"),
                Color.parseColor("#004D40"),
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0, 0, size, size, bgPaint);

        Drawable noteDrawable = ContextCompat.getDrawable(this, R.drawable.ic_music_note);
        if (noteDrawable != null) {
            int padding = 64;
            noteDrawable.setBounds(padding, padding, size - padding, size - padding);
            noteDrawable.draw(canvas);
        }
        return bitmap;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Music Player Playback",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Điều khiển phát nhạc trong nền");
            channel.setShowBadge(false);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private void notifyPlaybackChanged() {
        if (playbackListener != null) {
            playbackListener.onPlaybackStateChanged();
        }
    }

    private void releaseMediaPlayer() {
        if (mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
            } catch (IllegalStateException ignored) {
            }
            mediaPlayer.release();
            mediaPlayer = null;
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        releaseMediaPlayer();
        if (mediaSession != null) {
            mediaSession.setActive(false);
            mediaSession.release();
        }
    }
}
