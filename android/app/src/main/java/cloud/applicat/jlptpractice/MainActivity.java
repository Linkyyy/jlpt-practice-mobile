package cloud.applicat.jlptpractice;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Message;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

public final class MainActivity extends Activity {
    private FrameLayout root;
    private Page primary;
    private Page popup;
    private FileExport export;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        root = new FrameLayout(this);
        root.setBackgroundColor(getColor(R.color.paper));
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets safe = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(safe.left, safe.top, safe.right, safe.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::goBack);
        }
        setContentView(root);
        export = new FileExport(this);
        CookieManager.getInstance().setAcceptCookie(true);
        primary = new Page(false);
        String last = state == null ? null : state.getString("last");
        primary.web.loadUrl(Site.route(last) == Site.Route.PRACTICE ? last : Site.HOME);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putString("last", primary.web.getUrl());
        super.onSaveInstanceState(out);
    }

    @Override public void onBackPressed() { goBack(); }

    private void goBack() {
        Page current = popup == null ? primary : popup;
        if (current.web.canGoBack()) current.web.goBack();
        else if (popup != null) dismissPopup();
        else moveTaskToBack(true);
    }

    private void dismissPopup() {
        if (popup == null) return;
        Page previous = popup;
        popup = null;
        previous.dispose();
        primary.web.onResume();
        primary.web.requestFocus();
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code == FileExport.SAVE) export.complete(result == RESULT_OK && data != null ? data.getData() : null);
    }

    @Override protected void onPause() {
        (popup == null ? primary : popup).web.onPause();
        CookieManager.getInstance().flush();
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        (popup == null ? primary : popup).web.onResume();
    }

    @Override protected void onDestroy() {
        if (popup != null) popup.dispose();
        primary.dispose();
        super.onDestroy();
    }

    private void external(Site.Route route, Uri uri) {
        if (route != Site.Route.BROWSER && route != Site.Route.EMAIL) return;
        String action = route == Site.Route.EMAIL ? Intent.ACTION_SENDTO : Intent.ACTION_VIEW;
        try {
            Intent intent = new Intent(action, uri);
            if (route == Site.Route.BROWSER) intent.addCategory(Intent.CATEGORY_BROWSABLE);
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException ignored) {
            Toast.makeText(this, R.string.no_browser, Toast.LENGTH_SHORT).show();
        }
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    /** A same-origin new window leaves the previous practice session mounted. */
    private final class Page {
        final LinearLayout panel = new LinearLayout(MainActivity.this);
        final FrameLayout body = new FrameLayout(MainActivity.this);
        final ProgressBar progress = new ProgressBar(MainActivity.this, null, android.R.attr.progressBarStyleHorizontal);
        final WebView web = new WebView(MainActivity.this);
        final LinearLayout failure = new LinearLayout(MainActivity.this);
        final LinearLayout launch = new LinearLayout(MainActivity.this);
        private boolean disposed;
        private final Runnable timeout = () -> {
            if (!disposed && launch.getVisibility() == View.VISIBLE) {
                web.stopLoading();
                failed(web.getUrl());
            }
        };
        private String retryUrl = Site.HOME;

        Page(boolean child) {
            panel.setOrientation(LinearLayout.VERTICAL);
            panel.setBackgroundColor(getColor(R.color.paper));
            if (child) {
                Button close = new Button(MainActivity.this, null, android.R.attr.borderlessButtonStyle);
                close.setText(R.string.close);
                close.setOnClickListener(v -> dismissPopup());
                LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(WRAP_CONTENT, dp(48));
                size.gravity = Gravity.END;
                panel.addView(close, size);
            }
            panel.addView(body, new LinearLayout.LayoutParams(MATCH_PARENT, 0, 1));
            body.addView(web, MATCH_PARENT, MATCH_PARENT);
            launch.setOrientation(LinearLayout.VERTICAL);
            launch.setGravity(Gravity.CENTER);
            launch.setBackgroundColor(getColor(R.color.paper));
            launch.addView(logo(), dp(72), dp(72));
            TextView brand = label(R.string.app_name, 20, R.color.ink);
            brand.setPadding(0, dp(14), 0, 0);
            launch.addView(brand);
            body.addView(launch, MATCH_PARENT, MATCH_PARENT);
            body.addView(progress, MATCH_PARENT, dp(3));
            setupFailure();
            root.addView(panel, MATCH_PARENT, MATCH_PARENT);
            web.setBackgroundColor(getColor(R.color.paper));
            WebSettings settings = web.getSettings();
            settings.setJavaScriptEnabled(true);
            settings.setDomStorageEnabled(true);
            settings.setMediaPlaybackRequiresUserGesture(false);
            settings.setSupportMultipleWindows(true);
            settings.setAllowFileAccess(false);
            settings.setAllowContentAccess(false);
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            settings.setUserAgentString(settings.getUserAgentString() + " JLPTPractice/1.0");
            CookieManager.getInstance().setAcceptThirdPartyCookies(web, false);
            web.setWebChromeClient(new Chrome());
            web.setWebViewClient(new Navigation());
            web.setDownloadListener((url, ua, disposition, mime, length) -> {
                Site.Route route = Site.route(url);
                if (route == Site.Route.PRACTICE) route = Site.Route.BROWSER;
                external(route, Uri.parse(url));
            });
        }

        private TextView label(int resource, int size, int color) {
            TextView label = new TextView(MainActivity.this);
            label.setText(resource);
            label.setGravity(Gravity.CENTER);
            label.setTextSize(size);
            label.setTextColor(getColor(color));
            return label;
        }

        private ImageView logo() {
            ImageView icon = new ImageView(MainActivity.this);
            icon.setImageResource(R.mipmap.ic_launcher);
            return icon;
        }

        private void setupFailure() {
            failure.setOrientation(LinearLayout.VERTICAL);
            failure.setGravity(Gravity.CENTER);
            failure.setPadding(dp(24), 0, dp(24), 0);
            failure.setBackgroundColor(getColor(R.color.paper));
            failure.addView(logo(), dp(72), dp(72));
            TextView title = label(R.string.unavailable, 21, R.color.ink);
            title.setPadding(0, dp(18), 0, dp(8));
            failure.addView(title);
            TextView hint = label(R.string.check_network, 15, R.color.muted);
            hint.setPadding(0, 0, 0, dp(22));
            failure.addView(hint);
            Button retry = new Button(MainActivity.this);
            retry.setText(R.string.retry);
            retry.setAllCaps(false);
            retry.setTextColor(0xffffffff);
            android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
            shape.setColor(getColor(R.color.indigo));
            shape.setCornerRadius(dp(16));
            retry.setBackground(shape);
            retry.setOnClickListener(v -> {
                failure.setVisibility(View.GONE);
                web.setVisibility(View.VISIBLE);
                launch.setVisibility(View.VISIBLE);
                web.loadUrl(retryUrl);
            });
            failure.addView(retry, dp(172), dp(50));
            failure.setVisibility(View.GONE);
            body.addView(failure, MATCH_PARENT, MATCH_PARENT);
        }

        private void failed(String url) {
            if (disposed) return;
            launch.removeCallbacks(timeout);
            launch.setVisibility(View.GONE);
            if (Site.route(url) == Site.Route.PRACTICE) retryUrl = url;
            web.setVisibility(View.INVISIBLE);
            progress.setVisibility(View.GONE);
            failure.setVisibility(View.VISIBLE);
        }

        void dispose() {
            disposed = true;
            launch.removeCallbacks(timeout);
            export.detach(web);
            root.removeView(panel);
            body.removeView(web);
            web.destroy();
        }

        private final class Chrome extends WebChromeClient {
            @Override public void onProgressChanged(WebView view, int value) {
                progress.setProgress(value);
                progress.setVisibility(value >= 100 || failure.isShown() ? View.GONE : View.VISIBLE);
            }

            @Override public boolean onCreateWindow(WebView view, boolean dialog, boolean gesture, Message message) {
                if (!gesture || disposed || popup != null || Site.route(view.getUrl()) != Site.Route.PRACTICE)
                    return false;
                web.onPause();
                popup = new Page(true);
                ((WebView.WebViewTransport) message.obj).setWebView(popup.web);
                message.sendToTarget();
                return true;
            }

            @Override public void onCloseWindow(WebView window) {
                if (popup == Page.this) dismissPopup();
            }
        }

        private final class Navigation extends WebViewClient {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri url = request.getUrl();
                Site.Route route = Site.route(url.toString());
                if (route == Site.Route.PRACTICE) return false;
                if (!request.isForMainFrame()) return true;
                if (popup == Page.this && !view.canGoBack() && Site.route(view.getUrl()) != Site.Route.PRACTICE) {
                    view.post(() -> { if (popup == Page.this) dismissPopup(); });
                }
                external(route, url);
                return true;
            }

            @Override public void onPageStarted(WebView view, String url, Bitmap icon) {
                export.detach(web);
                if (Site.route(url) != Site.Route.PRACTICE) {
                    view.stopLoading();
                    failed(null);
                    return;
                }
                retryUrl = url;
                if (launch.getVisibility() == View.VISIBLE) {
                    launch.removeCallbacks(timeout);
                    launch.postDelayed(timeout, 20000);
                }
                failure.setVisibility(View.GONE);
                web.setVisibility(View.VISIBLE);
            }

            @Override public void onPageCommitVisible(WebView view, String url) {
                launch.removeCallbacks(timeout);
                launch.setVisibility(View.GONE);
            }

            @Override public void onPageFinished(WebView view, String url) {
                launch.removeCallbacks(timeout);
                launch.setVisibility(View.GONE);
                if (!disposed && !failure.isShown() && Site.route(url) == Site.Route.PRACTICE) export.install(web);
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) failed(request.getUrl().toString());
            }

            @Override public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse response) {
                if (request.isForMainFrame()) failed(request.getUrl().toString());
            }

            @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                if (disposed) return true;
                if (popup == Page.this) dismissPopup();
                else {
                    if (popup != null) dismissPopup();
                    dispose();
                    primary = new Page(false);
                    primary.failed(retryUrl);
                }
                return true;
            }
        }
    }
}
