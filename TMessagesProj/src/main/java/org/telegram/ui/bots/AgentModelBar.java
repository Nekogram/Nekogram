package org.telegram.ui.bots;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AgentController;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.ScaleStateListAnimator;

// Agent bot chats: the model pill under the message field ("Opus 5.5  High": the model, then the effort when the model
// has one), the model and effort menu grows up out of it (AgentModelMenu).
public class AgentModelBar extends LinearLayout implements NotificationCenter.NotificationCenterDelegate {

    private final int currentAccount;
    private final BaseFragment fragment;
    private final Theme.ResourcesProvider resourcesProvider;

    private final Pill pillView;
    private int maxWidth = Integer.MAX_VALUE;
    private boolean backgroundSet;

    public AgentModelBar(Context context, int currentAccount, BaseFragment fragment, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.currentAccount = currentAccount;
        this.fragment = fragment;
        this.resourcesProvider = resourcesProvider;
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);

        pillView = new Pill(context);
        pillView.setOnClickListener(v -> openMenu());
        ScaleStateListAnimator.apply(pillView, .05f, 1.2f);
        addView(pillView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 26, Gravity.CENTER_VERTICAL));

        update();
    }

    /** The pill: the model's name and the effort, side by side; no room for both whole: the name alone, cut if it must. */
    private class Pill extends ViewGroup {
        final TextView modelView;
        final TextView effortView;
        private boolean effortFits;

        Pill(Context context) {
            super(context);
            modelView = new TextView(context);
            modelView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            modelView.setTypeface(AndroidUtilities.bold());
            modelView.setSingleLine();
            modelView.setEllipsize(TextUtils.TruncateAt.END);
            modelView.setGravity(Gravity.CENTER_VERTICAL);
            addView(modelView);

            effortView = new TextView(context);
            effortView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            effortView.setSingleLine();
            effortView.setGravity(Gravity.CENTER_VERTICAL);
            addView(effortView);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int height = MeasureSpec.getSize(heightMeasureSpec);
            final int padding = dp(10);
            final int gap = dp(6.83f);
            int available = Math.min(maxWidth, MeasureSpec.getSize(widthMeasureSpec)) - 2 * padding;
            final int heightSpec = MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY);
            int width = 2 * padding;
            effortFits = false;
            if (effortView.getVisibility() != GONE) {
                final int unspecified = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
                modelView.measure(unspecified, heightSpec);
                effortView.measure(unspecified, heightSpec);
                effortFits = modelView.getMeasuredWidth() + gap + effortView.getMeasuredWidth() <= available;
                if (effortFits) {
                    available -= effortView.getMeasuredWidth() + gap;
                    width += effortView.getMeasuredWidth() + gap;
                } else {
                    effortView.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.EXACTLY), heightSpec);
                }
            }
            modelView.measure(MeasureSpec.makeMeasureSpec(Math.max(dp(48), available), MeasureSpec.AT_MOST), heightSpec);
            width += modelView.getMeasuredWidth();
            setMeasuredDimension(width, height);
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            final int padding = dp(10);
            final int gap = dp(6.83f);
            final int h = b - t, w = r - l;
            final boolean rtl = LocaleController.isRTL;
            int x = padding;
            final int mw = modelView.getMeasuredWidth();
            layoutChild(modelView, rtl ? w - x - mw : x, h);
            x += mw + gap;
            if (effortView.getVisibility() != GONE) {
                if (effortFits) {
                    final int ew = effortView.getMeasuredWidth();
                    layoutChild(effortView, rtl ? w - x - ew : x, h);
                } else {
                    effortView.layout(0, 0, 0, 0);
                }
            }
        }

        private void layoutChild(TextView view, int x, int h) {
            final int vh = view.getMeasuredHeight();
            final int y = (h - vh) / 2;
            view.layout(x, y, x + view.getMeasuredWidth(), y + vh);
        }
    }

    /** The pill scaled and faded away (recording), as the row's emoji button. */
    public void setChipsShown(float alpha, float scale) {
        pillView.setScaleX(scale);
        pillView.setScaleY(scale);
        // the bar's alpha, not the pill's: the open menu hides the pill by its alpha (its overlay draws it meanwhile),
        // and this runs every frame — on the pill it would show the real one under the overlay's copy
        setAlpha(alpha);
    }

    /** The room up to the right buttons of the row: the effort goes first, then the model's name is cut. */
    public void setChipMaxWidth(int width) {
        if (maxWidth != width) {
            maxWidth = width;
            pillView.requestLayout();
        }
    }

    public static boolean shouldShow(int currentAccount, long dialogId) {
        final AgentController controller = AgentController.getInstance(currentAccount);
        return dialogId > 0 && controller.isAgentBot(dialogId) && controller.settings != null && !TextUtils.isEmpty(controller.settings.active_provider);
    }

    public void update() {
        final AgentController controller = AgentController.getInstance(currentAccount);
        final TLGen_agent_Settings settings = controller.settings;
        final int color = Theme.getColor(Theme.key_chat_messagePanelText, resourcesProvider);
        final String model = settings == null ? null : !TextUtils.isEmpty(settings.model_name) ? settings.model_name : settings.model;
        pillView.modelView.setText(TextUtils.isEmpty(model) ? getString(R.string.AgentModel) : model);
        pillView.modelView.setTextColor(color);
        pillView.effortView.setText(getEffortName(controller.getEffort()));
        pillView.effortView.setTextColor(Theme.multAlpha(color, .5f));
        pillView.effortView.setVisibility(settings != null && settings.effort_supported ? VISIBLE : GONE);
        // not while the open menu has it (the menu's overlay paints the fill then, see AgentChipMenu)
        if (!backgroundSet || pillView.getBackground() != null) {
            backgroundSet = true;
            pillView.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(13), getPillColor(resourcesProvider), Theme.multAlpha(color, .12f)));
        }
        pillView.requestLayout();
    }

    /** The pill's fill. */
    public static int getPillColor(Theme.ResourcesProvider resourcesProvider) {
        return Theme.multAlpha(Theme.getColor(Theme.key_chat_messagePanelText, resourcesProvider), .06f);
    }

    public static String getEffortName(String effort) {
        switch (effort) {
            case AgentController.EFFORT_FAST:   return getString(R.string.AgentEffortFast);
            case AgentController.EFFORT_EXPERT: return getString(R.string.AgentEffortExpert);
            case AgentController.EFFORT_ULTRA:  return getString(R.string.AgentEffortUltra);
            default:                            return getString(R.string.AgentEffortMedium);
        }
    }

    private void openMenu() {
        if (fragment instanceof ChatActivity) {
            ((ChatActivity) fragment).showAgentMenu(pillView);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.agentSettingsUpdated);
        update();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.agentSettingsUpdated);
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.agentSettingsUpdated) {
            update();
            if (fragment instanceof ChatActivity) {
                ((ChatActivity) fragment).updateAgentMenus();
            }
        }
    }
}
