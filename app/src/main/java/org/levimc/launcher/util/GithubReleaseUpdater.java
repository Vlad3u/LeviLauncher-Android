package org.levimc.launcher.util;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.util.Log;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;

import org.json.JSONArray;
import org.json.JSONObject;
import org.levimc.launcher.R;
import org.levimc.launcher.ui.dialogs.CustomAlertDialog;

import java.io.IOException;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class GithubReleaseUpdater {
    private static final String TAG = "GithubReleaseUpdater";
    private static final String GITHUB_LATEST_API = "https://api.github.com/repos/%s/%s/releases/latest";
    private static final String PREF_IGNORED_VERSION = "update_ignored_version";
    private final Activity activity;
    private final String owner;
    private final String repo;
    private final OkHttpClient client = new OkHttpClient();
    private ActivityResultLauncher<Intent> permissionResultLauncher;

    public GithubReleaseUpdater(Activity activity, String owner, String repo,
                                ActivityResultLauncher<Intent> permissionResultLauncher) {
        this.activity = activity;
        this.owner = owner;
        this.repo = repo;
        this.permissionResultLauncher = permissionResultLauncher;
    }

    public static int compareVersion(String a, String b) {
        return FritzVersion.compare(a, b);
    }

    public void checkUpdate() {
        String url = String.format(GITHUB_LATEST_API, owner, repo);
        Request request = new Request.Builder().url(url).build();
        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                Log.e(TAG, "Request failed: " + e.getMessage());
                notifyCheck(R.string.fritz_update_error);
            }

            @Override
            public void onResponse(Call call, Response response) {
                try (Response ignored = response) {
                    if (response.code() == 404) {
                        Log.i(TAG, "No published fork release yet");
                        notifyCheck(R.string.fritz_no_release);
                        return;
                    }
                    if (!response.isSuccessful() || response.body() == null) {
                        Log.w(TAG, "Update check HTTP " + response.code());
                        notifyCheck(R.string.fritz_update_error);
                        return;
                    }
                    String body = response.body().string();
                    JSONObject json = new JSONObject(body);
                    String latestVersion = json.getString("tag_name");
                    if (!FritzVersion.isForkVersion(latestVersion)) {
                        Log.w(TAG, "Ignoring non-fork release tag");
                        notifyCheck(R.string.fritz_update_error);
                        return;
                    }
                    JSONArray assets = json.getJSONArray("assets");
                    String downloadUrl = null;
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject asset = assets.getJSONObject(i);
                        String name = asset.getString("name");
                        String expected = "Fritz-Fork-LeviLauncher-" + latestVersion.replaceFirst("^v", "") + ".apk";
                        String candidate = asset.getString("browser_download_url");
                        String expectedUrl = "https://github.com/" + owner + "/" + repo
                                + "/releases/download/" + latestVersion + "/" + expected;
                        if (name.equals(expected) && candidate.equals(expectedUrl)) {
                            downloadUrl = candidate;
                            break;
                        }
                    }
                    if (downloadUrl == null) {
                        Log.e(TAG, "No APK asset found in release.");
                        notifyCheck(R.string.fritz_update_error);
                        return;
                    }
                    String localVersion = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0).versionName;
                    if (compareVersion(latestVersion, localVersion) > 0) {
                        showUpdateDialog(latestVersion, downloadUrl);
                    } else {
                        activity.runOnUiThread(() ->
                                Toast.makeText(activity, activity.getString(R.string.already_latest_version, localVersion), Toast.LENGTH_SHORT).show());
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Parse error: " + e.getMessage());
                    notifyCheck(R.string.fritz_update_error);
                }
            }
        });
    }

    public void checkUpdateOnLaunch() {
        String url = String.format(GITHUB_LATEST_API, owner, repo);
        Request request = new Request.Builder().url(url).build();
        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                Log.e(TAG, "Request failed: " + e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) {
                try (Response ignored = response) {
                    if (response.code() == 404) {
                        Log.i(TAG, "No published fork release yet");
                        return;
                    }
                    if (!response.isSuccessful() || response.body() == null) {
                        Log.w(TAG, "Update check HTTP " + response.code());
                        return;
                    }
                    String body = response.body().string();
                    JSONObject json = new JSONObject(body);
                    String latestVersion = json.getString("tag_name");
                    if (!FritzVersion.isForkVersion(latestVersion)) {
                        Log.w(TAG, "Ignoring non-fork release tag");
                        return;
                    }
                    JSONArray assets = json.getJSONArray("assets");
                    String downloadUrl = null;
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject asset = assets.getJSONObject(i);
                        String name = asset.getString("name");
                        String expected = "Fritz-Fork-LeviLauncher-" + latestVersion.replaceFirst("^v", "") + ".apk";
                        String candidate = asset.getString("browser_download_url");
                        String expectedUrl = "https://github.com/" + owner + "/" + repo
                                + "/releases/download/" + latestVersion + "/" + expected;
                        if (name.equals(expected) && candidate.equals(expectedUrl)) {
                            downloadUrl = candidate;
                            break;
                        }
                    }
                    if (downloadUrl == null) {
                        Log.e(TAG, "No APK asset found in release.");
                        return;
                    }
                    String localVersion = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0).versionName;
                    SharedPreferences prefs = activity.getSharedPreferences("no_update_version", Context.MODE_PRIVATE);
                    String ignoredVersion = prefs.getString(PREF_IGNORED_VERSION, "");

                    if (compareVersion(latestVersion, localVersion) > 0
                            && !ignoredVersion.equals(latestVersion)) {
                        showUpdateDialogWithIgnore(latestVersion, downloadUrl);
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Parse error: " + e.getMessage());
                }
            }
        });
    }

    private void showUpdateDialog(String version, String url) {
        activity.runOnUiThread(() -> {
            CustomAlertDialog dialog = new CustomAlertDialog(activity);
            dialog.setTitleText(activity.getString(R.string.new_version_found, version));
            dialog.setMessage(activity.getString(R.string.update_question));
            dialog.setPositiveButton(activity.getString(R.string.download_update), (d) -> openReleaseAsset(url));
            dialog.setNegativeButton(activity.getString(R.string.cancel), null);
            dialog.show();
        });
    }

    private void showUpdateDialogWithIgnore(String version, String url) {
        activity.runOnUiThread(() -> {
            CustomAlertDialog dialog = new CustomAlertDialog(activity);
            dialog.setTitleText(activity.getString(R.string.new_version_found, version));
            dialog.setMessage(activity.getString(R.string.update_question));
            dialog.setPositiveButton(activity.getString(R.string.download_update), (d) -> openReleaseAsset(url));
            dialog.setNegativeButton(activity.getString(R.string.cancel), null);
            dialog.setNeutralButton(activity.getString(R.string.ignore_this_version), (d) -> ignoreThisVersion(version));
            dialog.show();
        });
    }

    private void ignoreThisVersion(String version) {
        SharedPreferences prefs = activity.getSharedPreferences("no_update_version", Context.MODE_PRIVATE);
        prefs.edit().putString(PREF_IGNORED_VERSION, version).apply();
        activity.runOnUiThread(() -> Toast.makeText(activity, activity.getString(R.string.version_ignored), Toast.LENGTH_SHORT).show());
    }

    private void notifyCheck(int message) {
        activity.runOnUiThread(() -> {
            if (!activity.isFinishing() && !activity.isDestroyed())
                Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
        });
    }

    private void openReleaseAsset(String url) {
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (RuntimeException e) {
            Log.w(TAG, "Cannot open release asset", e);
        }
    }
}
