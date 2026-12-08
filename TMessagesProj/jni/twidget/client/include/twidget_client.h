// The C ABI of twidget_client (jni/twidget/client): what the client process runs of the widget engine's code, in
// the client's Rust bundle (libtgrust.a). twidget-client.cpp is its only caller and keeps JNI.
#pragma once

#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

// widget-sandbox's gesture policy: one arbiter per player, numbered (> 0); an id that names no arbiter answers as
// for no press. A verdict crosses as bits: owner (0-1), gesture (2-4), cancel (5), the bubble's action + 1 (6-8),
// the widget's event + 1 (9-10), edge (11); -1 for no press. Times in ms on one clock, positions in CSS px from the
// widget's leading edge and top; flags are non-zero for true.
int64_t twc_arbiter_create(void);
void twc_arbiter_destroy(int64_t id);
int32_t twc_arbiter_down(int64_t id, double t, double x, double y, int32_t claim_x, int32_t claim_y, int32_t hold,
                         int32_t mouse, int32_t button);
int32_t twc_arbiter_move(int64_t id, double t, double x, double y);
int32_t twc_arbiter_tick(int64_t id, double t);
int32_t twc_arbiter_up(int64_t id, double t, double x, double y);
void twc_arbiter_cancel(int64_t id);
// When the press becomes a hold; -1 for none.
double twc_arbiter_hold_deadline(int64_t id);

// twidget's CPU filter pass: a FilterPush's filters (display_list.h's Filter: kind, amount, x, y, ARGB, as `count`
// entries of parallel arrays) over `height` rows of `width` premultiplied R, G, B, A pixels `stride` bytes apart, in
// place; `scale` px per CSS px. `pixels` holds `stride * height` bytes. Returns 0 when the memory for the pass was
// not there (the pixels as they were), else 1.
int32_t twc_filter_pixels(uint8_t *pixels, int32_t width, int32_t height, size_t stride, const int32_t *kinds,
                          const float *amounts, const float *xs, const float *ys, const int32_t *colors, size_t count,
                          float scale);

#ifdef __cplusplus
}
#endif
