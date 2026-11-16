package com.tdtu.lab09.downloadmanager;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.view.MenuItem;
import android.view.View;
import android.webkit.MimeTypeMap;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private static final int REQUEST_STORAGE_PERMISSION = 1001;

    private EditText etUrl;
    private Button btnDownload;
    private LinearLayout layoutEmpty;
    private RecyclerView recyclerView;

    private final List<DownloadItem> downloadList = new ArrayList<>();
    private DownloadAdapter adapter;

    private final ExecutorService downloadExecutor = Executors.newFixedThreadPool(3);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private String pendingDownloadUrl = null;
    private boolean isNetworkErrorDialogShowing = false;
    private boolean isRetryDialogShowing = false;
    private boolean networkLostDuringSession = false;

    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        etUrl = findViewById(R.id.etUrl);
        btnDownload = findViewById(R.id.btnDownload);
        layoutEmpty = findViewById(R.id.layoutEmpty);
        recyclerView = findViewById(R.id.recyclerView);

        downloadList.addAll(DownloadStorageHelper.loadHistory(this));
        adapter = new DownloadAdapter(downloadList);

        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        recyclerView.setAdapter(adapter);
        // Disable change animations so ProgressBar updates smoothly without flashing
        if (recyclerView.getItemAnimator() != null) {
            recyclerView.getItemAnimator().setChangeDuration(0);
        }

        updateEmptyState();

        btnDownload.setOnClickListener(v -> handleDownloadClick());

        setupNetworkMonitoring();
    }

    private void updateEmptyState() {
        if (downloadList.isEmpty()) {
            layoutEmpty.setVisibility(View.VISIBLE);
            recyclerView.setVisibility(View.GONE);
        } else {
            layoutEmpty.setVisibility(View.GONE);
            recyclerView.setVisibility(View.VISIBLE);
        }
    }

    private void handleDownloadClick() {
        String rawUrl = etUrl.getText().toString().trim();
        if (TextUtils.isEmpty(rawUrl)) {
            Toast.makeText(this, "Vui lòng nhập đường dẫn tập tin", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!rawUrl.startsWith("http://") && !rawUrl.startsWith("https://")) {
            rawUrl = "http://" + rawUrl;
        }

        if (!hasStorageWritePermission()) {
            pendingDownloadUrl = rawUrl;
            showPermissionRationaleDialog();
            return;
        }

        startNewDownload(rawUrl);
        etUrl.setText("");
    }

    private boolean hasStorageWritePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Android 10+ uses MediaStore.Downloads without requiring WRITE_EXTERNAL_STORAGE
            return true;
        }
        return ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void showPermissionRationaleDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Yêu cầu quyền bộ nhớ ngoài")
                .setMessage("Ứng dụng cần quyền ghi vào bộ nhớ ngoài để lưu tập tin tải xuống. Vui lòng cấp quyền để tiếp tục.")
                .setPositiveButton("Cấp quyền", (dialog, which) -> ActivityCompat.requestPermissions(
                        MainActivity.this,
                        new String[]{
                                Manifest.permission.WRITE_EXTERNAL_STORAGE,
                                Manifest.permission.READ_EXTERNAL_STORAGE
                        },
                        REQUEST_STORAGE_PERMISSION
                ))
                .setNegativeButton("Hủy", (dialog, which) -> {
                    pendingDownloadUrl = null;
                    Toast.makeText(MainActivity.this, "Chưa được cấp quyền ghi bộ nhớ ngoài", Toast.LENGTH_SHORT).show();
                })
                .setCancelable(false)
                .show();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_STORAGE_PERMISSION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                if (pendingDownloadUrl != null) {
                    String url = pendingDownloadUrl;
                    pendingDownloadUrl = null;
                    startNewDownload(url);
                    etUrl.setText("");
                }
            } else {
                pendingDownloadUrl = null;
                new AlertDialog.Builder(this)
                        .setTitle("Không có quyền ghi")
                        .setMessage("Bạn đã từ chối quyền ghi bộ nhớ ngoài nên không thể tải tập tin.")
                        .setPositiveButton("Đóng", null)
                        .show();
            }
        }
    }

    private void startNewDownload(String urlString) {
        String guessedName = guessFileNameFromUrl(urlString);
        DownloadItem item = new DownloadItem(UUID.randomUUID().toString(), guessedName, urlString);
        item.setStatus(DownloadItem.STATUS_WAITING);

        downloadList.add(0, item);
        adapter.notifyItemInserted(0);
        recyclerView.scrollToPosition(0);
        updateEmptyState();
        DownloadStorageHelper.saveHistory(this, downloadList);

        executeDownloadTask(item);
    }

    private void retryDownload(DownloadItem item) {
        item.setStatus(DownloadItem.STATUS_WAITING);
        item.setProgress(0);
        item.setDownloadedBytes(0);
        notifyItemChanged(item);
        DownloadStorageHelper.saveHistory(this, downloadList);

        executeDownloadTask(item);
    }

    private void executeDownloadTask(DownloadItem item) {
        downloadExecutor.execute(() -> {
            if (!isNetworkAvailable()) {
                markItemFailed(item, true);
                return;
            }

            HttpURLConnection connection = null;
            InputStream input = null;
            OutputStream output = null;
            Uri mediaStoreUri = null;
            File legacyTargetFile = null;

            try {
                item.setStatus(DownloadItem.STATUS_DOWNLOADING);
                postItemUpdate(item);

                URL currentUrl = new URL(item.getUrl());
                int redirects = 0;
                while (redirects < 5) {
                    connection = (HttpURLConnection) currentUrl.openConnection();
                    connection.setConnectTimeout(15000);
                    connection.setReadTimeout(20000);
                    connection.setInstanceFollowRedirects(false);
                    connection.setRequestProperty("User-Agent", "AndroidDownloadManager/1.0");
                    connection.connect();

                    int code = connection.getResponseCode();
                    if (code == HttpURLConnection.HTTP_MOVED_PERM
                            || code == HttpURLConnection.HTTP_MOVED_TEMP
                            || code == HttpURLConnection.HTTP_SEE_OTHER
                            || code == 307
                            || code == 308) {
                        String location = connection.getHeaderField("Location");
                        connection.disconnect();
                        if (location == null) {
                            break;
                        }
                        currentUrl = new URL(currentUrl, location);
                        redirects++;
                    } else {
                        break;
                    }
                }

                if (connection == null) {
                    throw new IOException("Không thể kết nối tới máy chủ");
                }

                int responseCode = connection.getResponseCode();
                if (responseCode < 200 || responseCode >= 300) {
                    throw new IOException("HTTP error code: " + responseCode);
                }

                String disposition = connection.getHeaderField("Content-Disposition");
                String resolvedName = extractFileName(disposition, currentUrl.toString());
                if (!TextUtils.isEmpty(resolvedName)) {
                    item.setFileName(resolvedName);
                }

                long totalLength = connection.getContentLengthLong();
                item.setTotalBytes(totalLength);
                postItemUpdate(item);

                String mimeType = getMimeType(item.getFileName());

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ContentResolver resolver = getContentResolver();
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.Downloads.DISPLAY_NAME, item.getFileName());
                    values.put(MediaStore.Downloads.MIME_TYPE, mimeType);
                    values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                    values.put(MediaStore.Downloads.IS_PENDING, 1);

                    mediaStoreUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                    if (mediaStoreUri == null) {
                        throw new IOException("Không thể tạo tập tin trong thư mục Downloads");
                    }
                    output = resolver.openOutputStream(mediaStoreUri);
                    item.setContentUri(mediaStoreUri.toString());
                    item.setFilePath(Environment.DIRECTORY_DOWNLOADS + "/" + item.getFileName());
                } else {
                    File downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                    if (!downloadsDir.exists() && !downloadsDir.mkdirs()) {
                        throw new IOException("Không thể tạo thư mục Downloads");
                    }
                    legacyTargetFile = getUniqueFile(downloadsDir, item.getFileName());
                    item.setFileName(legacyTargetFile.getName());
                    item.setFilePath(legacyTargetFile.getAbsolutePath());
                    output = new FileOutputStream(legacyTargetFile);
                }

                if (output == null) {
                    throw new IOException("Không thể mở luồng ghi tập tin");
                }

                input = new BufferedInputStream(connection.getInputStream());
                byte[] buffer = new byte[8192];
                long downloaded = 0;
                int count;
                long lastUiUpdateTime = 0;

                while ((count = input.read(buffer)) != -1) {
                    if (!isNetworkAvailable()) {
                        throw new IOException("Mất kết nối Internet");
                    }
                    output.write(buffer, 0, count);
                    downloaded += count;
                    item.setDownloadedBytes(downloaded);

                    if (totalLength > 0) {
                        int progress = (int) ((downloaded * 100L) / totalLength);
                        item.setProgress(Math.min(100, Math.max(0, progress)));
                    }

                    long now = System.currentTimeMillis();
                    if (now - lastUiUpdateTime >= 150) {
                        lastUiUpdateTime = now;
                        postItemUpdate(item);
                    }
                }

                output.flush();

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && mediaStoreUri != null) {
                    ContentValues completedValues = new ContentValues();
                    completedValues.put(MediaStore.Downloads.IS_PENDING, 0);
                    getContentResolver().update(mediaStoreUri, completedValues, null, null);
                }

                if (item.getTotalBytes() <= 0) {
                    item.setTotalBytes(downloaded);
                }
                item.setProgress(100);
                item.setStatus(DownloadItem.STATUS_COMPLETE);
                mainHandler.post(() -> {
                    notifyItemChanged(item);
                    DownloadStorageHelper.saveHistory(MainActivity.this, downloadList);
                });

            } catch (Exception e) {
                // Clean up partial file on failure
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && mediaStoreUri != null) {
                    try {
                        getContentResolver().delete(mediaStoreUri, null, null);
                    } catch (Exception ignored) {
                    }
                    item.setContentUri("");
                } else if (legacyTargetFile != null && legacyTargetFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    legacyTargetFile.delete();
                }

                boolean networkIssue = !isNetworkAvailable() || (e instanceof IOException);
                markItemFailed(item, networkIssue);
            } finally {
                if (input != null) {
                    try {
                        input.close();
                    } catch (IOException ignored) {
                    }
                }
                if (output != null) {
                    try {
                        output.close();
                    } catch (IOException ignored) {
                    }
                }
                if (connection != null) {
                    connection.disconnect();
                }
            }
        });
    }

    private void markItemFailed(DownloadItem item, boolean isNetworkIssue) {
        item.setStatus(DownloadItem.STATUS_FAILED);
        mainHandler.post(() -> {
            notifyItemChanged(item);
            DownloadStorageHelper.saveHistory(MainActivity.this, downloadList);
            if (isNetworkIssue) {
                networkLostDuringSession = true;
                showNetworkErrorDialog();
            }
        });
    }

    private void postItemUpdate(DownloadItem item) {
        mainHandler.post(() -> notifyItemChanged(item));
    }

    private void notifyItemChanged(DownloadItem item) {
        int index = downloadList.indexOf(item);
        if (index >= 0) {
            adapter.notifyItemChanged(index);
        }
    }

    private void showNetworkErrorDialog() {
        if (isFinishing() || isDestroyed() || isNetworkErrorDialogShowing) {
            return;
        }
        isNetworkErrorDialogShowing = true;
        new AlertDialog.Builder(this)
                .setTitle("Sự cố kết nối Internet")
                .setMessage("Không thể tải tập tin do mất kết nối Internet hoặc lỗi đường truyền. Tập tin đã chuyển sang trạng thái thất bại.")
                .setPositiveButton("Đồng ý", (dialog, which) -> isNetworkErrorDialogShowing = false)
                .setOnDismissListener(dialog -> isNetworkErrorDialogShowing = false)
                .show();
    }

    private void setupNetworkMonitoring() {
        connectivityManager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (connectivityManager == null) {
            return;
        }

        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(@NonNull Network network) {
                mainHandler.post(() -> {
                    if (networkLostDuringSession) {
                        networkLostDuringSession = false;
                        promptRetryFailedTasks();
                    }
                });
            }

            @Override
            public void onLost(@NonNull Network network) {
                networkLostDuringSession = true;
            }
        };

        NetworkRequest request = new NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build();
        try {
            connectivityManager.registerNetworkCallback(request, networkCallback);
        } catch (Exception ignored) {
        }
    }

    private void promptRetryFailedTasks() {
        if (isFinishing() || isDestroyed() || isRetryDialogShowing) {
            return;
        }
        List<DownloadItem> failedItems = new ArrayList<>();
        for (DownloadItem item : downloadList) {
            if (item.getStatus() == DownloadItem.STATUS_FAILED) {
                failedItems.add(item);
            }
        }
        if (failedItems.isEmpty()) {
            return;
        }

        isRetryDialogShowing = true;
        new AlertDialog.Builder(this)
                .setTitle("Internet đã có trở lại")
                .setMessage("Có " + failedItems.size() + " tập tin bị tải thất bại. Bạn có muốn tải lại các task thất bại hay không?")
                .setPositiveButton("Tải lại", (dialog, which) -> {
                    for (DownloadItem item : failedItems) {
                        retryDownload(item);
                    }
                })
                .setNegativeButton("Không", null)
                .setOnDismissListener(dialog -> isRetryDialogShowing = false)
                .show();
    }

    private boolean isNetworkAvailable() {
        if (connectivityManager == null) {
            return false;
        }
        Network activeNetwork = connectivityManager.getActiveNetwork();
        if (activeNetwork == null) {
            return false;
        }
        NetworkCapabilities capabilities = connectivityManager.getNetworkCapabilities(activeNetwork);
        return capabilities != null && (
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                        || capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                        || capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        );
    }

    @Override
    public boolean onContextItemSelected(@NonNull MenuItem item) {
        int position = adapter.getSelectedPosition();
        if (position < 0 || position >= downloadList.size()) {
            return super.onContextItemSelected(item);
        }

        DownloadItem selectedItem = downloadList.get(position);
        int id = item.getItemId();

        if (id == DownloadAdapter.MENU_OPEN) {
            openDownloadedFile(selectedItem);
            return true;
        } else if (id == DownloadAdapter.MENU_DELETE) {
            deleteDownloadedItem(selectedItem, position);
            return true;
        } else if (id == DownloadAdapter.MENU_DETAILS) {
            showFileDetailsDialog(selectedItem);
            return true;
        } else if (id == DownloadAdapter.MENU_RETRY) {
            retryDownload(selectedItem);
            return true;
        }
        return super.onContextItemSelected(item);
    }

    private void openDownloadedFile(DownloadItem item) {
        if (item.getStatus() != DownloadItem.STATUS_COMPLETE) {
            Toast.makeText(this, "Tập tin chưa tải xong", Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            Uri fileUri = null;
            if (!TextUtils.isEmpty(item.getContentUri())) {
                fileUri = Uri.parse(item.getContentUri());
            } else if (!TextUtils.isEmpty(item.getFilePath())) {
                File file = new File(item.getFilePath());
                if (file.exists()) {
                    fileUri = FileProvider.getUriForFile(
                            this,
                            getPackageName() + ".fileprovider",
                            file
                    );
                }
            }

            if (fileUri == null) {
                Toast.makeText(this, "Không tìm thấy tập tin trên thiết bị", Toast.LENGTH_SHORT).show();
                return;
            }

            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(fileUri, getMimeType(item.getFileName()));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "Mở tập tin bằng"));
        } catch (Exception e) {
            Toast.makeText(this, "Không có ứng dụng hỗ trợ mở loại tập tin này", Toast.LENGTH_SHORT).show();
        }
    }

    private void deleteDownloadedItem(DownloadItem item, int position) {
        if (!TextUtils.isEmpty(item.getContentUri())) {
            try {
                getContentResolver().delete(Uri.parse(item.getContentUri()), null, null);
            } catch (Exception ignored) {
            }
        } else if (!TextUtils.isEmpty(item.getFilePath())) {
            File file = new File(item.getFilePath());
            if (file.exists()) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
        }

        downloadList.remove(position);
        adapter.notifyItemRemoved(position);
        updateEmptyState();
        DownloadStorageHelper.saveHistory(this, downloadList);
        Toast.makeText(this, "Đã xóa " + item.getFileName(), Toast.LENGTH_SHORT).show();
    }

    private void showFileDetailsDialog(DownloadItem item) {
        SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault());
        String dateStr = sdf.format(new Date(item.getCreatedAt()));

        StringBuilder info = new StringBuilder();
        info.append("Tên tập tin: ").append(item.getFileName()).append("\n\n");
        info.append("Kích thước: ").append(DownloadStorageHelper.formatFileSize(item.getTotalBytes())).append("\n\n");
        info.append("Trạng thái: ").append(item.getStatusText()).append("\n\n");
        info.append("Đường dẫn tải (Link):\n").append(item.getUrl()).append("\n\n");
        info.append("Vị trí lưu: ").append(TextUtils.isEmpty(item.getFilePath()) ? "Chưa lưu" : item.getFilePath()).append("\n\n");
        info.append("Thời gian: ").append(dateStr);

        new AlertDialog.Builder(this)
                .setTitle("Chi tiết tập tin")
                .setMessage(info.toString())
                .setPositiveButton("Đóng", null)
                .show();
    }

    private String guessFileNameFromUrl(String urlString) {
        try {
            String path = Uri.parse(urlString).getPath();
            if (path != null) {
                int lastSlash = path.lastIndexOf('/');
                if (lastSlash >= 0 && lastSlash < path.length() - 1) {
                    String name = URLDecoder.decode(path.substring(lastSlash + 1), "UTF-8");
                    if (!TextUtils.isEmpty(name)) {
                        return name;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return "download_" + System.currentTimeMillis();
    }

    private String extractFileName(String contentDisposition, String urlString) {
        if (!TextUtils.isEmpty(contentDisposition)) {
            int index = contentDisposition.indexOf("filename=");
            if (index >= 0) {
                String name = contentDisposition.substring(index + 9).trim();
                name = name.replace("\"", "");
                int semi = name.indexOf(';');
                if (semi >= 0) {
                    name = name.substring(0, semi).trim();
                }
                if (!TextUtils.isEmpty(name)) {
                    return name;
                }
            }
        }
        return guessFileNameFromUrl(urlString);
    }

    private File getUniqueFile(File dir, String fileName) {
        File candidate = new File(dir, fileName);
        if (!candidate.exists()) {
            return candidate;
        }
        int dot = fileName.lastIndexOf('.');
        String base = dot >= 0 ? fileName.substring(0, dot) : fileName;
        String ext = dot >= 0 ? fileName.substring(dot) : "";
        int counter = 1;
        while (candidate.exists()) {
            candidate = new File(dir, base + " (" + counter + ")" + ext);
            counter++;
        }
        return candidate;
    }

    private String getMimeType(String fileName) {
        String ext = "";
        int dot = fileName.lastIndexOf('.');
        if (dot >= 0 && dot < fileName.length() - 1) {
            ext = fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
        }
        String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        return mime != null ? mime : "application/octet-stream";
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (connectivityManager != null && networkCallback != null) {
            try {
                connectivityManager.unregisterNetworkCallback(networkCallback);
            } catch (Exception ignored) {
            }
        }
        downloadExecutor.shutdownNow();
    }
}
