package tw.nekomimi.nekogram.bypass;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.util.Log;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Port of the standalone BypassCity app. Runs in its own Android process (see the manifest) so it can stay open
 * next to Telegram. Subclasses only pick the site; everything else is shared.
 */
public abstract class BypassActivity extends Activity {

    private static final String TAG = "BypassActivity";
    public static final String EXTRA_LINK = "bypass_link";

    private static final Pattern URL_PATTERN = Pattern.compile("(https?://[^\\s]+)");
    private static final String PREFS = "BypassPrefs";
    private static final String PREFS_KEY = "whitelist_key";

    private WebView webView;
    private String pendingLink;
    private String currentLink;
    private int recoveries;
    private Set<String> whitelist;

    /** Start page of the bypasser, e.g. https://bypass.city */
    protected abstract String siteUrl();

    /** Host fragment that stays inside the WebView, e.g. bypass.city */
    protected abstract String siteHost();

    /** Suffix for the per-process WebView data directory (required when several processes use WebView). */
    protected abstract String processSuffix();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                WebView.setDataDirectorySuffix(processSuffix());
            } catch (IllegalStateException ignore) {
                // already initialised in this process
            }
        }
        loadWhitelist();

        float density = getResources().getDisplayMetrics().density;
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        webView = new WebView(this);
        root.addView(webView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ImageButton fab = new ImageButton(this);
        fab.setImageResource(android.R.drawable.ic_menu_manage);
        fab.setBackgroundColor(0xCC222222);
        fab.setContentDescription("Whitelist");
        int size = (int) (48 * density);
        int margin = (int) (24 * density);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(size, size, Gravity.BOTTOM | Gravity.END);
        lp.setMargins(margin, margin, margin, margin);
        root.addView(fab, lp);
        fab.setOnClickListener(v -> showWhitelistDialog());
        setContentView(root);

        // Keep the WebView clear of the system bars.
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(), insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });

        setupWebView();
        processIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        processIntent(intent);
    }

    private void processIntent(Intent intent) {
        String raw = null;
        if (intent != null) {
            raw = intent.getStringExtra(EXTRA_LINK);
            if (raw == null && Intent.ACTION_SEND.equals(intent.getAction())) {
                raw = intent.getStringExtra(Intent.EXTRA_TEXT);
            }
        }
        if (raw != null) {
            Matcher m = URL_PATTERN.matcher(raw);
            pendingLink = m.find() ? m.group(1) : raw;
            currentLink = pendingLink;
            recoveries = 0;
        }
        webView.loadUrl(siteUrl());
    }

    private void setupWebView() {
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setUserAgentString("Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36");
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        // Consent banners (CMP) keep their state in third-party iframes/cookies.
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);
        WebView.setWebContentsDebuggingEnabled(true);
        // Without multi-window support a window.open() pop-up (the ad scripts' favourite) is loaded into this very
        // view, replacing the page. With it, onCreateWindow can simply refuse the pop-up.
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, android.os.Message resultMsg) {
                // A link with target="_blank" (or window.open from a tap) lands here. Catch its URL in a throw-away
                // WebView: whitelisted links open externally, anything else (pop-up ads) is dropped.
                final WebView popup = new WebView(BypassActivity.this);
                popup.setWebViewClient(new WebViewClient() {
                    private boolean handled;

                    private boolean handle(WebView v, String url) {
                        if (url == null || url.equals("about:blank")) return false;
                        if (!handled) {
                            handled = true;
                            Log.d(TAG, "popup: " + url);
                            if (isWhitelisted(url)) openExternal(url);
                            v.stopLoading();
                            v.post(v::destroy);
                        }
                        return true;
                    }

                    @Override
                    public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                        return handle(v, r.getUrl().toString());
                    }

                    @Override
                    public void onPageStarted(WebView v, String url, android.graphics.Bitmap f) {
                        handle(v, url);
                    }
                });
                WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
                transport.setWebView(popup);
                resultMsg.sendToTarget();
                return true;
            }

            @Override
            public boolean onConsoleMessage(ConsoleMessage m) {
                Log.d(TAG, "console: " + m.message() + " (" + m.sourceId() + ":" + m.lineNumber() + ")");
                return true;
            }
        });

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString();
                Log.d(TAG, "navigate: " + url + " mainFrame=" + request.isForMainFrame() + " redirect=" + request.isRedirect());
                // Stay in the app for the bypasser itself and for in-page schemes.
                if (isSiteUrl(url)) return false;
                if (url.startsWith("about:") || url.startsWith("blob:") || url.startsWith("data:")) return false;

                // intent:// links (common in ads/redirects): only act on the browser fallback, and only if it is
                // whitelisted. Loading it into this view would replace the page with the advertisement.
                if (url.startsWith("intent://")) {
                    try {
                        Intent intent = Intent.parseUri(url, Intent.URI_INTENT_SCHEME);
                        String fallback = intent.getStringExtra("browser_fallback_url");
                        if (fallback != null && isWhitelisted(fallback)) openExternal(fallback);
                    } catch (Exception ignore) {
                    }
                    return true;
                }

                // Whitelisted hosts open externally, everything else (ads) is blocked.
                if (isWhitelisted(url)) openExternal(url);
                return true;
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, android.webkit.WebResourceError error) {
                Log.d(TAG, "error: " + request.getUrl() + " " + error.getDescription());
            }

            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                // Ad scripts can still replace the page (e.g. by submitting a form, which never reaches
                // shouldOverrideUrlLoading). Jump back to the bypasser and fill the link in again.
                if (url == null || isSiteUrl(url) || url.startsWith("about:") || url.startsWith("blob:") || url.startsWith("data:")) return;
                Log.d(TAG, "left site: " + url);
                view.stopLoading();
                if (isWhitelisted(url)) openExternal(url);
                if (recoveries++ < 5) {
                    pendingLink = currentLink;
                    view.loadUrl(siteUrl());
                }
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                if (url != null && isSiteUrl(url) && pendingLink != null) {
                    inject(pendingLink);
                    pendingLink = null;
                }
            }
        });
    }

    /** True only if the URL's actual host is the bypasser (ad URLs often carry it in a query parameter). */
    private boolean isSiteUrl(String url) {
        try {
            String host = android.net.Uri.parse(url).getHost();
            return host != null && (host.equals(siteHost()) || host.endsWith("." + siteHost()));
        } catch (Exception e) {
            return false;
        }
    }

    private boolean isWhitelisted(String url) {
        String host;
        try {
            host = Uri.parse(url).getHost();
        } catch (Exception e) {
            return false;
        }
        if (host == null) return false;
        host = host.toLowerCase();
        for (String entry : whitelist) {
            String e = entry.trim().toLowerCase();
            if (e.isEmpty()) continue;
            // Match the real host (or a subdomain of it), not just any text in the URL.
            if (host.equals(e) || host.endsWith("." + e)) return true;
        }
        return false;
    }

    private void openExternal(String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addCategory(Intent.CATEGORY_BROWSABLE);
            startActivity(intent);
        } catch (Exception e) {
            webView.loadUrl(url);
        }
    }

    /** Fills the site's link field and presses its Bypass button (React-safe value setter). */
    private void inject(String link) {
        String js = "(function(){"
                + "const targetUrl=" + JSONObject.quote(link) + ";"
                + "function setVal(input,value){"
                + "const setter=Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype,'value').set;"
                + "setter.call(input,value);"
                + "input.dispatchEvent(new Event('input',{bubbles:true}));}"
                + "function attempt(){"
                + "const input=document.querySelector('.mantine-Input-input')"
                + "||document.querySelector('input[type=url]')"
                + "||document.querySelector('input[type=text]')"
                + "||document.querySelector('input:not([type])');"
                + "if(input){setVal(input,targetUrl);"
                + "setTimeout(function(){"
                + "const btn=Array.from(document.querySelectorAll('button')).find(function(b){return /bypass/i.test(b.textContent);})"
                + "||document.querySelector('button[type=submit]');"
                + "if(btn)btn.click();},500);return true;}"
                + "return false;}"
                + "const observer=new MutationObserver(function(){if(attempt())observer.disconnect();});"
                + "observer.observe(document.body,{childList:true,subtree:true});"
                + "attempt();"
                + "})();";
        webView.evaluateJavascript(js, null);
    }

    // --- whitelist ---

    private static Set<String> defaultWhitelist() {
        return new HashSet<>(Arrays.asList("bunkr.cr", "bunkr.pk", "dopaste.com", "drive.google.com", "gofile.io", "mediafire.com", "mega.nz", "oglockr.com", "t.me", "text.ladyleak.com"));
    }

    private void loadWhitelist() {
        SharedPreferences prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Set<String> saved = prefs.getStringSet(PREFS_KEY, null);
        // Nothing saved yet, or an empty list: fall back to the defaults.
        whitelist = new TreeSet<>(saved == null || saved.isEmpty() ? defaultWhitelist() : saved);
    }

    private void saveWhitelist() {
        getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet(PREFS_KEY, new HashSet<>(whitelist)).apply();
    }

    private void showWhitelistDialog() {
        final String[] items = whitelist.toArray(new String[0]);
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle("Whitelist (tap to remove)");
        if (items.length == 0) {
            b.setMessage("Your whitelist is empty.");
        } else {
            b.setItems(items, (d, which) -> {
                whitelist.remove(items[which]);
                saveWhitelist();
                showWhitelistDialog();
            });
        }
        b.setPositiveButton("Add new", (d, w) -> {
            EditText input = new EditText(this);
            input.setHint("e.g. mega.nz");
            new AlertDialog.Builder(this).setTitle("Add domain").setView(input)
                    .setPositiveButton("Add", (d2, w2) -> {
                        String domain = input.getText().toString().trim().toLowerCase();
                        if (!domain.isEmpty()) {
                            whitelist.add(domain);
                            saveWhitelist();
                        }
                        showWhitelistDialog();
                    })
                    .setNegativeButton("Cancel", (d2, w2) -> showWhitelistDialog())
                    .show();
        });
        b.setNegativeButton("Clear all", (d, w) -> {
            whitelist.clear();
            whitelist.addAll(defaultWhitelist());
            saveWhitelist();
            Toast.makeText(this, "Whitelist reset to defaults", Toast.LENGTH_SHORT).show();
        });
        b.setNeutralButton("Close", null);
        b.show();
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            if (webView.getParent() instanceof ViewGroup) {
                ((ViewGroup) webView.getParent()).removeView(webView);
            }
            webView.destroy();
        }
        super.onDestroy();
    }

    /** Opens the given site's activity in its own task/process. */
    public static void launch(Context context, Class<? extends BypassActivity> cls, String link) {
        Intent intent = new Intent(context, cls);
        intent.putExtra(EXTRA_LINK, link);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
        context.startActivity(intent);
    }
}
