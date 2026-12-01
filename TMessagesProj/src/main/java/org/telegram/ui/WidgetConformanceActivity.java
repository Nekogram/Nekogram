package org.telegram.ui;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLObject;
import org.telegram.utils.twidget.WidgetAttackRunner;
import org.telegram.utils.twidget.WidgetConformanceRunner;
import org.telegram.utils.twidget.WidgetStressRunner;

/**
 * Development: runs widget-sandbox's automatic conformance set on the chat's widget renderer
 * (WidgetConformanceRunner). Exported for adb, and closes at once outside internal
 * (DEBUG_PRIVATE_VERSION) builds:
 *
 * <pre>
 * adb push packages/conformance/manifest.json packages/conformance/auto \
 *     /sdcard/Android/data/org.telegram.messenger.beta/files/conformance/
 * adb shell am start -n org.telegram.messenger.beta/org.telegram.ui.WidgetConformanceActivity \
 *     [--ei width 390] [--ez dark true] [--es filter 16-sdk]
 * adb logcat -s WidgetConformance
 * </pre>
 *
 * The report goes to files/conformance/report.json next to the set. With {@code --ez attacks true} it runs
 * widget-sandbox's attack corpus instead (WidgetAttackRunner; {@code corpus/attacks} pushed to files/attacks,
 * {@code --es filter} as for the set; logcat tag WidgetAttacks). With {@code --ez clearHeights true}
 * it runs nothing: it forgets the widget heights of every account (as the debug menu's "Clear widget
 * heights") and closes, so the chats opened next lay their widgets out as on first sight. With {@code --ez stress true}
 * it runs widget-sandbox's renderer stress kit (WidgetStressRunner; {@code packages/stress/manifest.json} and
 * {@code widgets} pushed to files/stress, {@code --es pass measure|production}, {@code --ei measureMs} for a short
 * smoke run, {@code --es deviceClass weak-android} for the run file; logcat tag WidgetStress), the widget shown at the
 * top of the screen and the display held at its fastest refresh rate.
 */
public final class WidgetConformanceActivity extends Activity {
    private TextView log;
    private ScrollView scroll;
    private LinearLayout root;
    private Thread worker;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ApplicationLoader.postInitApplication();
        super.onCreate(savedInstanceState);
        if (!BuildVars.DEBUG_PRIVATE_VERSION) {
            finish();
            return;
        }
        if (clearHeights(getIntent()) || openProfile(getIntent())) {
            finish();
            return;
        }
        log = new TextView(this);
        start(getIntent());
    }

    private static boolean clearHeights(android.content.Intent intent) {
        if (!intent.getBooleanExtra("clearHeights", false)) return false;
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (UserConfig.getInstance(a).isClientActivated()) MessagesStorage.getInstance(a).clearWidgetHeights();
        }
        android.util.Log.i("WidgetConformance", "widget heights cleared");
        return true;
    }

    /**
     * {@code --es profile auto/46-profile-safe-area.html --el bot <id>} (or {@code --es botUsername <name>}): the pushed test as that bot's profile widget, on the
     * real profile screen over the running app (WidgetProfileDebug); its verdict goes to logcat (WidgetConformance).
     */
    private boolean openProfile(android.content.Intent intent) {
        String file = intent.getStringExtra("profile");
        if (file == null) return false;
        long bot = intent.getLongExtra("bot", 0);
        String username = intent.getStringExtra("botUsername");
        if (bot == 0 && username != null) {
            // A bot the account knows already (its chat is in the list): by its username.
            TLObject known = org.telegram.messenger.MessagesController.getInstance(UserConfig.selectedAccount).getUserOrChat(username);
            if (known instanceof org.telegram.tgnet.TLRPC.User) bot = ((org.telegram.tgnet.TLRPC.User) known).id;
        }
        if (!org.telegram.utils.twidget.WidgetProfileDebug.set(this, file, bot)) return true;
        final long botId = bot;
        final boolean fromChat = intent.getBooleanExtra("fromChat", false);
        AndroidUtilities.runOnUIThread(() -> {
            org.telegram.ui.ActionBar.BaseFragment fragment = LaunchActivity.getSafeLastFragment();
            if (fragment == null) {
                android.util.Log.e("WidgetConformance", "profile: open the app first");
                return;
            }
            if (fromChat) {
                // The bot's chat first, then a tap on its header: the page grows out of it.
                Bundle args = new Bundle();
                args.putLong("user_id", botId);
                ChatActivity chat = new ChatActivity(args);
                fragment.presentFragment(chat);
                AndroidUtilities.runOnUIThread(() -> {
                    if (chat.getAvatarContainer() != null) chat.getAvatarContainer().openProfile(false);
                }, 900);
            } else {
                fragment.presentFragment(BotProfileWidgetActivity.profileOf(UserConfig.selectedAccount, botId));
            }
        }, 300);
        return true;
    }

    /** A second `am start` while the screen is open runs the set again with its extras, once the first run ends. */
    @Override
    protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        if (clearHeights(intent) || openProfile(intent) || log == null || worker != null && worker.isAlive()) return;
        start(intent);
    }

    private void start(android.content.Intent intent) {
        if (scroll == null) {
            log.setTypeface(Typeface.MONOSPACE);
            log.setTextSize(11);
            int pad = AndroidUtilities.dp(12);
            log.setPadding(pad, pad, pad, pad);
            scroll = new ScrollView(this);
            scroll.addView(log);
            root = new LinearLayout(this);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(0xffe6ebee);
            root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
            setContentView(root);
        }
        org.telegram.utils.twidget.WidgetSandboxSession.setInProcessEngine(intent.getBooleanExtra("inProcess", false));
        org.telegram.utils.twidget.WidgetSandboxSession.setDebugProcesses(intent.getIntExtra("processes", -1), intent.getBooleanExtra("zygote", true));
        // `--ez noFilter true`: the engine's processes answer as on a kernel without seccomp (no session is made).
        org.telegram.utils.twidget.WidgetSandboxSession.setDebugNoFilter(intent.getBooleanExtra("noFilter", false));
        int width = intent.getIntExtra("width", 390);
        boolean dark = intent.getBooleanExtra("dark", false);
        String filter = intent.getStringExtra("filter");
        boolean attacks = intent.getBooleanExtra("attacks", false);
        boolean stress = intent.getBooleanExtra("stress", false);
        String pass = intent.getStringExtra("pass");
        log.setText((stress ? "stress · " + (pass != null ? pass : "measure") : attacks ? "attacks" : "conformance · width " + width + " · " + (dark ? "dark" : "light")) + (filter != null ? " · " + filter : "") + "\n");
        WidgetConformanceRunner.Progress progress = line -> {
            log.append(line + "\n");
            scroll.post(() -> scroll.fullScroll(ScrollView.FOCUS_DOWN));
        };
        if (stress) pinRefreshRate();
        boolean hostile = intent.getBooleanExtra("hostileClient", false) && BuildVars.DEBUG_PRIVATE_VERSION;
        Runnable runner = intent.getBooleanExtra("boot", false)
                ? new org.telegram.utils.twidget.WidgetBootRunner(this, filter, intent.getIntExtra("count", 10), intent.getIntExtra("gapMs", 1500),
                        intent.getIntExtra("burst", 1), intent.getBooleanExtra("cold", false), progress).setExpect(intent.getIntExtra("expectMs", -1)).setHold(intent.getIntExtra("holdMs", 0))::run
                : hostile
                ? org.telegram.utils.twidget.WidgetConformanceRunner.hostileClientCheck(this, progress)
                : intent.getBooleanExtra("pool", false) && BuildVars.DEBUG_PRIVATE_VERSION
                ? org.telegram.utils.twidget.WidgetConformanceRunner.poolCheck(this, progress)
                : stress
                ? new WidgetStressRunner(this, root, pass, filter, intent.getIntExtra("measureMs", 0), intent.getStringExtra("deviceClass"), progress)
                        .setDrag(intent.getBooleanExtra("drag", false))::run
                : attacks
                ? new WidgetAttackRunner(this, filter, progress)::run
                : new WidgetConformanceRunner(this, width, dark, filter, progress)::run;
        // A run takes up to an hour (the stress kit's two passes): the screen stays on, the widget must stay shown.
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        worker = new Thread(() -> {
            runner.run();
            runOnUiThread(() -> getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
        }, "WidgetConformance");
        worker.start();
    }

    /**
     * The stress kit measures frames against one refresh rate: a panel that changes its own (Samsung's adaptive
     * 120/60 Hz) would count its 60 Hz stretches as dropped frames. The window asks for the fastest mode of the
     * current size for the whole run.
     */
    private void pinRefreshRate() {
        android.view.Display display = getWindowManager().getDefaultDisplay();
        android.view.Display.Mode current = display.getMode();
        android.view.Display.Mode best = current;
        for (android.view.Display.Mode mode : display.getSupportedModes()) {
            if (mode.getPhysicalWidth() == current.getPhysicalWidth() && mode.getPhysicalHeight() == current.getPhysicalHeight()
                    && mode.getRefreshRate() > best.getRefreshRate()) {
                best = mode;
            }
        }
        android.view.WindowManager.LayoutParams params = getWindow().getAttributes();
        params.preferredDisplayModeId = best.getModeId();
        params.preferredRefreshRate = best.getRefreshRate();
        getWindow().setAttributes(params);
        // An adaptive panel still drops to a lower rate while the content stands still: the screen's views vote for
        // its peak too (API 35), as near as an app gets to the developer option "force peak refresh rate".
        if (android.os.Build.VERSION.SDK_INT >= 35 && root != null) root.setRequestedFrameRate(best.getRefreshRate());
    }

    @Override
    protected void onDestroy() {
        if (worker != null) worker.interrupt();
        super.onDestroy();
    }
}
