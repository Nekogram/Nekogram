package org.telegram.ui.Components;

/** A view that reports its own invalidations, so a copy of it drawn elsewhere can be redrawn. */
public interface IViewWithInvalidateCallback {
    void listenInvalidate(Runnable callback);
}
