/*
 * Ported from hls.js v1.7.3, src/utils/ewma.ts and src/utils/ewma-bandwidth-estimator.ts.
 *
 * Copyright (c) 2017 Dailymotion (http://www.dailymotion.com)
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use
 * this file except in compliance with the License. You may obtain a copy of the
 * License at http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed
 * under the License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR
 * CONDITIONS OF ANY KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations under the License.
 */

package org.telegram.messenger.broadcast;

/**
 * Bandwidth estimate as the minimum of a fast and a slow exponentially weighted
 * moving average, plus a time-to-first-byte estimate. Unlike hls.js, a broadcast
 * segment is one sample of weight 1 with a flat 50 ms floor: weighting by load
 * time would give a small part answered within its round trip almost no weight.
 */
public final class EwmaBandwidthEstimator {

    public static final double FAST_HALF_LIFE = 3;
    public static final double SLOW_HALF_LIFE = 9;
    public static final double DEFAULT_ESTIMATE_BPS = 500_000;
    private static final double DEFAULT_TTFB_MS = 100;
    private static final double MIN_WEIGHT = 0.001;
    private static final double MIN_DELAY_MS = 50;

    static final class Ewma {
        final double halfLife;
        private final double alpha;
        private double estimate;
        private double totalWeight;

        Ewma(double halfLife) {
            this.halfLife = halfLife;
            this.alpha = halfLife != 0 ? Math.exp(Math.log(0.5) / halfLife) : 0;
        }

        void sample(double weight, double value) {
            final double adjAlpha = Math.pow(alpha, weight);
            estimate = value * (1 - adjAlpha) + adjAlpha * estimate;
            totalWeight += weight;
        }

        double getTotalWeight() {
            return totalWeight;
        }

        double getEstimate() {
            if (alpha != 0) {
                final double zeroFactor = 1 - Math.pow(alpha, totalWeight);
                if (zeroFactor != 0) {
                    return estimate / zeroFactor;
                }
            }
            return estimate;
        }
    }

    private final double defaultEstimate;
    private final Ewma slow = new Ewma(SLOW_HALF_LIFE);
    private final Ewma fast = new Ewma(FAST_HALF_LIFE);
    private final Ewma ttfb = new Ewma(SLOW_HALF_LIFE);

    public EwmaBandwidthEstimator(double defaultEstimate) {
        this.defaultEstimate = defaultEstimate;
    }

    /** One loaded segment: its bytes over the time the link was busy with it. */
    public void sample(double durationMs, long numBytes) {
        if (numBytes <= 0) {
            return;
        }
        final double durationS = Math.max(durationMs, MIN_DELAY_MS) / 1000.0;
        final double bandwidthBps = 8.0 * numBytes / durationS;
        fast.sample(1, bandwidthBps);
        slow.sample(1, bandwidthBps);
    }

    public void sampleTTFB(double ttfbMs) {
        // weight is a frequency curve applied to the TTFB in seconds: longer times
        // weigh less, with expected input under one second
        final double seconds = ttfbMs / 1000.0;
        final double weight = Math.sqrt(2) * Math.exp(-Math.pow(seconds, 2) / 2);
        ttfb.sample(weight, Math.max(ttfbMs, 5));
    }

    public boolean canEstimate() {
        return fast.getTotalWeight() >= MIN_WEIGHT;
    }

    /** Bits per second. */
    public double getEstimate() {
        if (canEstimate()) {
            // adapts down quickly, up slowly
            return Math.min(fast.getEstimate(), slow.getEstimate());
        }
        return defaultEstimate;
    }

    public double getEstimateTTFB() {
        if (ttfb.getTotalWeight() >= MIN_WEIGHT) {
            return ttfb.getEstimate();
        }
        return DEFAULT_TTFB_MS;
    }
}
