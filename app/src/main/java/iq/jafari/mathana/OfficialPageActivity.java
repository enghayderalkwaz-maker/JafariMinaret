package iq.jafari.mathana;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.ProgressBar;

/**
 * عرض صفحات الموقع الرسمي لمكتب سماحة السيد السيستاني (دام ظله) داخل التطبيق.
 * يُظهر محتوى الصفحة فقط (#main-rtl) بخط أكبر، ويبقى داخل sistani.org؛ الروابط الخارجية تُفتح في المتصفح.
 * نموذج إرسال الاستفتاء يُعرض كاملاً كما هو ليعمل.
 */
public class OfficialPageActivity extends Activity {
    static final String HOST = "sistani.org";

    static void open(Context c, String url, String title) {
        c.startActivity(new Intent(c, OfficialPageActivity.class).putExtra("url", url).putExtra("title", title));
    }

    private WebView web;

    /** يخفي ما حول محتوى الصفحة ويكبّر الخط، دون حذف أي عنصر (حتى تعمل النماذج) */
    private static final String FOCUS_JS = "(function(){var m=document.getElementById('main-rtl');if(!m)return;"
            + "var n=m;while(n&&n!==document.body){var p=n.parentNode;if(!p)break;for(var i=0;i<p.children.length;i++){var s=p.children[i];"
            + "if(s!==n&&s.tagName!=='SCRIPT'&&s.tagName!=='STYLE')s.style.display='none';}n=p;}"
            + "var st=document.createElement('style');st.textContent='body{margin:0!important;padding:0 10px!important;background:#fff!important;min-width:0!important;width:auto!important}"
            + "#main-rtl{width:auto!important;float:none!important;margin:0!important;font-size:1.2em!important;line-height:1.9!important}"
            + "#main-rtl *{max-width:100%!important;box-sizing:border-box}"
            + ".highlight{background:#FFF1B8;color:#C0392B}';document.head.appendChild(st);"
            + "if(location.hash){var a=document.getElementsByName(location.hash.substr(1))[0];if(a)a.scrollIntoView();}})();";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.theme(this);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        String title = getIntent().getStringExtra("title");
        LinearLayout root = Ui.vbox(this);
        root.setBackgroundColor(Ui.BG);
        LinearLayout top = Ui.header(this, title == null || title.isEmpty() ? "الموقع الرسمي للمكتب" : title, true);
        root.addView(top);
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(true);
        root.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 4)));
        web = new WebView(this);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true); // الموقع يعتمد عليها في البحث والنموذج
        ws.setDomStorageEnabled(true);
        ws.setTextZoom((int) (100 * Ui.scale));
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                String h = u.getHost() == null ? "" : u.getHost();
                if (("https".equals(u.getScheme()) || "http".equals(u.getScheme())) && (h.equals(HOST) || h.endsWith("." + HOST))) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) { }
                return true;
            }
            @Override public void onPageStarted(WebView v, String url, Bitmap f) { bar.setVisibility(View.VISIBLE); }
            @Override public void onPageFinished(WebView v, String url) {
                bar.setVisibility(View.GONE);
                if (!url.contains("/send-question/")) v.evaluateJavascript(FOCUS_JS, null);
            }
        });
        root.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        LinearLayout foot = Ui.hbox(this);
        foot.addView(Ui.button(this, "فتح في المتصفح", v -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(web.getUrl()))); } catch (Exception ignored) { }
        }), Ui.weight(1));
        root.addView(foot);
        setContentView(root);
        Ui.fitSystemBars(root, top, foot);
        String url = getIntent().getStringExtra("url");
        if (url != null && url.startsWith("https://www." + HOST)) web.loadUrl(url);
        else finish();
    }

    @Override public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        if (web != null) { web.destroy(); web = null; }
        super.onDestroy();
    }
}
