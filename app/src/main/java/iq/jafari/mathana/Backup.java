package iq.jafari.mathana;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Map;

import iq.jafari.mathana.core.Models.Config;
import iq.jafari.mathana.core.Models.Program;

/**
 * نسخة احتياطية كاملة في ملف واحد: الإعدادات والبرامج والمناسبات، وعلامات القراءة والأذكار والمسبحة،
 * والجوامع المتابَعة، وجامع المسؤول (رقمه ورمز استرجاعه) فيعود إليه على الهاتف الجديد تلقائياً.
 * لا تُحفظ فيه رموز الدخول ولا الملفات الصوتية.
 */
final class Backup {
    private Backup() { }

    static final int VERSION = 2;

    /** ملفات الإعدادات المحفوظة كما هي */
    private static final String[] PREFS = {"reader", "quran_bm", "readtrack", "tasbih", "adhkar", "ayat", "faraid", "tawaf", "masha"};
    /** مفاتيح من «state» تُنقل (الباقي حالة تشغيل خاصة بالجهاز) */
    private static final String[] STATE_KEYS = {"role", "scrStop", "tvMode"};
    /** مفاتيح من «mnews» تُنقل: رقم الجامع ورمز استرجاعه والمتابعات والأسماء، لا رموز الدخول */
    private static boolean mnewsKey(String k) {
        return k.equals("my") || k.equals("rk") || k.equals("follow") || k.startsWith("name_");
    }

    static JSONObject export(Context c) throws Exception {
        JSONObject cfg = Store.toJson(Store.get(c));
        cfg.remove("library");
        JSONObject prefs = new JSONObject();
        for (String n : PREFS) prefs.put(n, dump(c.getSharedPreferences(n, Context.MODE_PRIVATE), null));
        JSONObject st = new JSONObject();
        SharedPreferences s = Store.state(c);
        for (String k : STATE_KEYS) if (s.contains(k)) st.put(k, wrap(s.getAll().get(k)));
        prefs.put("state", st);
        prefs.put("mnews", dump(c.getSharedPreferences("mnews", Context.MODE_PRIVATE), "mnews"));
        return new JSONObject().put("app", "jafari-minaret").put("v", VERSION)
                .put("at", System.currentTimeMillis()).put("config", cfg).put("prefs", prefs);
    }

    private static JSONObject dump(SharedPreferences p, String filter) throws Exception {
        JSONObject o = new JSONObject();
        for (Map.Entry<String, ?> e : p.getAll().entrySet()) {
            if ("mnews".equals(filter) && !mnewsKey(e.getKey())) continue;
            o.put(e.getKey(), wrap(e.getValue()));
        }
        return o;
    }

    /** القيمة مع نوعها، لتُعاد كما كانت */
    private static JSONObject wrap(Object v) throws Exception {
        JSONObject w = new JSONObject();
        if (v instanceof Boolean) w.put("b", v);
        else if (v instanceof Integer) w.put("i", v);
        else if (v instanceof Long) w.put("l", v);
        else if (v instanceof Float) w.put("f", ((Float) v).doubleValue());
        else if (v instanceof java.util.Set) w.put("set", new JSONArray((java.util.Set<?>) v));
        else w.put("s", String.valueOf(v));
        return w;
    }

    private static void put(SharedPreferences.Editor ed, String k, JSONObject w) throws Exception {
        if (w.has("b")) ed.putBoolean(k, w.getBoolean("b"));
        else if (w.has("i")) ed.putInt(k, w.getInt("i"));
        else if (w.has("l")) ed.putLong(k, w.getLong("l"));
        else if (w.has("f")) ed.putFloat(k, (float) w.getDouble("f"));
        else if (w.has("set")) {
            java.util.Set<String> set = new java.util.HashSet<>();
            JSONArray a = w.getJSONArray("set");
            for (int i = 0; i < a.length(); i++) set.add(a.getString(i));
            ed.putStringSet(k, set);
        } else ed.putString(k, w.optString("s"));
    }

    /** هل الملف نسخة كاملة (الإصدار ٢) أم الإعدادات وحدها (النسخ القديمة)؟ */
    static boolean isFull(JSONObject j) { return "jafari-minaret".equals(j.optString("app")) && j.has("config"); }

    /** يعيد الإعدادات والتفضيلات. @return رقم الجامع ورمز استرجاعه إن كان في النسخة جامع (لاستعادته بعدها)، وإلا null */
    static String[] restore(Context c, JSONObject j) throws Exception {
        Config cur = Store.get(c);
        Config n = Store.fromJson(isFull(j) ? j.getJSONObject("config") : j);
        // الإبقاء على مراجع الأصوات الموجودة على هذا الهاتف فقط
        for (Program p : n.programs) p.audio.removeIf(id -> cur.audio(id) == null);
        for (int k = 0; k < n.adhanAudio.length; k++) if (cur.audio(n.adhanAudio[k]) == null) n.adhanAudio[k] = null;
        Store.replace(c, n, true);
        if (!isFull(j)) return null;
        JSONObject prefs = j.getJSONObject("prefs");
        java.util.Iterator<String> it = prefs.keys();
        String[] mosque = null;
        while (it.hasNext()) {
            String name = it.next();
            JSONObject vals = prefs.getJSONObject(name);
            boolean mn = name.equals("mnews");
            if (mn && vals.has("my") && vals.has("rk")) {
                String my = vals.getJSONObject("my").optString("s"), rk = vals.getJSONObject("rk").optString("s");
                if (!my.isEmpty() && !rk.isEmpty() && !my.equals(MosqueNews.myCode(c))) mosque = new String[]{my, rk};
            }
            SharedPreferences p = name.equals("state") ? Store.state(c) : c.getSharedPreferences(name, Context.MODE_PRIVATE);
            SharedPreferences.Editor ed = p.edit();
            java.util.Iterator<String> ks = vals.keys();
            while (ks.hasNext()) {
                String k = ks.next();
                if (mn && (k.equals("my") || k.equals("rk"))) continue;   // يُكتبان بعد نجاح استعادة الجامع
                put(ed, k, vals.getJSONObject(k));
            }
            ed.apply();
        }
        return mosque;
    }
}
