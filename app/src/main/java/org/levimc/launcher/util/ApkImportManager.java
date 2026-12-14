package org.levimc.launcher.util;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import org.levimc.launcher.R;
import org.levimc.launcher.core.versions.VersionManager;
import org.levimc.launcher.ui.dialogs.ApkVersionConfirmDialog;
import org.levimc.launcher.ui.dialogs.CustomAlertDialog;
import org.levimc.launcher.ui.dialogs.InstallProgressDialog;
import org.levimc.launcher.ui.views.MainViewModel;

import java.io.File;
import java.util.List;
import java.util.concurrent.Executors;

public class ApkImportManager {
    private final Activity activity;
    private final MainViewModel viewModel;
    private final InstallProgressDialog progressDialog;
    private OnImportCompleteListener importCompleteListener;

    public interface OnImportCompleteListener {
        void onImportComplete();
    }

    public ApkImportManager(Activity activity, MainViewModel viewModel) {
        this.activity = activity;
        this.viewModel = viewModel;
        this.progressDialog = new InstallProgressDialog(activity);
    }

    public void setOnImportCompleteListener(OnImportCompleteListener listener) {
        this.importCompleteListener = listener;
    }

    public void handleApkImportResult(Intent data) {
        Uri apkUri = data.getData();
        if (apkUri == null) return;
        StorageAccess.retainReadPermission(activity, data, apkUri);
        
        String fileName = ApkUtils.getImportFileName(activity, apkUri);
        boolean isApks = ApkUtils.isSplitBundle(fileName);
        if (!isApks && fileName != null && !fileName.toLowerCase(java.util.Locale.ROOT).endsWith(".apk")) {
            showInvalidApk(R.string.not_apk_or_apks);
            return;
        }
        showProgress();
        // APK parsing and temporary file copies can be large; do not block the UI thread.
        java.util.concurrent.ExecutorService worker = Executors.newSingleThreadExecutor();
        worker.execute(() -> {
            FritzApkInspection.Result result;
            try {
                result = FritzApkInspection.inspect(activity.getApplicationContext(), apkUri, isApks);
            } finally {
                worker.shutdown();
            }
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                dismissProgress();
                if (result.error != null) {
                    showInvalidApk(result.error);
                } else {
                    showVersionDialog(result.version, (installer, dirName) -> installer.install(apkUri, dirName));
                }
            });
        });
    }

    private void showInvalidApk(int message) {
        showInvalidApk(activity.getString(message));
    }

    private void showInvalidApk(String message) {
        new CustomAlertDialog(activity)
                .setTitleText(activity.getString(R.string.illegal_apk_title))
                .setMessage(message)
                .setPositiveButton(activity.getString(R.string.exit), v -> {})
                .show();
    }

    /** Installs a downloaded split APK set (base first) as a new instance, asking for its name first. */
    public void installDownloadedFiles(List<File> apkFiles, String initialVersionName) {
        showVersionDialog(initialVersionName, (installer, dirName) -> installer.installFiles(apkFiles, dirName));
    }

    private interface InstallStarter {
        void start(ApkInstaller installer, String dirName);
    }

    private void showVersionDialog(String initialVersionName, InstallStarter starter) {
        ApkVersionConfirmDialog dialog = new ApkVersionConfirmDialog()
                .setInitialVersionName(initialVersionName)
                .setCallback(new ApkVersionConfirmDialog.Callback() {
                    @Override
                    public void onInstallClicked(String versionName) {
                        showProgress();
                        java.util.concurrent.ExecutorService installWorker = Executors.newSingleThreadExecutor();
                        ApkInstaller installer = new ApkInstaller(activity, installWorker, new ApkInstaller.InstallCallback() {
                            @Override
                            public void onProgress(int progress) {
                                activity.runOnUiThread(() -> { if (isActivityAlive()) progressDialog.setProgress(progress); });
                            }

                            @Override
                            public void onSuccess(String versionName) {
                                activity.runOnUiThread(() -> {
                                    if (!isActivityAlive()) return;
                                    dismissProgress();
                                    Toast.makeText(
                                            activity,
                                            activity.getString(R.string.install_done, versionName),
                                            Toast.LENGTH_LONG
                                    ).show();
                                    VersionManager.get(activity).loadAllVersions();
                                    if (importCompleteListener != null) {
                                        importCompleteListener.onImportComplete();
                                    }
                                });
                            }

                            @Override
                            public void onError(String errorMsg) {
                                activity.runOnUiThread(() -> {
                                    if (!isActivityAlive()) return;
                                    dismissProgress();
                                    Toast.makeText(activity, errorMsg, Toast.LENGTH_LONG).show();
                                });
                            }
                        });
                        try {
                            starter.start(installer, versionName);
                        } finally {
                            installWorker.shutdown();
                        }
                    }

                    @Override
                    public void onCancelled() {
                    }
                });
        dialog.show(((AppCompatActivity) activity).getSupportFragmentManager(), "ApkVersionConfirmDialog");
    }

    private boolean isActivityAlive() { return !activity.isFinishing() && !activity.isDestroyed(); }

    public void dispose() {
        importCompleteListener = null;
        if (progressDialog.isShowing()) progressDialog.dismissImmediately();
    }

    void showProgress() {
        if (!isActivityAlive()) return;
        progressDialog.setProgress(0);
        if (!progressDialog.isShowing()) progressDialog.show();
    }

    void dismissProgress() {
        if (progressDialog.isShowing()) progressDialog.dismissImmediately();
    }

    public void handleActivityResult(int resultCode, Intent data) {
        if (resultCode == Activity.RESULT_OK && data != null) {
            handleApkImportResult(data);
        }
    }

}
