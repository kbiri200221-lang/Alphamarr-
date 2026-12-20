package com.alphamarr.tvhome;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Base64;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// Écran d'accueil TV : l'interface est dans assets/index.html,
// cette activité lui donne accès aux applications installées.
public class MainActivity extends Activity {

    private WebView web;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        web = new WebView(this);
        web.setBackgroundColor(0xFF0B1F3F);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setMediaPlaybackRequiresUserGesture(false);

        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient());
        web.addJavascriptInterface(new Bridge(), "Android");
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        web.loadUrl("file:///android_asset/index.html");

        setContentView(web);
        web.requestFocus();
        hideBars();
    }

    private void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideBars();
        if (web != null) web.evaluateJavascript("window.refreshApps && window.refreshApps()", null);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // Touche Maison pendant qu'on est déjà sur l'accueil : fermer les sous-écrans
        if (web != null) web.evaluateJavascript("window.onBack && window.onBack()", null);
    }

    @Override
    public void onBackPressed() {
        // Un écran d'accueil ne se ferme pas : Retour ferme seulement les sous-écrans
        if (web != null) web.evaluateJavascript("window.onBack && window.onBack()", null);
    }

    private static Bitmap toBitmap(Drawable d, int maxW, int maxH) {
        if (d == null) return null;
        int w = d.getIntrinsicWidth() > 0 ? d.getIntrinsicWidth() : maxW;
        int h = d.getIntrinsicHeight() > 0 ? d.getIntrinsicHeight() : maxH;
        float scale = Math.min(1f, Math.min((float) maxW / w, (float) maxH / h));
        w = Math.max(1, Math.round(w * scale));
        h = Math.max(1, Math.round(h * scale));
        if (d instanceof BitmapDrawable && ((BitmapDrawable) d).getBitmap() != null) {
            return Bitmap.createScaledBitmap(((BitmapDrawable) d).getBitmap(), w, h, true);
        }
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        d.setBounds(0, 0, w, h);
        d.draw(c);
        return b;
    }

    @SuppressWarnings("deprecation")
    private static boolean isGame(android.content.pm.ApplicationInfo ai) {
        if (ai == null) return false;
        if (android.os.Build.VERSION.SDK_INT >= 26 && ai.category == android.content.pm.ApplicationInfo.CATEGORY_GAME) return true;
        return (ai.flags & android.content.pm.ApplicationInfo.FLAG_IS_GAME) != 0;
    }

    private class Bridge {

        @JavascriptInterface
        public String getApps() {
            PackageManager pm = getPackageManager();
            JSONArray out = new JSONArray();
            Set<String> seen = new HashSet<>();
            seen.add(getPackageName());
            String[] cats = {Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER};
            for (String cat : cats) {
                Intent i = new Intent(Intent.ACTION_MAIN).addCategory(cat);
                List<ResolveInfo> list = pm.queryIntentActivities(i, 0);
                for (ResolveInfo r : list) {
                    String pkg = r.activityInfo.packageName;
                    if (!seen.add(pkg)) continue;
                    try {
                        JSONObject o = new JSONObject();
                        o.put("pkg", pkg);
                        o.put("label", String.valueOf(r.loadLabel(pm)));
                        o.put("game", isGame(r.activityInfo.applicationInfo));
                        out.put(o);
                    } catch (Exception ignored) { }
                }
            }
            return out.toString();
        }

        @JavascriptInterface
        public String getIcon(String pkg) {
            try {
                PackageManager pm = getPackageManager();
                boolean banner = true;
                Drawable d = null;
                Intent tv = pm.getLeanbackLaunchIntentForPackage(pkg);
                if (tv != null) d = pm.getActivityBanner(tv);
                if (d == null) d = pm.getApplicationBanner(pkg);
                if (d == null) { banner = false; d = pm.getApplicationIcon(pkg); }
                Bitmap b = banner ? toBitmap(d, 320, 180) : toBitmap(d, 192, 192);
                if (b == null) return "null";
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                b.compress(Bitmap.CompressFormat.PNG, 100, bos);
                JSONObject o = new JSONObject();
                o.put("banner", banner);
                o.put("data", "data:image/png;base64," + Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP));
                return o.toString();
            } catch (Exception e) {
                return "null";
            }
        }

        @JavascriptInterface
        public void launch(String pkg) {
            runOnUiThread(() -> {
                PackageManager pm = getPackageManager();
                Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
                if (i == null) i = pm.getLaunchIntentForPackage(pkg);
                if (i == null) {
                    Toast.makeText(MainActivity.this, "Impossible d'ouvrir l'application", Toast.LENGTH_SHORT).show();
                    return;
                }
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try { startActivity(i); } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "Impossible d'ouvrir l'application", Toast.LENGTH_SHORT).show();
                }
            });
        }

        @JavascriptInterface
        public void openSettings() { open(Settings.ACTION_SETTINGS); }

        @JavascriptInterface
        public void openWifi() { open(Settings.ACTION_WIFI_SETTINGS); }

        private void open(String action) {
            runOnUiThread(() -> {
                try { startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
                catch (Exception e) {
                    try { startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
                    catch (Exception ignored) { }
                }
            });
        }

        @JavascriptInterface
        @SuppressWarnings("deprecation")
        public boolean isOnline() {
            try {
                ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
                NetworkInfo n = cm.getActiveNetworkInfo();
                return n != null && n.isConnected();
            } catch (Exception e) {
                return true;
            }
        }
    }
}
