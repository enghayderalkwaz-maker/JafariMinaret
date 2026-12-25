package iq.jafari.mathana;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import iq.jafari.mathana.core.Hijri;

/** ذكرى الأحباب: تذكير بالفاتحة في ذكرى الوفاة (بالتاريخ الهجري) وليلة كل جمعة */
public class AhibbaActivity extends BaseScreen {

    static final class Person {
        String name = "", relation = "";
        int hm = 0, hd = 0, hy = 0; // تاريخ الوفاة الهجري (0 = غير محدد)
    }

    static List<Person> all(Context c) {
        List<Person> l = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(Store.state(c).getString("ahibba", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Person p = new Person();
                p.name = o.optString("n"); p.relation = o.optString("r");
                p.hm = o.optInt("m"); p.hd = o.optInt("d"); p.hy = o.optInt("y");
                l.add(p);
            }
        } catch (Exception ignored) { }
        return l;
    }

    static void saveAll(Context c, List<Person> l) {
        try {
            JSONArray a = new JSONArray();
            for (Person p : l) {
                JSONObject o = new JSONObject();
                o.put("n", p.name); o.put("r", p.relation); o.put("m", p.hm); o.put("d", p.hd); o.put("y", p.hy);
                a.put(o);
            }
            Store.state(c).edit().putString("ahibba", a.toString()).apply();
        } catch (Exception ignored) { }
    }

    static String label(Person p) { return (p.relation.isEmpty() ? "" : p.relation + " — ") + p.name; }

    /** الأيام المتبقية على الذكرى السنوية القادمة (حسب التقويم الهجري للتطبيق)، أو -1 */
    static int daysToAnniversary(Context c, Person p) {
        if (p.hm == 0 || p.hd == 0) return -1;
        Hijri h = Store.planner(c).hijri();
        LocalDate d = LocalDate.now();
        for (int i = 0; i < 360; i++, d = d.plusDays(1)) {
            Hijri.HDate x = h.of(d);
            if (x.m == p.hm && h.dayMatches(p.hd, x)) return i;
        }
        return -1;
    }

    @Override String screenTitle() { return "ذكرى الأحباب"; }

    @Override void render() {
        List<Person> l = all(this);
        LinearLayout top = Ui.card(this);
        android.graphics.drawable.GradientDrawable tg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[]{Color.parseColor("#2B2F5C"), Color.parseColor("#0F5132")});
        tg.setCornerRadius(Ui.dp(this, 16));
        top.setBackground(tg);
        TextView a = Ui.text(this, "ليلة الجمعة", 13, false, Color.parseColor("#F3DC9A"));
        TextView b = Ui.text(this, "أهدِ أحبابك سورة الفاتحة وسورة يس", 19, true, Color.parseColor("#FFFFFF"));
        top.addView(a); top.addView(b);
        LinearLayout r = Ui.hbox(this);
        r.addView(Ui.primary(this, "سورة الفاتحة", v -> startActivity(new Intent(this, ReaderActivity.class).putExtra("surah", 1))), Ui.weight(1));
        r.addView(Ui.button(this, "سورة يس", v -> startActivity(new Intent(this, ReaderActivity.class).putExtra("surah", 36))), Ui.weight(1));
        top.addView(r);
        box.addView(top);

        box.addView(Ui.primary(this, "＋ إضافة عزيز", v -> edit(l, -1)));
        if (l.isEmpty()) box.addView(Ui.text(this, "أضف أحبابك الراحلين، وسيذكّرك التطبيق بقراءة الفاتحة لهم ليلة كل جمعة وفي ذكرى وفاتهم.", 14, false, Ui.MUTED));
        for (int i = 0; i < l.size(); i++) {
            final int k = i;
            Person p = l.get(i);
            LinearLayout c = Ui.card(this);
            c.addView(Ui.text(this, label(p), 17, true, Ui.GREEN));
            int dd = daysToAnniversary(this, p);
            String sub = p.hm == 0 ? "لم يُحدَّد تاريخ الوفاة"
                    : "توفي " + p.hd + " " + Hijri.fullName(p.hm) + (p.hy > 0 ? " " + p.hy + " هـ" : "")
                    + (dd == 0 ? " · الذكرى اليوم" : dd > 0 ? " · الذكرى بعد " + dd + " يوماً" : "");
            c.addView(Ui.text(this, sub, 13, false, Ui.MUTED));
            LinearLayout rr = Ui.hbox(this);
            rr.addView(Ui.button(this, "الفاتحة", v -> startActivity(new Intent(this, ReaderActivity.class).putExtra("surah", 1))), Ui.weight(1));
            rr.addView(Ui.button(this, "تعديل", v -> edit(l, k)), Ui.weight(1));
            rr.addView(Ui.button(this, "حذف", v -> Ui.confirm(this, "حذف " + p.name + " من القائمة؟", () -> { l.remove(k); saveAll(this, l); refresh(); })), Ui.weight(1));
            c.addView(rr);
            box.addView(c);
        }
        LinearLayout n = noteCard();
        n.addView(Ui.text(this, "التذكير: ليلة كل جمعة بعد المغرب، وصباح يوم الذكرى السنوية. يمكن إيقافه من الإعدادات ← الإشعارات.", 13, false, Color.parseColor("#5C4410")));
        n.addView(Ui.button(this, "قسم الصلاة والنوافل", v -> startActivity(new Intent(this, SectionActivity.class).putExtra("cat", "salat").putExtra("title", "الصلاة والنوافل"))));
        box.addView(n);
    }

    private void edit(List<Person> l, int idx) {
        Person p = idx >= 0 ? l.get(idx) : new Person();
        Ui.input(this, "الاسم", p.name, false, name -> {
            if (name.isEmpty()) return;
            p.name = name;
            Ui.input(this, "الصلة (الوالد، الوالدة، الجدّ…) — اختياري", p.relation, false, rel -> {
                p.relation = rel;
                String[] months = new String[13];
                months[0] = "بلا تاريخ";
                System.arraycopy(Hijri.MONTHS, 0, months, 1, 12);
                Ui.choose(this, "شهر الوفاة (هجري)", months, p.hm, m -> {
                    p.hm = m;
                    if (m == 0) { p.hd = 0; finishEdit(l, idx, p); return; }
                    Ui.input(this, "يوم الوفاة من " + Hijri.MONTHS[m - 1] + " (1–30)", p.hd > 0 ? String.valueOf(p.hd) : "", true, d -> {
                        try { p.hd = Math.max(1, Math.min(30, Integer.parseInt(d.trim()))); } catch (Exception e) { p.hd = 1; }
                        Ui.input(this, "سنة الوفاة الهجرية (اختياري)", p.hy > 0 ? String.valueOf(p.hy) : "", true, y -> {
                            try { p.hy = Integer.parseInt(y.trim()); } catch (Exception e) { p.hy = 0; }
                            finishEdit(l, idx, p);
                        });
                    });
                });
            });
        });
    }

    private void finishEdit(List<Person> l, int idx, Person p) {
        if (idx < 0) l.add(p);
        saveAll(this, l);
        Notify.scheduleAll(this);
        refresh();
    }
}
