package org.telegram.utils.twidget;

/**
 * A session's way back from the isolated engine to the client (WidgetSandboxBackend there): what it paints with and
 * what it asks. Calls are synchronous, so frames keep their order and the engine waits for a slow painter as it does
 * in-process; all but {@link #state}, the frame clock's flags, which the engine sends without waiting (several a
 * frame, from the thread that also answers the widget's layout queries). Everything here comes from untrusted code:
 * the client checks it as it would a message from the network.
 */
interface IWidgetEngineCallback {
    /**
     * A font the client paints with (WidgetSandboxBackend#createFont); its metrics as createFont answers them, so that
     * layout and painting agree.
     */
    float[] defineFont(int id, in byte[] families, float size, int weight, boolean italic, in byte[] features);
    /**
     * The width of `text` in a font, CSS px, for an engine that cannot make the font itself: MIUI's Typeface reads
     * Settings, which an isolated process may not (WidgetEngineBackend#textWidth).
     */
    float textWidth(int id, in byte[] text);
    void deleteFont(int id);
    /**
     * An image the engine decoded from a data: URL (WidgetSandboxBackend#loadImage): premultiplied ARGB_8888 pixels,
     * width × height × 4 bytes (null when they came in parts). Never a parcelled Bitmap, whose ashmem size the sender
     * declares.
     */
    void defineImage(int id, int width, int height, in byte[] pixels);

    /** A part of the next call's large argument, which then comes as null (WidgetEngineBackend#large). */
    void part(in byte[] value);

    void record(in byte[] list, in byte[] composition, double clock, int width, int height, float density,
            float layoutMs, int passes, int builds);
    void recordLayer(int index, int version, in byte[] list);
    void selectableText(in byte[] runs);
    void signal(int kind, in byte[] message);
    /**
     * What the engine's work changed for the client's frame clock (WidgetSandboxSession#onWorkerState): `bits` 1 the
     * widget wants an animation frame, 2 the document changed, 4 a tick was handled, 8 the next tick is due in `delay`
     * ms (0 every frame, below 0 never). One call for a piece of work; one-way calls to a session come in order.
     */
    oneway void state(int bits, float delay);
    void canvasRun(int id, int width, int height, in int[] ops);
    byte[] canvasRead(int id, int x, int y, int width, int height);
    void canvasRelease(int id);
}
