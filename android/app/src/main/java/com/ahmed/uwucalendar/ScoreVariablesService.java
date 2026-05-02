package com.ahmed.uwucalendar;

import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class ScoreVariablesService extends RemoteViewsService {
    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new VariablesFactory(getApplicationContext());
    }

    static class VariablesFactory implements RemoteViewsFactory {
        private final Context ctx;
        private final List<String[]> vars = new ArrayList<>(); // [name, value]

        VariablesFactory(Context ctx) { this.ctx = ctx; }

        @Override public void onCreate() { loadData(); }
        @Override public void onDataSetChanged() { loadData(); }
        @Override public void onDestroy() {}

        private void loadData() {
            vars.clear();
            try {
                JSONObject data = WidgetData.load(ctx);
                JSONArray varList = data.optJSONArray("variables");
                if (varList == null) return;
                for (int i = 0; i < varList.length(); i++) {
                    JSONObject v = varList.getJSONObject(i);
                    vars.add(new String[]{ v.optString("name",""), v.optString("value","0") });
                }
            } catch (Exception ignored) {}
        }

        @Override public int getCount() { return vars.size(); }

        @Override
        public RemoteViews getViewAt(int position) {
            RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_variable_item);
            try {
                String[] v = vars.get(position);
                rv.setTextViewText(R.id.var_name,  v[0]);
                rv.setTextViewText(R.id.var_value, v[1]);

                // Tapping a variable adds its value to the score
                int varValue = 0;
                try { varValue = (int) Double.parseDouble(v[1]); } catch (Exception ignored) {}
                android.content.Intent fillIntent = new android.content.Intent();
                fillIntent.putExtra(ScoreAdjustReceiver.EXTRA_AMOUNT, varValue);
                fillIntent.setAction(ScoreAdjustReceiver.ACTION_ADD);
                rv.setOnClickFillInIntent(R.id.var_name,  fillIntent);
                rv.setOnClickFillInIntent(R.id.var_value, fillIntent);
            } catch (Exception ignored) {}
            return rv;
        }

        @Override public RemoteViews getLoadingView() { return null; }
        @Override public int getViewTypeCount() { return 1; }
        @Override public long getItemId(int pos) { return pos; }
        @Override public boolean hasStableIds() { return true; }
    }
}
