package com.wyunki.afterburnermonitor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public final class MainActivity extends Activity {
    private static final String PREFS = "monitor_prefs";
    private static final String KEY_SERVER = "server_url";
    private static final long POLL_INTERVAL_MS = 1000;

    interface ApiCall {
        JSONObject run(MonitorApi api) throws Exception;
    }

    interface ResultCallback {
        void onResult(JSONObject result, Exception error);
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newFixedThreadPool(3);
    private final AtomicBoolean refreshInFlight = new AtomicBoolean(false);
    private final List<Models.FpsPoint> lastHistory = new ArrayList<>();
    private final List<SensorBinding> sensorBindings = new ArrayList<>();

    private SharedPreferences preferences;
    private volatile MonitorApi api;
    private volatile boolean resumed;
    private volatile boolean destroyed;
    private Models.MonitorData lastData;
    private String sensorStructure = "";

    private TextView serverText;
    private TextView statusText;
    private TextView warningText;
    private TextView footerText;
    private TextView fpsAppText;
    private TextView fpsValueText;
    private TextView fpsLowsText;
    private LinearLayout fpsCard;
    private FpsChartView fpsChart;
    private LinearLayout sensorContainer;
    private LinearLayout sourceContainer;
    private ScrollView scrollView;
    private Button abButton;
    private Button hwFullButton;
    private Button hwCustomButton;
    private Button pickButton;

    private final Runnable pollRunnable = new Runnable() {
        @Override
        public void run() {
            refresh();
            if (resumed && !destroyed) handler.postDelayed(this, POLL_INTERVAL_MS);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        preferences = getSharedPreferences(PREFS, MODE_PRIVATE);
        // 监控页面在前台期间始终常亮，不读取系统休眠时间，也不提供关闭开关。
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(buildContentView());
        String savedServer = preferences.getString(KEY_SERVER, "");
        if (!TextUtils.isEmpty(savedServer)) {
            try {
                setServer(savedServer, false);
            } catch (IllegalArgumentException e) {
                preferences.edit().remove(KEY_SERVER).apply();
            }
        } else {
            updateDisconnected("未设置电脑地址", "请先在“设置 → 电脑服务地址”中填写 Windows 端显示的地址。");
        }
        if (api == null) handler.postDelayed(this::showServerDialog, 350);
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        handler.removeCallbacks(pollRunnable);
        handler.post(pollRunnable);
    }

    @Override
    protected void onPause() {
        resumed = false;
        handler.removeCallbacks(pollRunnable);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        handler.removeCallbacksAndMessages(null);
        executor.shutdownNow();
        super.onDestroy();
    }

    private View buildContentView() {
        LinearLayout root = Ui.vertical(this);
        root.setBackgroundColor(Ui.BG);
        int horizontalPadding = Ui.dp(this, 14);
        root.setPadding(horizontalPadding, Ui.dp(this, 12), horizontalPadding, 0);

        LinearLayout header = Ui.horizontal(this);
        LinearLayout titleBox = Ui.vertical(this);
        TextView title = Ui.text(this, "硬件监控", 20, Ui.TEXT);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        serverText = Ui.text(this, "Android 客户端", 10, Ui.FAINT);
        serverText.setSingleLine(true);
        serverText.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        titleBox.addView(title);
        titleBox.addView(serverText);
        header.addView(titleBox, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        statusText = Ui.text(this, "● 连接中", 11, Ui.MUTED);
        statusText.setGravity(Gravity.CENTER);
        header.addView(statusText, Ui.params(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        Button rotateButton = Ui.button(this, "转屏", false);
        rotateButton.setOnClickListener(v -> toggleOrientation());
        LinearLayout.LayoutParams rotateParams = Ui.params(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        rotateParams.setMargins(Ui.dp(this, 8), 0, 0, 0);
        header.addView(rotateButton, rotateParams);

        Button settingsButton = Ui.button(this, "设置", false);
        settingsButton.setOnClickListener(v -> showSettings());
        LinearLayout.LayoutParams settingsParams = Ui.params(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        settingsParams.setMargins(Ui.dp(this, 6), 0, 0, 0);
        header.addView(settingsButton, settingsParams);
        root.addView(header);

        HorizontalScrollView sourceScroll = new HorizontalScrollView(this);
        sourceScroll.setHorizontalScrollBarEnabled(false);
        sourceContainer = Ui.horizontal(this);
        sourceContainer.setVisibility(View.GONE);
        sourceContainer.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        abButton = sourceButton("小飞机", "ab");
        hwFullButton = sourceButton("HWiNFO 全显示", "hwfull");
        hwCustomButton = sourceButton("HWiNFO 自选", "hwcustom");
        pickButton = Ui.button(this, "选项目", false);
        pickButton.setVisibility(View.GONE);
        pickButton.setOnClickListener(v -> showSensorPicker());
        sourceContainer.addView(abButton);
        sourceContainer.addView(hwFullButton);
        sourceContainer.addView(hwCustomButton);
        sourceContainer.addView(pickButton);
        sourceScroll.addView(sourceContainer);
        root.addView(sourceScroll);

        scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setClipToPadding(false);
        LinearLayout content = Ui.vertical(this);
        content.setPadding(0, 0, 0, Ui.dp(this, 18));

        warningText = Ui.text(this, "", 12, Color.rgb(255, 138, 138));
        warningText.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        warningText.setBackground(Ui.rounded(Color.rgb(42, 31, 31), Ui.dp(this, 9),
                Ui.dp(this, 1), Color.rgb(74, 38, 38)));
        warningText.setVisibility(View.GONE);
        content.addView(warningText);

        fpsCard = buildFpsCard();
        LinearLayout.LayoutParams fpsParams = Ui.params(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        fpsParams.setMargins(0, Ui.dp(this, 2), 0, Ui.dp(this, 10));
        content.addView(fpsCard, fpsParams);

        sensorContainer = Ui.vertical(this);
        content.addView(sensorContainer, Ui.params(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        footerText = Ui.text(this, "—", 10, Ui.FAINT);
        footerText.setGravity(Gravity.CENTER);
        footerText.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 4));
        content.addView(footerText);
        scrollView.addView(content);
        root.addView(scrollView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                0, 1));
        return root;
    }

    private Button sourceButton(String label, String source) {
        Button button = Ui.button(this, label, false);
        button.setOnClickListener(v -> switchSource(source));
        LinearLayout.LayoutParams params = Ui.params(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, 0, Ui.dp(this, 6), 0);
        button.setLayoutParams(params);
        return button;
    }

    private LinearLayout buildFpsCard() {
        LinearLayout card = Ui.vertical(this);
        card.setBackground(Ui.cardBackground(this));
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 13), Ui.dp(this, 14), Ui.dp(this, 12));
        fpsAppText = Ui.text(this, "RTSS", 12, Ui.MUTED);
        fpsAppText.setSingleLine(true);
        fpsAppText.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(fpsAppText);

        LinearLayout row = Ui.horizontal(this);
        fpsValueText = Ui.text(this, "-- FPS", 30, Ui.ACCENT);
        fpsValueText.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        row.addView(fpsValueText, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        fpsLowsText = Ui.text(this, "", 11, Ui.MUTED);
        fpsLowsText.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        row.addView(fpsLowsText, Ui.params(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(row);
        fpsChart = new FpsChartView(this);
        LinearLayout.LayoutParams chartParams = Ui.params(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        chartParams.setMargins(0, Ui.dp(this, 8), 0, 0);
        card.addView(fpsChart, chartParams);
        card.setVisibility(View.GONE);
        return card;
    }

    private void refresh() {
        MonitorApi current = api;
        if (!resumed || destroyed || current == null || !refreshInFlight.compareAndSet(false, true)) return;
        executor.execute(() -> {
            Exception failure = null;
            Models.MonitorData data = null;
            List<Models.FpsPoint> history = null;
            try {
                data = Models.MonitorData.from(current.get("/api/data"));
                try {
                    history = Models.parseFpsHistory(current.get("/api/fps_history"));
                } catch (Exception ignored) {
                    // 老版本没有历史接口时，保留主监控页面可用。
                }
            } catch (Exception e) {
                failure = e;
            }
            Models.MonitorData resultData = data;
            List<Models.FpsPoint> resultHistory = history;
            Exception resultFailure = failure;
            runOnUiThread(() -> {
                refreshInFlight.set(false);
                if (destroyed) return;
                if (resultFailure != null) {
                    updateDisconnected("● 断开", friendlyError(resultFailure));
                } else if (resultData != null) {
                    lastData = resultData;
                    if (resultHistory != null) {
                        lastHistory.clear();
                        lastHistory.addAll(resultHistory);
                    }
                    render(resultData);
                }
            });
        });
    }

    void submit(ApiCall call, ResultCallback callback) {
        MonitorApi current = api;
        executor.execute(() -> {
            JSONObject result = null;
            Exception error = null;
            try {
                if (current == null) throw new IllegalStateException("请先设置电脑服务地址");
                result = call.run(current);
            } catch (Exception e) {
                error = e;
            }
            JSONObject finalResult = result;
            Exception finalError = error;
            runOnUiThread(() -> {
                if (!destroyed && callback != null) callback.onResult(finalResult, finalError);
            });
        });
    }

    private void render(Models.MonitorData data) {
        boolean hasFps = data.rtss.fps != null;
        boolean hasData = data.sensors.ok || hasFps;
        statusText.setText(hasFps
                ? "● 实时 · " + formatNumber(data.rtss.fps, 0) + " FPS"
                : data.sensors.ok ? "● 实时" : "● 无数据");
        statusText.setTextColor(hasData ? Ui.GREEN : Ui.RED);
        serverText.setText(api == null ? "未设置电脑地址" : api.getBaseUrl());

        updateSourceButtons(data);
        renderWarnings(data);
        renderFps(data.rtss);
        renderSensors(data);

        String time = data.timestamp > 0
                ? new SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                        .format(new Date((long) (data.timestamp * 1000)))
                : "--:--:--";
        footerText.setText("更新 " + time + " · " + data.activeName()
                + (data.sensors.items.isEmpty() ? "" : " · " + data.sensors.items.size() + " 项"));
    }

    private void updateSourceButtons(Models.MonitorData data) {
        sourceContainer.setVisibility(data.abOk || data.hwinfoOk ? View.VISIBLE : View.GONE);
        Ui.setSelectableButton(abButton, this, "ab".equals(data.source), data.abOk);
        Ui.setSelectableButton(hwFullButton, this, "hwfull".equals(data.source), data.hwinfoOk);
        Ui.setSelectableButton(hwCustomButton, this, "hwcustom".equals(data.source), data.hwinfoOk);
        pickButton.setVisibility("hwcustom".equals(data.source) ? View.VISIBLE : View.GONE);
    }

    private void renderWarnings(Models.MonitorData data) {
        StringBuilder warning = new StringBuilder();
        if (!data.sensors.ok) {
            if ("ab".equals(data.active)) {
                warning.append("Afterburner 未运行，没有传感器数据。可在设置中远程启动。\n");
            } else {
                warning.append("HWiNFO 未就绪。请确认已以管理员身份运行，并开启 Shared Memory Support。\n");
            }
        }
        if (!data.active.equals(data.source)) {
            warning.append("所选「").append(Models.MonitorData.sourceName(data.source))
                    .append("」不可用，已自动切换到 ").append(data.activeName()).append("。\n");
        }
        if (data.sensors.ok && data.sensors.items.isEmpty()) {
            if ("ab".equals(data.active)) {
                warning.append("Afterburner 已运行，但没有勾选 OSD 项。请打开“设置 → 监控”，勾选“在 OSD 上显示”。");
            } else if ("hwcustom".equals(data.active)) {
                warning.append("当前没有勾选 HWiNFO 监控项，请点上方“选项目”。");
            } else {
                warning.append("HWiNFO 已连接，但没有可显示的读数。");
            }
        }
        setWarning(warning.toString().trim());
    }

    private void renderFps(Models.RtssData rtss) {
        if (!rtss.running && rtss.fps == null) {
            fpsCard.setVisibility(View.GONE);
            return;
        }
        fpsCard.setVisibility(View.VISIBLE);
        fpsAppText.setText(!TextUtils.isEmpty(rtss.app) ? rtss.app
                : rtss.running ? "RTSS 已就绪 · 等待游戏" : "Afterburner 帧率");
        fpsValueText.setText(rtss.fps == null ? "-- FPS" : formatNumber(rtss.fps, 1) + " FPS");
        fpsValueText.setTextColor(rtss.fps == null ? Ui.FAINT : Ui.ACCENT);
        if (rtss.fps == null) {
            fpsLowsText.setText("");
        } else {
            StringBuilder lows = new StringBuilder();
            appendLow(lows, "平均", rtss.fpsAvg, 1, "");
            appendLow(lows, "1% Low", rtss.fps1Low, 1, "");
            appendLow(lows, "0.1% Low", rtss.fps01Low, 1, "");
            appendLow(lows, "帧时间", rtss.frameTime, 2, " ms");
            fpsLowsText.setText(lows.toString().trim());
        }
        fpsChart.setPoints(lastHistory);
    }

    private static void appendLow(StringBuilder target, String label, Double value, int decimals, String unit) {
        if (value == null) return;
        if (target.length() > 0) target.append("   ");
        target.append(label).append(' ').append(formatNumber(value, decimals)).append(unit);
    }

    private void renderSensors(Models.MonitorData data) {
        List<Models.SensorItem> visible = new ArrayList<>();
        for (Models.SensorItem item : data.sensors.items) {
            if (data.rtss.fps != null && "fps".equals(item.group)) continue;
            visible.add(item);
        }
        StringBuilder structure = new StringBuilder(data.active);
        for (Models.SensorItem item : visible) structure.append('\u0002').append(item.structureKey());
        String newStructure = structure.toString();
        if (!newStructure.equals(sensorStructure)) {
            sensorStructure = newStructure;
            rebuildSensors(visible);
        } else {
            for (int i = 0; i < sensorBindings.size() && i < visible.size(); i++) {
                updateSensorValue(sensorBindings.get(i), visible.get(i));
            }
        }
    }

    private void rebuildSensors(List<Models.SensorItem> items) {
        int oldScroll = scrollView.getScrollY();
        sensorContainer.removeAllViews();
        sensorBindings.clear();
        Map<String, List<Models.SensorItem>> groups = new LinkedHashMap<>();
        for (String group : new String[]{"gpu", "cpu", "ram", "storage", "board", "fps", "other"}) {
            groups.put(group, new ArrayList<>());
        }
        for (Models.SensorItem item : items) {
            if (!groups.containsKey(item.group)) groups.put(item.group, new ArrayList<>());
            groups.get(item.group).add(item);
        }
        for (Map.Entry<String, List<Models.SensorItem>> entry : groups.entrySet()) {
            List<Models.SensorItem> groupItems = entry.getValue();
            if (groupItems.isEmpty()) continue;
            TextView groupTitle = Ui.text(this, groupName(entry.getKey()), 12, Ui.MUTED);
            groupTitle.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            groupTitle.setLetterSpacing(0.12f);
            groupTitle.setPadding(Ui.dp(this, 2), Ui.dp(this, 10), 0, Ui.dp(this, 7));
            sensorContainer.addView(groupTitle);
            for (int i = 0; i < groupItems.size(); i += 2) {
                LinearLayout row = Ui.horizontal(this);
                row.setBaselineAligned(false);
                addSensorCard(row, groupItems.get(i), true);
                if (i + 1 < groupItems.size()) {
                    addSensorCard(row, groupItems.get(i + 1), false);
                } else {
                    Space space = new Space(this);
                    row.addView(space, new LinearLayout.LayoutParams(0, 1, 1));
                }
                LinearLayout.LayoutParams rowParams = Ui.params(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                rowParams.setMargins(0, 0, 0, Ui.dp(this, 10));
                sensorContainer.addView(row, rowParams);
            }
        }
        scrollView.post(() -> scrollView.scrollTo(0, oldScroll));
    }

    private void addSensorCard(LinearLayout row, Models.SensorItem item, boolean first) {
        LinearLayout card = Ui.vertical(this);
        card.setBackground(Ui.cardBackground(this));
        card.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 11));
        TextView label = Ui.text(this, TextUtils.isEmpty(item.label) ? item.name : item.label, 11, Ui.MUTED);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(label);
        TextView value = Ui.text(this, "--", 23, Ui.TEXT);
        value.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        value.setSingleLine(true);
        value.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams valueParams = Ui.params(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        valueParams.setMargins(0, Ui.dp(this, 6), 0, 0);
        card.addView(value, valueParams);
        LevelBarView bar = new LevelBarView(this);
        LinearLayout.LayoutParams barParams = Ui.params(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        barParams.setMargins(0, Ui.dp(this, 9), 0, 0);
        card.addView(bar, barParams);
        SensorBinding binding = new SensorBinding(value, bar);
        sensorBindings.add(binding);
        updateSensorValue(binding, item);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        if (first) cardParams.setMargins(0, 0, Ui.dp(this, 5), 0);
        else cardParams.setMargins(Ui.dp(this, 5), 0, 0, 0);
        row.addView(card, cardParams);
    }

    private static final class SensorBinding {
        final TextView value;
        final LevelBarView bar;
        String lastText = "";
        int lastColor = 0;
        float lastPercent = -1;
        int lastBarVisibility = -1;

        SensorBinding(TextView value, LevelBarView bar) {
            this.value = value;
            this.bar = bar;
        }
    }

    private void updateSensorValue(SensorBinding binding, Models.SensorItem item) {
        String number = item.value == null ? "--" : smartNumber(item.value);
        String unit = item.unit == null ? "" : item.unit.trim();
        String fullText = number + (unit.isEmpty() ? "" : " " + unit);
        int color = Ui.TEXT;
        if (item.value != null && ("°C".equals(unit) || "℃".equals(unit) || "C".equals(unit))) {
            color = item.value < 60 ? Ui.BLUE : item.value < 80 ? Ui.YELLOW : Color.rgb(255, 92, 92);
        }
        if (!fullText.equals(binding.lastText)) {
            SpannableString display = new SpannableString(fullText);
            if (!unit.isEmpty()) {
                int start = number.length() + 1;
                display.setSpan(new RelativeSizeSpan(0.52f), start, fullText.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                display.setSpan(new ForegroundColorSpan(Ui.MUTED), start, fullText.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            binding.value.setText(display);
            binding.lastText = fullText;
        }
        if (color != binding.lastColor) {
            binding.value.setTextColor(color);
            binding.lastColor = color;
        }
        boolean percent = "%".equals(unit) && item.value != null;
        int visibility = percent ? View.VISIBLE : View.GONE;
        if (visibility != binding.lastBarVisibility) {
            binding.bar.setVisibility(visibility);
            binding.lastBarVisibility = visibility;
        }
        if (percent) {
            float value = item.value.floatValue();
            if (Math.abs(value - binding.lastPercent) > 0.001f) {
                binding.bar.setPercent(value);
                binding.lastPercent = value;
            }
        }
    }

    private void switchSource(String source) {
        if (lastData == null) return;
        if ("ab".equals(source) && !lastData.abOk) {
            toast("Afterburner 未运行");
            return;
        }
        if (!"ab".equals(source) && !lastData.hwinfoOk) {
            toast("HWiNFO 未就绪");
            return;
        }
        if (source.equals(lastData.source)) return;
        submit(api -> {
            try {
                return api.post("/api/source", Models.json("source", source));
            } catch (org.json.JSONException e) {
                throw new IllegalStateException(e);
            }
        }, (result, error) -> {
            if (error != null) toast("切换失败：" + friendlyError(error));
            else {
                toast("已切换到 " + Models.MonitorData.sourceName(source));
                refresh();
            }
        });
    }

    private void updateDisconnected(String status, String message) {
        statusText.setText(status);
        statusText.setTextColor(Ui.RED);
        footerText.setText(message);
        setWarning(message + "\n请确认手机与电脑在同一局域网，Windows 防火墙已放行 8777 端口。 ");
        serverText.setText(api == null ? "未设置电脑地址" : api.getBaseUrl());
    }

    private void setWarning(String message) {
        warningText.setText(message);
        warningText.setVisibility(TextUtils.isEmpty(message) ? View.GONE : View.VISIBLE);
        if (!TextUtils.isEmpty(message)) {
            LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) warningText.getLayoutParams();
            params.setMargins(0, 0, 0, Ui.dp(this, 10));
            warningText.setLayoutParams(params);
        }
    }

    void showServerDialog() {
        LinearLayout box = Ui.vertical(this);
        int padding = Ui.dp(this, 20);
        box.setPadding(padding, 0, padding, 0);
        TextView hint = Ui.text(this,
                "填写 Windows 端启动后显示的地址，例如 192.168.1.2:8777。\n电脑端 AfterburnerWebMonitor 必须保持运行。",
                12, Ui.MUTED);
        box.addView(hint);
        EditText input = new EditText(this);
        input.setTextColor(Ui.TEXT);
        input.setHintTextColor(Ui.FAINT);
        input.setHint("http://192.168.1.2:8777");
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        String current = preferences.getString(KEY_SERVER, "");
        input.setText(current);
        input.setSelection(input.length());
        box.addView(input, Ui.params(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("电脑服务地址")
                .setView(box)
                .setPositiveButton("保存并连接", null)
                .setNegativeButton(api == null ? "稍后设置" : "取消", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    try {
                        setServer(input.getText().toString(), true);
                        dialog.dismiss();
                        refresh();
                    } catch (IllegalArgumentException e) {
                        input.setError(e.getMessage());
                    }
                }));
        dialog.show();
    }

    private void setServer(String raw, boolean save) {
        String normalized = MonitorApi.normalizeBaseUrl(raw);
        api = new MonitorApi(normalized);
        if (save) preferences.edit().putString(KEY_SERVER, normalized).apply();
        serverText.setText(normalized);
        lastData = null;
        sensorStructure = "";
        lastHistory.clear();
        statusText.setText("● 连接中");
        statusText.setTextColor(Ui.MUTED);
        footerText.setText("正在连接 " + normalized);
        warningText.setVisibility(View.GONE);
    }

    MonitorApi api() {
        return api;
    }

    SharedPreferences preferences() {
        return preferences;
    }

    void refreshSoon() {
        handler.postDelayed(this::refresh, 500);
    }

    void showSettings() {
        new SettingsDialog(this).show();
    }

    void showSensorPicker() {
        new SensorPickerDialog(this).show();
    }

    private void toggleOrientation() {
        boolean landscape = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        setRequestedOrientation(landscape ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                : ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
    }

    static String friendlyError(Exception error) {
        Throwable cause = error;
        while (cause.getCause() != null) cause = cause.getCause();
        String message = cause.getMessage();
        if (cause instanceof java.net.SocketTimeoutException) return "连接电脑超时";
        if (cause instanceof java.net.ConnectException) return "无法连接电脑服务";
        if (cause instanceof java.net.UnknownHostException) return "找不到电脑地址";
        return TextUtils.isEmpty(message) ? cause.getClass().getSimpleName() : message;
    }

    static String smartNumber(double value) {
        double abs = Math.abs(value);
        int decimals = abs < 1000 && Math.abs(value - Math.rint(value)) > 0.0001 ? 1 : 0;
        return formatNumber(value, decimals);
    }

    static String formatNumber(double value, int decimals) {
        return String.format(Locale.US, "%." + decimals + "f", value);
    }

    static String groupName(String group) {
        switch (group) {
            case "gpu": return "GPU";
            case "cpu": return "CPU";
            case "ram": return "内存";
            case "storage": return "硬盘";
            case "board": return "主板";
            case "fps": return "帧率";
            case "other": return "其他";
            default: return group;
        }
    }

    void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
