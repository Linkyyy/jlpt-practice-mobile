package cloud.applicat.jlptpractice;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.util.Base64;
import android.webkit.WebMessage;
import android.webkit.WebMessagePort;
import android.webkit.WebView;
import android.widget.Toast;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.IdentityHashMap;
import java.util.Map;

/** An origin-scoped, write-only channel. Only the system picker chooses the destination. */
final class FileExport {
    static final int SAVE = 11;
    private static final int LIMIT = 24 * 1024 * 1024;
    private final Activity activity;
    private final Map<WebView, WebMessagePort> ports = new IdentityHashMap<>();
    private byte[] pending;
    private final String script;

    FileExport(Activity activity) {
        this.activity = activity;
        try (InputStream input = activity.getAssets().open("export.js")) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            script = new String(output.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException missingAsset) {
            throw new IllegalStateException(missingAsset);
        }
    }

    void install(WebView web) {
        if (ports.containsKey(web) || Site.route(web.getUrl()) != Site.Route.PRACTICE) return;
        WebMessagePort[] pair = web.createWebMessageChannel();
        ports.put(web, pair[0]);
        pair[0].setWebMessageCallback(new Receiver(web, pair[0]));
        web.evaluateJavascript(script, result -> {
            if (ports.get(web) == pair[0]) {
                web.postWebMessage(new WebMessage("jlpt-export-port", new WebMessagePort[]{pair[1]}),
                        Uri.parse(Site.ORIGIN));
            }
        });
    }

    void detach(WebView web) {
        WebMessagePort port = ports.remove(web);
        if (port != null) port.close();
    }

    private final class Receiver extends WebMessagePort.WebMessageCallback {
        final WebView web;
        final WebMessagePort owner;
        String name;
        byte[] bytes;
        int offset;

        Receiver(WebView web, WebMessagePort owner) { this.web = web; this.owner = owner; }

        @Override public void onMessage(WebMessagePort port, WebMessage message) {
            if (ports.get(web) != owner || Site.route(web.getUrl()) != Site.Route.PRACTICE) return;
            String data = message.getData();
            try {
                if (data == null || data.length() > 131072 || data.equals("!")) {
                    throw new IllegalArgumentException();
                }
                if (data.startsWith("{")) {
                    JSONObject meta = new JSONObject(data);
                    int length = meta.getInt("size");
                    name = meta.getString("name");
                    if (length < 1 || length > LIMIT || !name.matches("[^/\\\\:\\p{Cntrl}]{1,110}\\.(pdf|xlsx|csv|tsv|txt|json)"))
                        throw new IllegalArgumentException();
                    bytes = new byte[length];
                    offset = 0;
                } else if (bytes != null) {
                    byte[] chunk = Base64.decode(data, Base64.NO_WRAP);
                    if (chunk.length > bytes.length - offset) throw new IllegalArgumentException();
                    System.arraycopy(chunk, 0, bytes, offset, chunk.length);
                    offset += chunk.length;
                    if (offset == bytes.length) {
                        chooseFile(name, bytes);
                        bytes = null;
                    }
                }
            } catch (JSONException | IllegalArgumentException e) {
                bytes = null;
                failed();
            }
        }
    }

    private void chooseFile(String name, byte[] contents) {
        if (pending != null) return;
        pending = contents;
        String mime;
        switch (name.substring(name.lastIndexOf('.') + 1)) {
            case "pdf": mime = "application/pdf"; break;
            case "xlsx": mime = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"; break;
            case "tsv": mime = "text/tab-separated-values"; break;
            case "csv": mime = "text/csv"; break;
            case "json": mime = "application/json"; break;
            default: mime = "text/plain";
        }
        Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType(mime).putExtra(Intent.EXTRA_TITLE, name);
        try {
            activity.startActivityForResult(save, SAVE);
        } catch (ActivityNotFoundException e) {
            pending = null;
            failed();
        }
    }

    void complete(Uri destination) {
        byte[] contents = pending;
        pending = null;
        if (destination == null || contents == null || !"content".equals(destination.getScheme())) return;
        new Thread(() -> {
            try (OutputStream output = activity.getContentResolver().openOutputStream(destination, "wt")) {
                if (output == null) throw new IOException();
                output.write(contents);
            } catch (IOException | SecurityException error) {
                activity.runOnUiThread(this::failed);
            }
        }, "JLPT-file-export").start();
    }

    private void failed() {
        Toast.makeText(activity.getApplicationContext(), R.string.export_failed, Toast.LENGTH_LONG).show();
    }
}
