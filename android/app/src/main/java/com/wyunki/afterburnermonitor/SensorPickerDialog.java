package com.wyunki.afterburnermonitor;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** HWiNFO 监控项搜索、勾选与智能默认。 */
final class SensorPickerDialog {
    private final MainActivity activity;
    private final Runnable onSaved;
    private final List<PickItem> allItems = new ArrayList<>();
    private final List<PickItem> filteredItems = new ArrayList<>();
    private final Set<String> selected = new LinkedHashSet<>();
    private Dialog dialog;
    private TextView subtitle;
    private TextView countText;
    private Button saveButton;
    private PickAdapter adapter;
    private boolean loaded;
    private boolean resetToDefault;
    private boolean saving;

    SensorPickerDialog(MainActivity activity) {
        this(activity, null);
    }

    SensorPickerDialog(MainActivity activity, Runnable onSaved) {
        this.activity = activity;
        this.onSaved = onSaved;
    }

    void show() {
        dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = Ui.vertical(activity);
        root.setBackground(Ui.rounded(Color.rgb(22, 26, 36), Ui.dp(activity, 18), 0, 0));
        int padding = Ui.dp(activity, 16);
        root.setPadding(padding, Ui.dp(activity, 16), padding, Ui.dp(activity, 14));

        TextView title = Ui.text(activity, "选择 HWiNFO 监控项", 19, Ui.TEXT);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        root.addView(title);
        subtitle = Ui.text(activity, "正在读取电脑端读数…", 11, Ui.MUTED);
        subtitle.setPadding(0, Ui.dp(activity, 5), 0, Ui.dp(activity, 10));
        root.addView(subtitle);

        EditText search = new EditText(activity);
        search.setHint("搜索名称或传感器…");
        search.setHintTextColor(Ui.FAINT);
        search.setTextColor(Ui.TEXT);
        search.setSingleLine(true);
        search.setPadding(Ui.dp(activity, 11), 0, Ui.dp(activity, 11), 0);
        search.setBackground(Ui.rounded(Ui.SURFACE_DARK, Ui.dp(activity, 9),
                Ui.dp(activity, 1), Ui.BORDER));
        root.addView(search, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(activity, 44)));

        LinearLayout tools = Ui.horizontal(activity);
        tools.setPadding(0, Ui.dp(activity, 9), 0, Ui.dp(activity, 7));
        Button all = Ui.button(activity, "全选", false);
        all.setOnClickListener(v -> selectAll(true));
        tools.addView(all);
        Button none = Ui.button(activity, "全不选", false);
        none.setOnClickListener(v -> selectAll(false));
        tools.addView(none);
        Button smart = Ui.button(activity, "智能默认", false);
        smart.setOnClickListener(v -> selectSmart());
        tools.addView(smart);
        countText = Ui.text(activity, "已选 0", 11, Ui.MUTED);
        countText.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        tools.addView(countText, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        root.addView(tools);

        ListView list = new ListView(activity);
        list.setDivider(new ColorDrawable(Color.rgb(31, 36, 50)));
        list.setDividerHeight(1);
        list.setBackground(Ui.rounded(Ui.SURFACE_DARK, Ui.dp(activity, 9),
                Ui.dp(activity, 1), Ui.BORDER));
        adapter = new PickAdapter();
        list.setAdapter(adapter);
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout actions = Ui.horizontal(activity);
        actions.setPadding(0, Ui.dp(activity, 12), 0, 0);
        Button cancel = Ui.button(activity, "取消", false);
        cancel.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        cancelParams.setMargins(0, 0, Ui.dp(activity, 5), 0);
        actions.addView(cancel, cancelParams);
        saveButton = Ui.button(activity, "保存", true);
        saveButton.setEnabled(false);
        saveButton.setOnClickListener(v -> save());
        LinearLayout.LayoutParams saveParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        saveParams.setMargins(Ui.dp(activity, 5), 0, 0, 0);
        actions.addView(saveButton, saveParams);
        root.addView(actions);

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { filter(s.toString()); }
        });

        dialog.setContentView(root);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = (int) (activity.getResources().getDisplayMetrics().widthPixels * 0.96f);
            int height = (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.92f);
            window.setLayout(width, height);
            window.setGravity(Gravity.CENTER);
        }
        load();
    }

    private void load() {
        activity.submit(api -> api.get("/api/hwinfo/list"), (result, error) -> {
            if (dialog == null || !dialog.isShowing()) return;
            if (error != null) {
                subtitle.setText("读取失败：" + MainActivity.friendlyError(error));
                return;
            }
            if (result == null || !result.optBoolean("ok", false)) {
                subtitle.setText(result == null ? "HWiNFO 共享内存不可用"
                        : result.optString("msg", "HWiNFO 共享内存不可用"));
                return;
            }
            allItems.clear();
            selected.clear();
            JSONArray items = result.optJSONArray("items");
            if (items != null) {
                for (int i = 0; i < items.length(); i++) {
                    JSONObject object = items.optJSONObject(i);
                    if (object != null) allItems.add(PickItem.from(object));
                }
            }
            resetToDefault = result.isNull("selected");
            JSONArray saved = result.optJSONArray("selected");
            if (saved != null) {
                for (int i = 0; i < saved.length(); i++) selected.add(saved.optString(i, ""));
            } else {
                for (PickItem item : allItems) if (item.auto) selected.add(item.key);
            }
            loaded = true;
            saveButton.setEnabled(true);
            subtitle.setText("HWiNFO 上报 " + result.optInt("all_count", allItems.size())
                    + " 条读数，可显示 " + allItems.size() + " 条");
            filter("");
            updateCount();
        });
    }

    private void filter(String query) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        filteredItems.clear();
        for (PickItem item : allItems) {
            if (needle.isEmpty() || item.label.toLowerCase(Locale.ROOT).contains(needle)
                    || item.source.toLowerCase(Locale.ROOT).contains(needle)) {
                filteredItems.add(item);
            }
        }
        adapter.notifyDataSetChanged();
    }

    private void selectAll(boolean checked) {
        if (!loaded) return;
        selected.clear();
        if (checked) for (PickItem item : allItems) selected.add(item.key);
        resetToDefault = false;
        adapter.notifyDataSetChanged();
        updateCount();
    }

    private void selectSmart() {
        if (!loaded) return;
        selected.clear();
        for (PickItem item : allItems) if (item.auto) selected.add(item.key);
        resetToDefault = true;
        adapter.notifyDataSetChanged();
        updateCount();
        activity.toast("已恢复智能默认，保存后生效");
    }

    private void updateCount() {
        countText.setText("已选 " + selected.size() + (resetToDefault ? " · 默认" : ""));
    }

    private void save() {
        if (!loaded || saving) return;
        saving = true;
        saveButton.setEnabled(false);
        saveButton.setText("保存中…");
        activity.submit(api -> {
            JSONObject body = new JSONObject();
            if (resetToDefault) body.put("reset", true);
            else body.put("keys", new JSONArray(selected));
            return api.post("/api/hwinfo/selected", body);
        }, (result, error) -> {
            saving = false;
            if (dialog == null || !dialog.isShowing()) return;
            saveButton.setEnabled(true);
            saveButton.setText("保存");
            if (error != null || result == null || !result.optBoolean("ok", false)) {
                activity.toast(error == null ? "保存失败" : "保存失败：" + MainActivity.friendlyError(error));
                return;
            }
            activity.toast(resetToDefault ? "已恢复智能默认" : "已保存 " + selected.size() + " 项");
            dialog.dismiss();
            activity.refreshSoon();
            if (onSaved != null) onSaved.run();
        });
    }

    private final class PickAdapter extends BaseAdapter {
        @Override public int getCount() { return filteredItems.size(); }
        @Override public PickItem getItem(int position) { return filteredItems.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Holder holder;
            if (convertView == null) {
                LinearLayout row = Ui.horizontal(activity);
                row.setPadding(Ui.dp(activity, 8), Ui.dp(activity, 7),
                        Ui.dp(activity, 10), Ui.dp(activity, 7));
                CheckBox check = new CheckBox(activity);
                row.addView(check);
                LinearLayout labels = Ui.vertical(activity);
                TextView label = Ui.text(activity, "", 13, Ui.TEXT);
                label.setSingleLine(true);
                label.setEllipsize(android.text.TextUtils.TruncateAt.END);
                labels.addView(label);
                TextView source = Ui.text(activity, "", 10, Ui.MUTED);
                source.setSingleLine(true);
                source.setEllipsize(android.text.TextUtils.TruncateAt.END);
                labels.addView(source);
                row.addView(labels, new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                TextView value = Ui.text(activity, "", 11, Ui.MUTED);
                value.setPadding(Ui.dp(activity, 8), 0, 0, 0);
                row.addView(value);
                holder = new Holder(row, check, label, source, value);
                row.setTag(holder);
                check.setOnCheckedChangeListener((button, checked) -> {
                    if (holder.item != null) toggle(holder.item, checked);
                });
                row.setOnClickListener(v -> {
                    if (holder.item != null) toggle(holder.item, !selected.contains(holder.item.key));
                });
                convertView = row;
            } else {
                holder = (Holder) convertView.getTag();
            }
            PickItem item = getItem(position);
            holder.item = item;
            holder.label.setText(item.label);
            holder.source.setText(MainActivity.groupName(item.group)
                    + (item.source.isEmpty() ? "" : " · " + item.source));
            holder.value.setText(item.value == null ? "--" : MainActivity.smartNumber(item.value) + item.unit);
            holder.check.setOnCheckedChangeListener(null);
            holder.check.setChecked(selected.contains(item.key));
            holder.check.setOnCheckedChangeListener((button, checked) -> {
                if (holder.item != null) toggle(holder.item, checked);
            });
            return convertView;
        }
    }

    private void toggle(PickItem item, boolean checked) {
        if (checked) selected.add(item.key);
        else selected.remove(item.key);
        resetToDefault = false;
        adapter.notifyDataSetChanged();
        updateCount();
    }

    private static final class Holder {
        final LinearLayout row;
        final CheckBox check;
        final TextView label;
        final TextView source;
        final TextView value;
        PickItem item;

        Holder(LinearLayout row, CheckBox check, TextView label, TextView source, TextView value) {
            this.row = row;
            this.check = check;
            this.label = label;
            this.source = source;
            this.value = value;
        }
    }

    private static final class PickItem {
        String key;
        String label;
        String group;
        String source;
        String unit;
        Double value;
        boolean auto;

        static PickItem from(JSONObject object) {
            PickItem item = new PickItem();
            item.key = object.optString("key", "");
            item.label = object.optString("label", "");
            item.group = object.optString("group", "other");
            item.source = object.optString("source", "");
            item.unit = object.optString("unit", "");
            item.value = Models.nullableDouble(object, "value");
            item.auto = object.optBoolean("auto", false);
            return item;
        }
    }
}
