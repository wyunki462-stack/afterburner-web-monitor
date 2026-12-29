package com.wyunki.afterburnermonitor;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

/** 原网页设置面板的原生 Android 版本。 */
final class SettingsDialog {
    private final MainActivity activity;
    private final Map<String, Switch> autoSwitches = new HashMap<>();
    private final Map<String, TextView> autoDescriptions = new HashMap<>();
    private Dialog dialog;
    private TextView addressText;
    private TextView abState;
    private TextView rtssState;
    private TextView hwState;
    private TextView smState;
    private TextView pickState;
    private boolean remoteLoaded;
    private boolean saving;

    SettingsDialog(MainActivity activity) {
        this.activity = activity;
    }

    void show() {
        dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = Ui.vertical(activity);
        root.setBackground(Ui.rounded(Color.rgb(22, 26, 36), Ui.dp(activity, 18), 0, 0));
        int padding = Ui.dp(activity, 18);
        root.setPadding(padding, Ui.dp(activity, 14), padding, Ui.dp(activity, 12));

        LinearLayout header = Ui.horizontal(activity);
        TextView title = Ui.text(activity, "设置", 20, Ui.TEXT);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button close = Ui.button(activity, "完成", true);
        close.setOnClickListener(v -> dialog.dismiss());
        header.addView(close);
        root.addView(header);

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        LinearLayout content = Ui.vertical(activity);
        content.setPadding(0, Ui.dp(activity, 6), 0, Ui.dp(activity, 8));
        buildContent(content);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        dialog.setContentView(root);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = (int) (activity.getResources().getDisplayMetrics().widthPixels * 0.94f);
            int height = (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.88f);
            window.setLayout(width, height);
            window.setGravity(Gravity.CENTER);
        }
        load();
    }

    private void buildContent(LinearLayout content) {
        addSection(content, "本机与连接");
        addressText = Ui.text(activity, activity.api() == null ? "未设置" : activity.api().getBaseUrl(), 11, Ui.MUTED);
        addActionRow(content, "电脑服务地址", addressText, "修改", activity::showServerDialog);
        TextView keepAwakeNote = Ui.text(activity, "App 在前台期间强制屏幕常亮，退到后台后恢复系统息屏设置。", 11, Ui.MUTED);
        keepAwakeNote.setPadding(Ui.dp(activity, 4), Ui.dp(activity, 8), Ui.dp(activity, 4), 0);
        content.addView(keepAwakeNote);

        addSection(content, "Windows 开机自启");
        autoSwitches.put("app", addSwitchRow(content, "AfterburnerWebMonitor", "开机后自动启动监控服务", false));
        autoSwitches.put("ab", addSwitchRow(content, "MSI Afterburner", "传感器数据来源", false));
        autoSwitches.put("rtss", addSwitchRow(content, "RTSS", "游戏帧率与帧时间来源", false));
        autoSwitches.put("hwinfo", addSwitchRow(content, "HWiNFO", "启动时可能弹出 UAC 提示", false));
        for (Map.Entry<String, Switch> entry : autoSwitches.entrySet()) {
            entry.getValue().setOnCheckedChangeListener((button, checked) -> {
                if (remoteLoaded && !saving && button.isPressed()) saveAutostart();
            });
        }

        addSection(content, "远程程序控制");
        abState = addActionRow(content, "MSI Afterburner", null, "启动", () -> startProgram("ab"));
        rtssState = addActionRow(content, "RTSS", null, "启动", () -> startProgram("rtss"));
        hwState = addActionRow(content, "HWiNFO", null, "启动", () -> startProgram("hwinfo"));
        smState = addActionRow(content, "HWiNFO 共享内存", null, "一键开启", this::setupHwinfo);
        pickState = addActionRow(content, "HWiNFO 自选监控项", null, "选择",
                () -> new SensorPickerDialog(activity, this::load).show());

        TextView note = Ui.text(activity,
                "提示：手机端修改的是电脑端配置。HWiNFO 需要管理员权限；免费版共享内存连续运行约 12 小时可能失效，Windows 端会自动尝试恢复。",
                11, Ui.FAINT);
        note.setPadding(Ui.dp(activity, 4), Ui.dp(activity, 16), Ui.dp(activity, 4), Ui.dp(activity, 4));
        content.addView(note);
    }

    private void load() {
        if (dialog == null || !dialog.isShowing()) return;
        remoteLoaded = false;
        activity.submit(api -> {
            JSONObject settings = api.get("/api/settings");
            JSONObject data = api.get("/api/data");
            settings.put("_data", data);
            return settings;
        }, (settings, error) -> {
            if (dialog == null || !dialog.isShowing()) return;
            if (error != null) {
                activity.toast("读取电脑设置失败：" + MainActivity.friendlyError(error));
                return;
            }
            try {
                JSONObject autostart = settings.optJSONObject("autostart");
                JSONObject inRun = settings.optJSONObject("autostart_in_run");
                JSONObject exists = settings.optJSONObject("paths_exist");
                for (String key : new String[]{"app", "ab", "rtss", "hwinfo"}) {
                    Switch toggle = autoSwitches.get(key);
                    boolean pathExists = exists == null || exists.optBoolean(key, true);
                    toggle.setChecked(autostart != null && autostart.optBoolean(key, false));
                    toggle.setEnabled(pathExists);
                    TextView description = autoDescriptions.get(key);
                    if (!pathExists) description.setText("电脑端未找到程序");
                    else if (inRun != null && inRun.optBoolean(key, false)) {
                        description.setText("✓ 已在 Windows 开机启动项");
                        description.setTextColor(Ui.GREEN);
                    } else {
                        description.setText("未加入 Windows 开机启动项");
                        description.setTextColor(Ui.MUTED);
                    }
                }
                JSONObject data = settings.optJSONObject("_data");
                Models.MonitorData monitor = data == null ? new Models.MonitorData() : Models.MonitorData.from(data);
                abState.setText(monitor.ab.ok
                        ? "运行中 · 共 " + monitor.ab.allCount + " 项，OSD " + monitor.ab.osdCount + " 项"
                        : "未运行");
                rtssState.setText(monitor.rtss.running
                        ? monitor.rtss.fps == null ? "运行中 · 等待游戏"
                        : "运行中 · " + MainActivity.formatNumber(monitor.rtss.fps, 1) + " FPS"
                        : "未运行");
                hwState.setText(monitor.hwinfoOk ? "运行中 · 共享内存 " + monitor.hwStats.all + " 项"
                        : monitor.hwStats.error.isEmpty() ? "未运行或未开启共享内存" : monitor.hwStats.error);
                pickState.setText(!monitor.hwinfoOk ? "HWiNFO 未运行，暂无法选择"
                        : monitor.hwStats.explicitSelection
                        ? "已自定义 · " + monitor.hwStats.custom + " 项（全显示 " + monitor.hwStats.full + " 项）"
                        : "跟随智能默认 · " + monitor.hwStats.auto + " 项");
                JSONObject hwinfo = settings.optJSONObject("hwinfo");
                if (hwinfo == null || !hwinfo.optBoolean("exists", false)) {
                    smState.setText("电脑端未找到 HWiNFO64.exe");
                } else if (hwinfo.optBoolean("sm_enabled", false)) {
                    smState.setText(hwinfo.optBoolean("running", false) ? "已开启 · HWiNFO 正在运行" : "已开启");
                    smState.setTextColor(Ui.GREEN);
                } else {
                    smState.setText("未开启 · 点击右侧自动配置");
                    smState.setTextColor(Ui.YELLOW);
                }
                addressText.setText(activity.api() == null ? "未设置" : activity.api().getBaseUrl());
                remoteLoaded = true;
            } catch (Exception e) {
                activity.toast("设置数据解析失败");
            }
        });
    }

    private void saveAutostart() {
        saving = true;
        activity.submit(api -> {
            JSONObject values = new JSONObject();
            for (Map.Entry<String, Switch> entry : autoSwitches.entrySet()) {
                values.put(entry.getKey(), entry.getValue().isChecked());
            }
            JSONObject body = new JSONObject();
            body.put("autostart", values);
            return api.post("/api/settings", body);
        }, (result, error) -> {
            saving = false;
            if (dialog == null || !dialog.isShowing()) return;
            activity.toast(error == null ? "开机自启设置已保存" : "保存失败：" + MainActivity.friendlyError(error));
            load();
        });
    }

    private void startProgram(String program) {
        TextView state = "ab".equals(program) ? abState : "rtss".equals(program) ? rtssState : hwState;
        state.setText("正在启动…");
        activity.submit(api -> api.post("/api/start/" + program, new JSONObject()), (result, error) -> {
            if (error != null) activity.toast("启动失败：" + MainActivity.friendlyError(error));
            else activity.toast(result != null && result.optBoolean("ok", false) ? "已发送启动命令" : "电脑端未能启动程序");
            activity.refreshSoon();
            if (dialog != null) dialog.getWindow().getDecorView().postDelayed(this::load, 1800);
        });
    }

    private void setupHwinfo() {
        smState.setText("正在写入配置并重启 HWiNFO，请稍候…");
        activity.submit(api -> api.postLong("/api/hwinfo/setup", new JSONObject()), (result, error) -> {
            if (dialog == null || !dialog.isShowing()) return;
            if (error != null) {
                smState.setText("操作失败：" + MainActivity.friendlyError(error));
                activity.toast("HWiNFO 配置失败");
            } else {
                String message = result == null ? "已处理" : result.optString("msg", "已处理");
                smState.setText(message);
                activity.toast(message);
            }
            activity.refreshSoon();
            dialog.getWindow().getDecorView().postDelayed(this::load, 1200);
        });
    }

    private static void addSection(LinearLayout content, String title) {
        TextView view = Ui.text(content.getContext(), title, 12, Ui.MUTED);
        view.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        view.setPadding(Ui.dp(content.getContext(), 2), Ui.dp(content.getContext(), 16),
                0, Ui.dp(content.getContext(), 6));
        content.addView(view);
    }

    private Switch addSwitchRow(LinearLayout content, String title, String description, boolean local) {
        LinearLayout row = Ui.horizontal(content.getContext());
        row.setPadding(Ui.dp(content.getContext(), 2), Ui.dp(content.getContext(), 10),
                0, Ui.dp(content.getContext(), 10));
        LinearLayout labels = Ui.vertical(content.getContext());
        labels.addView(Ui.text(content.getContext(), title, 14, Ui.TEXT));
        TextView detail = Ui.text(content.getContext(), description, 11, Ui.MUTED);
        LinearLayout.LayoutParams detailParams = Ui.params(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        detailParams.setMargins(0, Ui.dp(content.getContext(), 3), Ui.dp(content.getContext(), 10), 0);
        labels.addView(detail, detailParams);
        row.addView(labels, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Switch toggle = new Switch(content.getContext());
        row.addView(toggle);
        content.addView(row);
        addDivider(content);
        if (!local) autoDescriptions.put(autoSwitches.size() == 0 ? "app" : autoSwitches.size() == 1 ? "ab"
                : autoSwitches.size() == 2 ? "rtss" : "hwinfo", detail);
        return toggle;
    }

    private TextView addActionRow(LinearLayout content, String title, TextView existingDetail,
                                  String action, Runnable runnable) {
        LinearLayout row = Ui.horizontal(content.getContext());
        row.setPadding(Ui.dp(content.getContext(), 2), Ui.dp(content.getContext(), 9),
                0, Ui.dp(content.getContext(), 9));
        LinearLayout labels = Ui.vertical(content.getContext());
        labels.addView(Ui.text(content.getContext(), title, 14, Ui.TEXT));
        TextView detail = existingDetail == null ? Ui.text(content.getContext(), "读取中…", 11, Ui.MUTED) : existingDetail;
        LinearLayout.LayoutParams detailParams = Ui.params(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        detailParams.setMargins(0, Ui.dp(content.getContext(), 3), Ui.dp(content.getContext(), 10), 0);
        labels.addView(detail, detailParams);
        row.addView(labels, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button button = Ui.button(content.getContext(), action, false);
        button.setOnClickListener(v -> runnable.run());
        row.addView(button);
        content.addView(row);
        addDivider(content);
        return detail;
    }

    private static void addDivider(LinearLayout content) {
        View divider = new View(content.getContext());
        divider.setBackgroundColor(Color.rgb(31, 36, 50));
        content.addView(divider, Ui.params(ViewGroup.LayoutParams.MATCH_PARENT, 1));
    }
}
