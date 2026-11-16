package com.tdtu.lab09.musicplayer;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class SongAdapter extends RecyclerView.Adapter<SongAdapter.SongViewHolder> {

    public interface OnSongClickListener {
        void onSongClick(int position);
    }

    private final List<Song> songs;
    private final OnSongClickListener listener;
    private int activeIndex = -1;

    public SongAdapter(List<Song> songs, OnSongClickListener listener) {
        this.songs = songs;
        this.listener = listener;
    }

    public void setActiveIndex(int activeIndex) {
        int previous = this.activeIndex;
        this.activeIndex = activeIndex;
        if (previous >= 0 && previous < songs.size()) {
            notifyItemChanged(previous);
        }
        if (activeIndex >= 0 && activeIndex < songs.size()) {
            notifyItemChanged(activeIndex);
        }
    }

    @NonNull
    @Override
    public SongViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_song, parent, false);
        return new SongViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull SongViewHolder holder, int position) {
        Song song = songs.get(position);
        boolean isActive = (position == activeIndex);
        holder.bind(song, isActive);
        holder.itemView.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && listener != null) {
                listener.onSongClick(pos);
            }
        });
    }

    @Override
    public int getItemCount() {
        return songs.size();
    }

    public static class SongViewHolder extends RecyclerView.ViewHolder {
        private final TextView tvSongTitle;

        public SongViewHolder(@NonNull View itemView) {
            super(itemView);
            tvSongTitle = itemView.findViewById(R.id.tvSongTitle);
        }

        public void bind(Song song, boolean isActive) {
            tvSongTitle.setText(song.getTitle());
            if (isActive) {
                tvSongTitle.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.colorPrimary));
                tvSongTitle.setTypeface(null, android.graphics.Typeface.BOLD);
            } else {
                tvSongTitle.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.textPrimary));
                tvSongTitle.setTypeface(null, android.graphics.Typeface.NORMAL);
            }
        }
    }
}
