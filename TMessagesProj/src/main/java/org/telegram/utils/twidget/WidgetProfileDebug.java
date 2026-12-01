package org.telegram.utils.twidget;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildVars;
import org.telegram.tgnet.tl.TL_bots;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.zip.Deflater;

/**
 * Development (DEBUG_PRIVATE_VERSION): a conformance test with `"surface": "profile"` (widget-sandbox
 * packages/conformance/CLIENTS.md, "The bot's profile page"; auto/46-48) on the real profile screen. No server call
 * sets a bot's profile widget yet, so the test's HTML stands in for one bot's bot_profile_widget, with the flags of its
 * message kind (profile-prestart: none; profile: requests on a tap and in the background), and its verdict goes to
 * logcat (tag WidgetConformance) as the runner writes it.
 */
public final class WidgetProfileDebug {
    private static final String TAG = "WidgetConformance";

    private static volatile long botId;
    private static volatile TL_bots.TL_botProfileWidget widget;
    private static volatile String testId;
    /** The test's scripted taps (manifest `actions`), by target name: made once its harness awaits input. */
    private static volatile JSONArray actions;
    private static WidgetSandboxSession watched;

    private WidgetProfileDebug() {
    }

    /**
     * Reads `file` of the pushed set (files/conformance, as WidgetConformanceRunner) and makes it `bot`'s profile widget
     * until the app restarts. False when the file or its manifest entry cannot be read.
     */
    public static boolean set(Context context, String file, long bot) {
        if (!BuildVars.DEBUG_PRIVATE_VERSION) return false;
        if (bot == 0) {
            Log.e(TAG, "profile " + file + ": no bot (--el bot <id> or --es botUsername <name> of a bot the account knows)");
            return false;
        }
        try {
            File directory = new File(context.getExternalFilesDir(null), "conformance");
            String html = WidgetConformanceRunner.read(new File(directory, file));
            String kind = "profile-prestart", id = file;
            JSONArray tests = new JSONObject(WidgetConformanceRunner.read(new File(directory, "manifest.json"))).getJSONArray("tests");
            for (int i = 0; i < tests.length(); i++) {
                JSONObject test = tests.getJSONObject(i);
                if (!file.equals(test.optString("file"))) continue;
                id = test.optString("id", file);
                actions = test.optJSONArray("actions");
                JSONArray message = test.optJSONArray("message");
                if (message != null && message.length() > 0) kind = message.getJSONObject(0).optString("kind", kind);
            }
            TL_bots.TL_botProfileWidget made = new TL_bots.TL_botProfileWidget();
            made.payload = deflate(html.getBytes(StandardCharsets.UTF_8));
            made.can_query = made.background_query = "profile".equals(kind);
            widget = made;
            testId = id;
            botId = bot;
            WidgetEngine.conformance(true);
            Log.i(TAG, "profile " + id + " · " + kind + " · bot " + bot);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "profile " + file + ": " + e);
            return false;
        }
    }

    /** The test's widget in place of `bot`'s bot_profile_widget, or null. */
    public static TL_bots.TL_botProfileWidget override(long bot) {
        return BuildVars.DEBUG_PRIVATE_VERSION && bot != 0 && bot == botId ? widget : null;
    }

    /** UI: the page runs `message`: its session's verdict goes to logcat once the test is done. */
    public static void watch(WidgetSandboxMessage message) {
        if (widget == null || message == null) return;
        WidgetSandboxSession session = message.session();
        if (session == null || session == watched) return;
        watched = session;
        String id = testId;
        boolean[] told = new boolean[1];
        session.setConformanceListener(json -> {
            try {
                JSONObject verdict = new JSONObject(json);
                if ("awaiting".equals(verdict.optString("status"))) {
                    taps(session, verdict);
                    return;
                }
                if (!"done".equals(verdict.optString("status")) || told[0]) return;
                told[0] = true;
                StringBuilder line = new StringBuilder("profile ").append(id).append(" · done");
                JSONObject n = verdict.optJSONObject("n");
                for (String key : new String[] {"pass", "fail", "xfail", "xpass", "skip", "pending"}) {
                    if (n != null && n.optInt(key) > 0) line.append(" · ").append(key).append(' ').append(n.optInt(key));
                }
                JSONArray checks = verdict.optJSONArray("checks");
                for (int c = 0; checks != null && c < checks.length(); c++) {
                    JSONArray check = checks.optJSONArray(c);
                    String status = check == null ? "" : check.optString(2);
                    if (status.equals("fail") || status.equals("xpass") || status.equals("pending")) {
                        line.append("\n    ").append(status).append(" · ").append(check.optString(0)).append(" · ")
                                .append(check.optString(1)).append(" · ").append(check.optString(3));
                    }
                }
                Log.i(TAG, line.toString());
            } catch (Exception e) {
                Log.e(TAG, "profile " + id + ": " + e);
            }
        });
    }

    /**
     * The manifest's taps on their targets (CSS px), as WidgetConformanceRunner makes them: the page's chrome may cover a
     * target the test laid out without the safe area (auto/48's button under the status bar). Once per session.
     */
    private static void taps(WidgetSandboxSession session, JSONObject verdict) {
        JSONArray list = actions;
        JSONObject targets = verdict.optJSONObject("targets");
        if (list == null || targets == null || tapped == session) return;
        tapped = session;
        long delay = 0;
        for (int i = 0; i < list.length(); i++) {
            JSONArray rect = targets.optJSONArray(list.optJSONObject(i) == null ? "" : list.optJSONObject(i).optString("tap"));
            if (rect == null) continue;
            float x = (float) (rect.optDouble(0) + rect.optDouble(2) / 2), y = (float) (rect.optDouble(1) + rect.optDouble(3) / 2);
            AndroidUtilities.runOnUIThread(() -> session.touch(0, x, y, 0, true), delay);
            AndroidUtilities.runOnUIThread(() -> session.touch(2, x, y, 0, true), delay + 60);
            delay += 300;
        }
    }

    private static WidgetSandboxSession tapped;

    /** zlib, as the server sends a widget's payload (WidgetMedia#inflate). */
    private static byte[] deflate(byte[] data) {
        Deflater deflater = new Deflater(9);
        deflater.setInput(data);
        deflater.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream(data.length / 2 + 64);
        byte[] buffer = new byte[8192];
        while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer));
        deflater.end();
        return out.toByteArray();
    }
}
