package com.ahmed.uwucalendar;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Bundle;

public class RingtonePickerActivity extends Activity {

    public static final String EXTRA_CURRENT_URI = "current_uri";
    public static final String PREFS_NAME        = "uwu_ringtone_result";
    public static final String PREF_URI          = "uri";
    public static final String PREF_NAME         = "name";
    public static final String PREF_READY        = "ready";

    private static final int REQUEST_CODE = 5555;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String currentUri = getIntent().getStringExtra(EXTRA_CURRENT_URI);

        // Clear previous result
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                .putBoolean(PREF_READY, false).apply();

        Intent intent = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE,         RingtoneManager.TYPE_ALL);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT,  false);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE,        "Select alarm sound");
        if (currentUri != null && !currentUri.isEmpty()) {
            intent.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(currentUri));
        }
        startActivityForResult(intent, REQUEST_CODE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_CODE) {
            SharedPreferences.Editor ed = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit();
            if (resultCode == RESULT_OK && data != null) {
                Uri uri = data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
                String uriStr = uri != null ? uri.toString() : "";
                String name   = "Default";
                if (uri != null) {
                    try {
                        android.media.Ringtone r = RingtoneManager.getRingtone(this, uri);
                        if (r != null) name = r.getTitle(this);
                    } catch (Exception ignored) {}
                }
                ed.putString(PREF_URI,  uriStr)
                  .putString(PREF_NAME, name)
                  .putBoolean(PREF_READY, true)
                  .apply();
            } else {
                ed.putBoolean(PREF_READY, false).apply();
            }
            finish();
        }
    }
}
