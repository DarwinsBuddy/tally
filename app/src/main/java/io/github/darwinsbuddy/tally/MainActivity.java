package io.github.darwinsbuddy.tally;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ListView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private static final String PREFS = "tally";
    private static final String KEY = "counters";

    private static final class Counter {
        String name;
        long value;
        Counter(String name, long value) { this.name = name; this.value = value; }
    }

    private final List<Counter> counters = new ArrayList<>();
    private Adapter adapter;
    private TextView total;
    private TextView empty;
    private ListView list;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        list = findViewById(R.id.list);
        total = findViewById(R.id.total);
        empty = findViewById(R.id.empty);
        adapter = new Adapter();
        list.setAdapter(adapter);

        list.setOnItemClickListener((parent, view, position, id) -> {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            change(position, +1);
        });
        list.setOnItemLongClickListener((parent, view, position, id) -> {
            showActions(position);
            return true;
        });
        findViewById(R.id.add).setOnClickListener(v -> promptName(null, name -> {
            counters.add(new Counter(name, 0));
            saveAndRefresh();
            list.smoothScrollToPosition(counters.size() - 1);
        }));

        findViewById(R.id.privacy).setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.privacy_url))));
            } catch (ActivityNotFoundException ignored) {
                // No browser installed: nothing to open.
            }
        });

        applyInsets();
        load();
        if (counters.isEmpty()) {
            counters.add(new Counter(getString(R.string.default_name), 0));
            save();
        }
        refresh();
    }

    /** Keeps content clear of the status bar and navigation bar (edge-to-edge on Android 15+). */
    @SuppressWarnings("deprecation")
    private void applyInsets() {
        View root = findViewById(R.id.root);
        View header = findViewById(R.id.header);
        View add = findViewById(R.id.add);
        int headerTop = header.getPaddingTop();
        int listBottom = list.getPaddingBottom();
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) add.getLayoutParams();
        int addBottom = lp.bottomMargin;
        int addEnd = lp.getMarginEnd();
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = insets.getSystemWindowInsetTop();
            int bottom = insets.getSystemWindowInsetBottom();
            int left = insets.getSystemWindowInsetLeft();
            int right = insets.getSystemWindowInsetRight();
            v.setPadding(left, 0, right, 0);
            header.setPadding(header.getPaddingLeft(), headerTop + top,
                    header.getPaddingRight(), header.getPaddingBottom());
            list.setPadding(0, list.getPaddingTop(), 0, listBottom + bottom);
            lp.bottomMargin = addBottom + bottom;
            lp.setMarginEnd(addEnd);
            add.setLayoutParams(lp);
            return insets;
        });
    }

    private void change(int position, long delta) {
        Counter c = counters.get(position);
        c.value += delta;
        saveAndRefresh();
    }

    private void showActions(int position) {
        Counter c = counters.get(position);
        String[] items = {getString(R.string.rename), getString(R.string.reset), getString(R.string.delete)};
        new AlertDialog.Builder(this)
                .setTitle(c.name)
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        promptName(c.name, name -> { c.name = name; saveAndRefresh(); });
                    } else if (which == 1) {
                        confirm(getString(R.string.confirm_reset, c.name), () -> { c.value = 0; saveAndRefresh(); });
                    } else {
                        confirm(getString(R.string.confirm_delete, c.name), () -> { counters.remove(c); saveAndRefresh(); });
                    }
                })
                .show();
    }

    private interface NameCallback { void onName(String name); }

    private void promptName(String current, NameCallback cb) {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setHint(R.string.name_hint);
        input.setSingleLine(true);
        if (current != null) { input.setText(current); input.setSelection(current.length()); }
        FrameLayout box = new FrameLayout(this);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input);
        new AlertDialog.Builder(this)
                .setTitle(current == null ? R.string.add_counter : R.string.rename)
                .setView(box)
                .setPositiveButton(R.string.ok, (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) name = getString(R.string.default_name) + " " + (counters.size() + 1);
                    cb.onName(name);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
        input.requestFocus();
    }

    private void confirm(String message, Runnable action) {
        new AlertDialog.Builder(this)
                .setMessage(message)
                .setPositiveButton(R.string.ok, (d, w) -> action.run())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void saveAndRefresh() { save(); refresh(); }

    private void refresh() {
        long sum = 0;
        for (Counter c : counters) sum += c.value;
        total.setText(getString(R.string.total, sum));
        boolean none = counters.isEmpty();
        empty.setVisibility(none ? View.VISIBLE : View.GONE);
        list.setVisibility(none ? View.GONE : View.VISIBLE);
        adapter.notifyDataSetChanged();
    }

    private void load() {
        counters.clear();
        SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
        try {
            JSONArray a = new JSONArray(p.getString(KEY, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                counters.add(new Counter(o.getString("n"), o.getLong("v")));
            }
        } catch (JSONException ignored) {
            counters.clear();
        }
    }

    private void save() {
        JSONArray a = new JSONArray();
        try {
            for (Counter c : counters) a.put(new JSONObject().put("n", c.name).put("v", c.value));
        } catch (JSONException ignored) {
            return;
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY, a.toString()).apply();
    }

    private final class Adapter extends BaseAdapter {
        @Override public int getCount() { return counters.size(); }
        @Override public Object getItem(int i) { return counters.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int position, View view, ViewGroup parent) {
            if (view == null) {
                view = LayoutInflater.from(MainActivity.this).inflate(R.layout.row_counter, parent, false);
            }
            Counter c = counters.get(position);
            ((TextView) view.findViewById(R.id.name)).setText(c.name);
            ((TextView) view.findViewById(R.id.count)).setText(String.valueOf(c.value));
            View plus = view.findViewById(R.id.plus);
            View minus = view.findViewById(R.id.minus);
            plus.setContentDescription(getString(R.string.increment, c.name));
            minus.setContentDescription(getString(R.string.decrement, c.name));
            plus.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                change(position, +1);
            });
            minus.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                change(position, -1);
            });
            return view;
        }
    }
}
