package org.telegram.utils.recorder.round;

import org.telegram.utils.roundvideo.RoundVideoDualLayout;
import org.telegram.utils.roundvideo.RoundVideoShapes;

/** How the recording is shown, as the UI sets it; read by the GL thread for each recorded frame. */
final class RoundVideoDisplayState {

    /** Both cameras are shown, the second in the picture-in-picture window. */
    static final int DUAL = 1;
    /** The camera that is not the active one is shown as the main picture. */
    static final int SWAPPED = 2;

    volatile int shape = RoundVideoShapes.CIRCLE;
    /** {@link #DUAL} and {@link #SWAPPED}: one field, so a frame never sees one of them changed without the other. */
    volatile int layout;
    volatile int corner = RoundVideoDualLayout.TOP_RIGHT;
    /** The window follows the finger at {@link #pipX}, {@link #pipY}, in parts of the round's side. */
    volatile boolean dragging;
    volatile float pipX, pipY;
}
