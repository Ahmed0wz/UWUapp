package com.ahmed.uwucalendar;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

public class BgPickerActivity extends Activity {

    private static final int REQUEST_IMAGE = 7777;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Use ACTION_GET_CONTENT — more universally supported than ACTION_OPEN_DOCUMENT
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("image/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(intent, "Select alarm background"), REQUEST_IMAGE);
        } catch (Exception e) {
            finish();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_IMAGE && resultCode == RESULT_OK
                && data != null && data.getData() != null) {
            Uri uri = data.getData();
            // Copy image to app's private storage so we always have access
            try {
                java.io.InputStream in = getContentResolver().openInputStream(uri);
                java.io.File dest = new java.io.File(getFilesDir(), "alarm_bg.jpg");
                java.io.FileOutputStream out = new java.io.FileOutputStream(dest);
                byte[] buf = new byte[4096];
                int len;
                while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
                in.close(); out.close();
                // Store local file path instead of content URI
                getSharedPreferences(AlarmPlugin.BG_PREFS, MODE_PRIVATE).edit()
                        .putString(AlarmPlugin.BG_PREF_URI, dest.getAbsolutePath())
                        .apply();
            } catch (Exception e) {
                // Fallback: store original URI
                getSharedPreferences(AlarmPlugin.BG_PREFS, MODE_PRIVATE).edit()
                        .putString(AlarmPlugin.BG_PREF_URI, uri.toString())
                        .apply();
            }
        }
        finish();
    }
}
