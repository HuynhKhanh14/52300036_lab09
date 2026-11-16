package com.tdtu.lab09.downloadmanager;

import android.view.ContextMenu;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class DownloadAdapter extends RecyclerView.Adapter<DownloadAdapter.DownloadViewHolder> {

    public static final int MENU_OPEN = 101;
    public static final int MENU_DELETE = 102;
    public static final int MENU_DETAILS = 103;
    public static final int MENU_RETRY = 104;

    private final List<DownloadItem> items;
    private int selectedPosition = RecyclerView.NO_POSITION;

    public DownloadAdapter(List<DownloadItem> items) {
        this.items = items;
    }

    public int getSelectedPosition() {
        return selectedPosition;
    }

    @NonNull
    @Override
    public DownloadViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_download, parent, false);
        return new DownloadViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull DownloadViewHolder holder, int position) {
        DownloadItem item = items.get(position);
        holder.bind(item);
        holder.itemView.setOnLongClickListener(v -> {
            selectedPosition = holder.getBindingAdapterPosition();
            return false;
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public static class DownloadViewHolder extends RecyclerView.ViewHolder
            implements View.OnCreateContextMenuListener {

        private final ImageView ivFileIcon;
        private final TextView tvFileName;
        private final TextView tvFileSize;
        private final TextView tvStatus;
        private final ProgressBar progressBar;
        private DownloadItem boundItem;

        public DownloadViewHolder(@NonNull View itemView) {
            super(itemView);
            ivFileIcon = itemView.findViewById(R.id.ivFileIcon);
            tvFileName = itemView.findViewById(R.id.tvFileName);
            tvFileSize = itemView.findViewById(R.id.tvFileSize);
            tvStatus = itemView.findViewById(R.id.tvStatus);
            progressBar = itemView.findViewById(R.id.progressBar);
            itemView.setOnCreateContextMenuListener(this);
        }

        public void bind(DownloadItem item) {
            this.boundItem = item;
            ivFileIcon.setImageResource(DownloadStorageHelper.getIconResForFileName(item.getFileName()));
            tvFileName.setText(item.getFileName());

            if (item.getTotalBytes() > 0) {
                tvFileSize.setText(DownloadStorageHelper.formatFileSize(item.getTotalBytes()));
            } else if (item.getDownloadedBytes() > 0) {
                tvFileSize.setText(DownloadStorageHelper.formatFileSize(item.getDownloadedBytes()));
            } else {
                tvFileSize.setText("Unknown size");
            }

            int status = item.getStatus();
            if (status == DownloadItem.STATUS_WAITING) {
                tvStatus.setVisibility(View.VISIBLE);
                tvStatus.setText(R.string.status_waiting);
                tvStatus.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.statusWaiting));
                progressBar.setVisibility(View.GONE);
            } else if (status == DownloadItem.STATUS_DOWNLOADING) {
                tvStatus.setVisibility(View.VISIBLE);
                if (item.getTotalBytes() > 0) {
                    tvStatus.setText(itemView.getContext().getString(R.string.status_downloading, item.getProgress()));
                    progressBar.setIndeterminate(false);
                    progressBar.setProgress(item.getProgress());
                } else {
                    tvStatus.setText("Downloading...");
                    progressBar.setIndeterminate(true);
                }
                tvStatus.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.statusDownloading));
                progressBar.setVisibility(View.VISIBLE);
            } else if (status == DownloadItem.STATUS_COMPLETE) {
                tvStatus.setVisibility(View.VISIBLE);
                tvStatus.setText(R.string.status_complete);
                tvStatus.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.statusComplete));
                progressBar.setVisibility(View.GONE);
            } else {
                tvStatus.setVisibility(View.VISIBLE);
                tvStatus.setText(R.string.status_failed);
                tvStatus.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.statusFailed));
                progressBar.setVisibility(View.GONE);
            }
        }

        @Override
        public void onCreateContextMenu(ContextMenu menu, View v, ContextMenu.ContextMenuInfo menuInfo) {
            if (boundItem == null) {
                return;
            }
            menu.setHeaderTitle(boundItem.getFileName());
            menu.add(Menu.NONE, MENU_OPEN, 0, R.string.menu_open);
            menu.add(Menu.NONE, MENU_DELETE, 1, R.string.menu_delete);
            menu.add(Menu.NONE, MENU_DETAILS, 2, R.string.menu_details);
            if (boundItem.getStatus() == DownloadItem.STATUS_FAILED) {
                menu.add(Menu.NONE, MENU_RETRY, 3, R.string.menu_retry);
            }
        }
    }
}
