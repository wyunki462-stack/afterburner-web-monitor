package com.wyunki.afterburnermonitor;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

final class Models {
    private Models() {}

    static final class SensorItem {
        long id;
        String name = "";
        String label = "";
        String source = "";
        String group = "other";
        Double value;
        String unit = "";

        static SensorItem from(JSONObject object) {
            SensorItem item = new SensorItem();
            item.id = object.optLong("id", 0);
            item.name = object.optString("name", "");
            item.label = object.optString("label", item.name);
            item.source = object.optString("source", "");
            item.group = object.optString("group", "other");
            item.unit = object.optString("unit", "");
            if (object.has("value") && !object.isNull("value")) {
                double value = object.optDouble("value", Double.NaN);
                if (Double.isFinite(value)) item.value = value;
            }
            return item;
        }

        String structureKey() {
            return group + "\u0001" + id + "\u0001" + name + "\u0001" + label
                    + "\u0001" + source + "\u0001" + unit;
        }
    }

    static final class SensorBlock {
        boolean ok;
        int allCount;
        int osdCount;
        String error = "";
        final List<SensorItem> items = new ArrayList<>();

        static SensorBlock from(JSONObject object) {
            SensorBlock block = new SensorBlock();
            if (object == null) return block;
            block.ok = object.optBoolean("ok", false);
            block.allCount = object.optInt("all_count", 0);
            block.osdCount = object.optInt("osd_count", 0);
            block.error = object.optString("error", "");
            JSONArray array = object.optJSONArray("items");
            if (array != null) {
                for (int i = 0; i < array.length(); i++) {
                    JSONObject item = array.optJSONObject(i);
                    if (item != null) block.items.add(SensorItem.from(item));
                }
            }
            return block;
        }
    }

    static final class RtssData {
        boolean running;
        String app = "";
        Double fps;
        Double frameTime;
        Double fpsAvg;
        Double fps1Low;
        Double fps01Low;
        String error = "";

        static RtssData from(JSONObject object) {
            RtssData data = new RtssData();
            if (object == null) return data;
            data.running = object.optBoolean("running", false);
            data.app = object.optString("app", "");
            data.fps = nullableDouble(object, "fps");
            data.frameTime = nullableDouble(object, "frametime");
            data.fpsAvg = nullableDouble(object, "fps_avg");
            data.fps1Low = nullableDouble(object, "fps_1pct_low");
            data.fps01Low = nullableDouble(object, "fps_01pct_low");
            data.error = object.optString("error", "");
            return data;
        }
    }

    static final class HwStats {
        int all;
        int auto;
        int full;
        int custom;
        boolean explicitSelection;
        String error = "";

        static HwStats from(JSONObject object) {
            HwStats stats = new HwStats();
            if (object == null) return stats;
            stats.all = object.optInt("all", 0);
            stats.auto = object.optInt("auto", 0);
            stats.full = object.optInt("full", 0);
            stats.custom = object.optInt("custom", 0);
            stats.explicitSelection = object.optBoolean("explicit", false);
            stats.error = object.optString("error", "");
            return stats;
        }
    }

    static final class MonitorData {
        double timestamp;
        String source = "ab";
        String active = "ab";
        boolean abOk;
        boolean hwinfoOk;
        SensorBlock ab = new SensorBlock();
        SensorBlock sensors = new SensorBlock();
        RtssData rtss = new RtssData();
        HwStats hwStats = new HwStats();

        static MonitorData from(JSONObject object) {
            MonitorData data = new MonitorData();
            data.timestamp = object.optDouble("ts", 0);
            data.source = object.optString("source", "ab");
            data.active = object.optString("active", data.source);
            data.abOk = object.optBoolean("ab_ok", false);
            data.hwinfoOk = object.optBoolean("hwinfo_ok", false);
            data.ab = SensorBlock.from(object.optJSONObject("ab"));
            data.sensors = SensorBlock.from(object.optJSONObject("sensors"));
            data.rtss = RtssData.from(object.optJSONObject("rtss"));
            data.hwStats = HwStats.from(object.optJSONObject("hw_stats"));
            return data;
        }

        String activeName() {
            return sourceName(active);
        }

        static String sourceName(String source) {
            if ("hwfull".equals(source)) return "HWiNFO 全显示";
            if ("hwcustom".equals(source)) return "HWiNFO 自选";
            return "MSI Afterburner";
        }
    }

    static final class FpsPoint {
        final double secondsAgo;
        final Double fps;

        FpsPoint(double secondsAgo, Double fps) {
            this.secondsAgo = secondsAgo;
            this.fps = fps;
        }
    }

    static List<FpsPoint> parseFpsHistory(JSONObject object) {
        List<FpsPoint> points = new ArrayList<>();
        JSONArray array = object.optJSONArray("points");
        if (array == null) return points;
        for (int i = 0; i < array.length(); i++) {
            JSONObject point = array.optJSONObject(i);
            if (point != null) {
                points.add(new FpsPoint(point.optDouble("t", 0), nullableDouble(point, "fps")));
            }
        }
        return points;
    }

    static Double nullableDouble(JSONObject object, String key) {
        if (object == null || !object.has(key) || object.isNull(key)) return null;
        double value = object.optDouble(key, Double.NaN);
        return Double.isFinite(value) ? value : null;
    }

    static JSONObject json(String key, Object value) throws JSONException {
        JSONObject object = new JSONObject();
        object.put(key, value);
        return object;
    }
}
