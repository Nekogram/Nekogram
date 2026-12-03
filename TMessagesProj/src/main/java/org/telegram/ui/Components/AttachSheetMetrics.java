package org.telegram.ui.Components;

import android.graphics.RectF;

import java.util.Arrays;

/**
 * The attach sheet's geometry of one frame, in its container's coordinates as drawn (translations applied). Written
 * only by {@link ChatAttachAlert}: its inputs each by their one owner, the rest by one computation before every frame
 * the sheet draws; readers never compute geometry of their own. {@link #generation} changes whenever a value does.
 */
public final class AttachSheetMetrics {

    /** Changes whenever any value below changed in a computation. */
    public int generation;

    /** The first item's top of the current [0] and the next [1] layout in the container, before the status bar inset. */
    public final int[] itemTop = new int[2];

    public int windowHeight;
    public int containerWidth, containerHeight;
    public int insetTop, insetBottom;
    /** The sheet's body, between its shadow paddings. */
    public int columnLeft, columnRight;

    /** How far above the first item the sheet's body starts: the handle's room, the half state's title, the caption above. */
    public float headerOffset;
    /** The body's edge over each layout where its list is now, before the header pins it. */
    public final float[] restTop = new float[2];

    /** 0 in the half state .. 1 pinned under the header (the body's edge at the container's top): the one header animator. */
    public float pin;
    /**
     * A tab switch runs (not the preview's slide): its fade 0..1, its dip 0..1, where its edge path starts (the edge
     * before the header's pin) and where the edge was drawn when it started.
     */
    public boolean switching;
    public float switchFade, switchDip, switchFromTop, switchFromEdge;
    /** The preview's slide runs: its progress from the current layout's top to the next one's. */
    public boolean sliding;
    public float slide;
    /** How far the body rose above its rest in the open spring (>= 0). */
    public float openOvershoot;
    /** THE body's edge, everything applied: the one top of the background, the layouts, the header and the fades. */
    public float sheetTop;
    /** How round the top corners are, 1 .. 0 when the sheet is pinned at the top of the screen. */
    public float round;
    public int backgroundColor;
    public boolean backgroundOpaque;

    /** The caption above the media: its glass, empty for none, and its alpha. */
    public final RectF topPanel = new RectF();
    public float topPanelAlpha;
    /** The union of the shown bottom panels' glass (the tabs, the caption, the send button, a bot's button), keyboard shift applied. */
    public final RectF bottomPanel = new RectF();
    public float bottomPanelAlpha;
    /** The header row's height, from the sheet's window (see ChatAttachAlert.readHeaderRowHeight). */
    public int headerRowHeight;
    /** Where the header's row is: never above the sheet's edge, docked under the status bar. */
    public float headerRowTop;
    /** The fade under the header: its bottom (7 dp glass gap and 5.33 dp under a caption above, as the simple screens) and alpha. */
    public float topFadeBottom, topFadeAlpha;
    /** The fade behind the bottom panels: its top (9 dp above their glass) and alpha, 0 without a panel. */
    public float bottomFadeTop, bottomFadeAlpha;

    private float[] values = new float[48];
    private float[] lastValues = new float[48];
    private int valueCount;
    private int lastCount = -1;
    private Object lastCurrent, lastNext;

    /** Starts a computation: the values written until {@link #commit} are compared with the last ones. */
    void begin() {
        valueCount = 0;
    }

    /** Ends a computation; the layouts shown now are part of it. True when anything changed (a new generation). */
    boolean commit(Object current, Object next) {
        put(itemTop[0]);
        put(itemTop[1]);
        put(windowHeight);
        put(containerWidth);
        put(containerHeight);
        put(insetTop);
        put(insetBottom);
        put(columnLeft);
        put(columnRight);
        put(headerOffset);
        put(restTop[0]);
        put(restTop[1]);
        put(pin);
        put(switching ? 1 : 0);
        put(switchFade);
        put(switchDip);
        put(switchFromTop);
        put(switchFromEdge);
        put(sliding ? 1 : 0);
        put(slide);
        put(openOvershoot);
        put(sheetTop);
        put(round);
        put(backgroundColor >>> 16);
        put(backgroundColor & 0xFFFF);
        put(backgroundOpaque ? 1 : 0);
        put(topPanel.left);
        put(topPanel.top);
        put(topPanel.right);
        put(topPanel.bottom);
        put(topPanelAlpha);
        put(bottomPanel.left);
        put(bottomPanel.top);
        put(bottomPanel.right);
        put(bottomPanel.bottom);
        put(bottomPanelAlpha);
        put(headerRowHeight);
        put(headerRowTop);
        put(topFadeBottom);
        put(topFadeAlpha);
        put(bottomFadeTop);
        put(bottomFadeAlpha);
        boolean changed = current != lastCurrent || next != lastNext || valueCount != lastCount;
        if (!changed) {
            for (int i = 0; i < valueCount; i++) {
                if (Float.compare(values[i], lastValues[i]) != 0) {
                    changed = true;
                    break;
                }
            }
        }
        final float[] swap = lastValues;
        lastValues = values;
        values = swap;
        lastCount = valueCount;
        lastCurrent = current;
        lastNext = next;
        if (changed) {
            generation++;
        }
        return changed;
    }

    /** A value that is not a field but changes the frame (a layout's translation): part of the comparison. */
    void put(float value) {
        if (valueCount == values.length) {
            values = Arrays.copyOf(values, valueCount * 2);
            lastValues = Arrays.copyOf(lastValues, valueCount * 2);
        }
        values[valueCount++] = value;
    }

    static float lerp(float a, float b, float f) {
        return a + (b - a) * f;
    }
}
