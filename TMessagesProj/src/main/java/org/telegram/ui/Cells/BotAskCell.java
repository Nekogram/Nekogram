package org.telegram.ui.Cells;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;



import org.telegram.ui.ActionBar.ServiceFill;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.TopicSeparator;

@SuppressLint("ViewConstructor")
public class BotAskCell extends View {
    private final ServiceFill serviceFill;
    private final BotAskCellDrawable drawable;
    private final TopicSeparator askBotForumSeparator;

    public BotAskCell(Context context, int currentAccount, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        serviceFill = new ServiceFill(resourcesProvider);
        drawable = new BotAskCellDrawable(context, currentAccount, resourcesProvider, serviceFill);
        askBotForumSeparator = new TopicSeparator(currentAccount, this, resourcesProvider, serviceFill, true);
        askBotForumSeparator.setText("");
    }

    public void setDialogId(long dialogId) {
        drawable.set(dialogId);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(
            LayoutHelper.measureSpecExactly(MeasureSpec.getSize(widthMeasureSpec)),
            LayoutHelper.measureSpecExactly(drawable.getBubbleHeight() + dp(40)));
    }

    public int getSideMenuWidth() {
        return 0;
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);

        final int sideMenuWidth = getSideMenuWidth();
        final int bx = (getMeasuredWidth() - drawable.getBubbleWidth() + sideMenuWidth) / 2;
        final int by = dp(34);

        setServicePosition(getMeasuredWidth(), sideMenuWidth / 2f);
        askBotForumSeparator.draw(canvas, getWidth(), sideMenuWidth, 0, 1.0f, 1f, false);
        drawable.setBounds(bx, by, bx + drawable.getBubbleWidth(), by + drawable.getBubbleHeight());
        drawable.draw(canvas);
    }


    private int backgroundHeight;
    private float viewTop;

    public void setVisiblePart(float visibleTop, int parentH) {
        backgroundHeight = parentH;
        viewTop = visibleTop;
    }

    private void setServicePosition(int measuredWidth, float x) {
        serviceFill.setPosition(measuredWidth, backgroundHeight, x, viewTop);
    }
}
