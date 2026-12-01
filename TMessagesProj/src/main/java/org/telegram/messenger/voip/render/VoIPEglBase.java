/*
 *  Copyright 2015 The WebRTC project authors. All Rights Reserved.
 *
 *  Use of this source code is governed by a BSD-style license
 *  that can be found in the LICENSE file in the root of the source
 *  tree. An additional intellectual property rights grant can be found
 *  in the file PATENTS.  All contributing project authors may
 *  be found in the AUTHORS file in the root of the source tree.
 */

package org.telegram.messenger.voip.render;

import android.graphics.SurfaceTexture;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLExt;
import android.opengl.EGLSurface;
import android.opengl.GLException;
import android.view.Surface;

import androidx.annotation.Nullable;

import org.webrtc.EglBase;
import org.webrtc.EglBase14;
import org.webrtc.Logging;

/**
 * An EGL 1.4 {@link EglBase} (WebRTC's EglBase14Impl) with a second, "background" window surface on the same context:
 * the call renderers draw the blurred background behind the video into it from the same frame.
 */
@SuppressWarnings("ReferenceEquality") // We want to compare to EGL14 constants.
public class VoIPEglBase implements EglBase14 {
    private static final String TAG = "VoIPEglBase";

    private EGLContext eglContext;
    @Nullable
    private EGLConfig eglConfig;
    private EGLDisplay eglDisplay;
    private EGLSurface eglSurface = EGL14.EGL_NO_SURFACE;
    private EGLSurface eglSurfaceBackground = EGL14.EGL_NO_SURFACE;

    public static class Context implements EglBase14.Context {
        private final EGLContext egl14Context;

        public Context(EGLContext eglContext) {
            this.egl14Context = eglContext;
        }

        @Override
        public EGLContext getRawContext() {
            return egl14Context;
        }

        @Override
        public long getNativeEglContext() {
            return egl14Context.getNativeHandle();
        }
    }

    /** A context sharing data with {@code sharedContext} (an EGL 1.4 one, or null for a root context). */
    public static VoIPEglBase create(@Nullable EglBase.Context sharedContext, int[] configAttributes) {
        if (sharedContext != null && !(sharedContext instanceof EglBase14.Context)) {
            throw new IllegalArgumentException("Only an EGL 1.4 context can be shared");
        }
        return new VoIPEglBase(sharedContext == null ? null : ((EglBase14.Context) sharedContext).getRawContext(), configAttributes);
    }

    public VoIPEglBase(@Nullable EGLContext sharedContext, int[] configAttributes) {
        eglDisplay = getEglDisplay();
        eglConfig = getEglConfig(eglDisplay, configAttributes);
        final int openGlesVersion = getOpenGlesVersionFromConfig(configAttributes);
        Logging.d(TAG, "Using OpenGL ES version " + openGlesVersion);
        eglContext = createEglContext(sharedContext, eglDisplay, eglConfig, openGlesVersion);
    }

    @Override
    public void createSurface(Surface surface) {
        createSurfaceInternal(surface, false);
    }

    @Override
    public void createSurface(SurfaceTexture surfaceTexture) {
        createSurfaceInternal(surfaceTexture, false);
    }

    public void createBackgroundSurface(SurfaceTexture surface) {
        createSurfaceInternal(surface, true);
    }

    private void createSurfaceInternal(Object surface, boolean background) {
        if (!(surface instanceof Surface) && !(surface instanceof SurfaceTexture)) {
            throw new IllegalStateException("Input must be either a Surface or SurfaceTexture");
        }
        checkIsNotReleased();
        if ((background ? eglSurfaceBackground : eglSurface) != EGL14.EGL_NO_SURFACE) {
            throw new RuntimeException("Already has an EGLSurface");
        }
        int[] surfaceAttribs = {EGL14.EGL_NONE};
        EGLSurface created = EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, surface, surfaceAttribs, 0);
        if (created == EGL14.EGL_NO_SURFACE) {
            throw new RuntimeException("Failed to create window surface: 0x" + Integer.toHexString(EGL14.eglGetError()));
        }
        if (background) {
            eglSurfaceBackground = created;
        } else {
            eglSurface = created;
        }
    }

    @Override
    public void createDummyPbufferSurface() {
        createPbufferSurface(1, 1);
    }

    @Override
    public void createPbufferSurface(int width, int height) {
        checkIsNotReleased();
        if (eglSurface != EGL14.EGL_NO_SURFACE) {
            throw new RuntimeException("Already has an EGLSurface");
        }
        int[] surfaceAttribs = {EGL14.EGL_WIDTH, width, EGL14.EGL_HEIGHT, height, EGL14.EGL_NONE};
        eglSurface = EGL14.eglCreatePbufferSurface(eglDisplay, eglConfig, surfaceAttribs, 0);
        if (eglSurface == EGL14.EGL_NO_SURFACE) {
            throw new RuntimeException("Failed to create pixel buffer surface with size " + width + "x" + height + ": 0x" + Integer.toHexString(EGL14.eglGetError()));
        }
    }

    @Override
    public Context getEglBaseContext() {
        return new Context(eglContext);
    }

    @Override
    public boolean hasSurface() {
        return eglSurface != EGL14.EGL_NO_SURFACE;
    }

    public boolean hasBackgroundSurface() {
        return eglSurfaceBackground != EGL14.EGL_NO_SURFACE;
    }

    @Override
    public int surfaceWidth() {
        final int[] widthArray = new int[1];
        EGL14.eglQuerySurface(eglDisplay, eglSurface, EGL14.EGL_WIDTH, widthArray, 0);
        return widthArray[0];
    }

    @Override
    public int surfaceHeight() {
        final int[] heightArray = new int[1];
        EGL14.eglQuerySurface(eglDisplay, eglSurface, EGL14.EGL_HEIGHT, heightArray, 0);
        return heightArray[0];
    }

    @Override
    public void releaseSurface() {
        releaseSurface(false);
    }

    public void releaseSurface(boolean background) {
        if (background) {
            if (eglSurfaceBackground != EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroySurface(eglDisplay, eglSurfaceBackground);
                eglSurfaceBackground = EGL14.EGL_NO_SURFACE;
            }
        } else {
            if (eglSurface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroySurface(eglDisplay, eglSurface);
                eglSurface = EGL14.EGL_NO_SURFACE;
            }
        }
    }

    private void checkIsNotReleased() {
        if (eglDisplay == EGL14.EGL_NO_DISPLAY || eglContext == EGL14.EGL_NO_CONTEXT || eglConfig == null) {
            throw new RuntimeException("This object has been released");
        }
    }

    @Override
    public void release() {
        checkIsNotReleased();
        releaseSurface(false);
        releaseSurface(true);
        detachCurrent();
        synchronized (EglBase.lock) {
            EGL14.eglDestroyContext(eglDisplay, eglContext);
        }
        EGL14.eglReleaseThread();
        EGL14.eglTerminate(eglDisplay);
        eglContext = EGL14.EGL_NO_CONTEXT;
        eglDisplay = EGL14.EGL_NO_DISPLAY;
        eglConfig = null;
    }

    @Override
    public void makeCurrent() {
        makeCurrent(eglSurface);
    }

    public void makeBackgroundCurrent() {
        makeCurrent(eglSurfaceBackground);
    }

    private void makeCurrent(EGLSurface surface) {
        checkIsNotReleased();
        if (surface == EGL14.EGL_NO_SURFACE) {
            throw new RuntimeException("No EGLSurface - can't make current");
        }
        synchronized (EglBase.lock) {
            if (!EGL14.eglMakeCurrent(eglDisplay, surface, surface, eglContext)) {
                throw new RuntimeException("eglMakeCurrent failed: 0x" + Integer.toHexString(EGL14.eglGetError()));
            }
        }
    }

    @Override
    public void detachCurrent() {
        synchronized (EglBase.lock) {
            if (!EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)) {
                throw new RuntimeException("eglDetachCurrent failed: 0x" + Integer.toHexString(EGL14.eglGetError()));
            }
        }
    }

    @Override
    public void swapBuffers() {
        swapBuffers(false);
    }

    @Override
    public void swapBuffers(long timeStampNs) {
        swapBuffers(timeStampNs, false);
    }

    public void swapBuffers(boolean background) {
        checkIsNotReleased();
        EGLSurface surface = background ? eglSurfaceBackground : eglSurface;
        if (surface == EGL14.EGL_NO_SURFACE) {
            throw new RuntimeException("No EGLSurface - can't swap buffers");
        }
        synchronized (EglBase.lock) {
            EGL14.eglSwapBuffers(eglDisplay, surface);
        }
    }

    public void swapBuffers(long timeStampNs, boolean background) {
        checkIsNotReleased();
        EGLSurface surface = background ? eglSurfaceBackground : eglSurface;
        if (surface == EGL14.EGL_NO_SURFACE) {
            throw new RuntimeException("No EGLSurface - can't swap buffers");
        }
        synchronized (EglBase.lock) {
            // https://android.googlesource.com/platform/frameworks/native/+/tools_r22.2/opengl/specs/EGL_ANDROID_presentation_time.txt
            EGLExt.eglPresentationTimeANDROID(eglDisplay, surface, timeStampNs);
            EGL14.eglSwapBuffers(eglDisplay, surface);
        }
    }

    // EglBase.getOpenGlesVersionFromConfig is package-private
    private static int getOpenGlesVersionFromConfig(int[] configAttributes) {
        for (int i = 0; i < configAttributes.length - 1; ++i) {
            if (configAttributes[i] == EGL14.EGL_RENDERABLE_TYPE) {
                switch (configAttributes[i + 1]) {
                    case EglBase.EGL_OPENGL_ES2_BIT:
                        return 2;
                    case EglBase.EGL_OPENGL_ES3_BIT:
                        return 3;
                    default:
                        return 1;
                }
            }
        }
        return 1;
    }

    private static EGLDisplay getEglDisplay() {
        EGLDisplay eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        if (eglDisplay == EGL14.EGL_NO_DISPLAY) {
            throw new GLException(EGL14.eglGetError(), "Unable to get EGL14 display: 0x" + Integer.toHexString(EGL14.eglGetError()));
        }
        int[] version = new int[2];
        if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
            throw new GLException(EGL14.eglGetError(), "Unable to initialize EGL14: 0x" + Integer.toHexString(EGL14.eglGetError()));
        }
        return eglDisplay;
    }

    private static EGLConfig getEglConfig(EGLDisplay eglDisplay, int[] configAttributes) {
        EGLConfig[] configs = new EGLConfig[1];
        int[] numConfigs = new int[1];
        if (!EGL14.eglChooseConfig(eglDisplay, configAttributes, 0, configs, 0, configs.length, numConfigs, 0)) {
            throw new GLException(EGL14.eglGetError(), "eglChooseConfig failed: 0x" + Integer.toHexString(EGL14.eglGetError()));
        }
        if (numConfigs[0] <= 0) {
            throw new RuntimeException("Unable to find any matching EGL config");
        }
        final EGLConfig eglConfig = configs[0];
        if (eglConfig == null) {
            throw new RuntimeException("eglChooseConfig returned null");
        }
        return eglConfig;
    }

    private static EGLContext createEglContext(@Nullable EGLContext sharedContext, EGLDisplay eglDisplay, EGLConfig eglConfig, int openGlesVersion) {
        if (sharedContext != null && sharedContext == EGL14.EGL_NO_CONTEXT) {
            throw new RuntimeException("Invalid sharedContext");
        }
        int[] contextAttributes = {EGL14.EGL_CONTEXT_CLIENT_VERSION, openGlesVersion, EGL14.EGL_NONE};
        EGLContext rootContext = sharedContext == null ? EGL14.EGL_NO_CONTEXT : sharedContext;
        final EGLContext eglContext;
        synchronized (EglBase.lock) {
            eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, rootContext, contextAttributes, 0);
        }
        if (eglContext == EGL14.EGL_NO_CONTEXT) {
            throw new GLException(EGL14.eglGetError(), "Failed to create EGL context: 0x" + Integer.toHexString(EGL14.eglGetError()));
        }
        return eglContext;
    }
}
