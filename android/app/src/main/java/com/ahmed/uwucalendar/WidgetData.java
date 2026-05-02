package com.ahmed.uwucalendar;

import android.content.Context;
import org.json.JSONObject;

public class WidgetData {

    public static JSONObject load(Context context) {
        try {
            String raw = context.getSharedPreferences("UWUWidget", Context.MODE_PRIVATE)
                    .getString("widget_data", "{}");
            return new JSONObject(raw != null ? raw : "{}");
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    public static boolean isAr(Context context) {
        try {
            JSONObject data = load(context);
            return "ar".equals(data.optString("language", "en"));
        } catch (Exception e) {
            return false;
        }
    }

    public static int colorForKey(String key) {
        if (key == null) return 0xFF3B82F6;
        switch (key) {
            case "red":    return 0xFFEF4444;
            case "green":  return 0xFF22C55E;
            case "purple": return 0xFFA855F7;
            case "orange": return 0xFFF97316;
            case "pink":   return 0xFFEC4899;
            case "yellow": return 0xFFEAB308;
            case "cyan":   return 0xFF06B6D4;
            case "indigo": return 0xFF6366F1;
            case "teal":   return 0xFF14B8A6;
            default:       return 0xFF3B82F6;
        }
    }
}
