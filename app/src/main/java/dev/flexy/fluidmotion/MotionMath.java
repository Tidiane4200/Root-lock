package dev.flexy.fluidmotion;

final class MotionMath {
    private MotionMath() {
    }

    static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    /**
     * Advances an animation state [x, v] toward target (0f or 1f) under the selected model.
     * Returns true if still moving, false if settled.
     */
    static boolean step(
            int model,
            long elapsedNs,
            long delayNs,
            long durationNs,
            float stiffness,
            float dampingCoeff,
            int bounce,
            float[] xv,
            float target,
            float dt
    ) {
        if (model == Settings.MODEL_SPRING) {
            if (elapsedNs >= delayNs && dt > 0.0f) {
                // Sub-step semi-implicit Euler for unconditional numerical stability up to k=1200
                int steps = dt > 0.010f ? 4 : 2;
                float h = dt / steps;
                float x = xv[0];
                float v = xv[1];
                for (int i = 0; i < steps; i++) {
                    float a = (stiffness * (target - x)) - (dampingCoeff * v);
                    v += a * h;
                    x += v * h;
                }
                xv[0] = x;
                xv[1] = v;
            }
            return Math.abs(target - xv[0]) > 0.001f || Math.abs(xv[1]) > 0.01f;
        }

        // Time-based models: Cubic Bézier, Decelerate, Overshoot
        if (elapsedNs < delayNs) {
            return true;
        }
        float dur = Math.max(1_000_000.0f, (float) durationNs);
        float t = clamp((elapsedNs - delayNs) / dur, 0.0f, 1.0f);
        float eased = evalCurve(model, t, bounce, stiffness);
        xv[0] = target >= 0.5f ? eased : (1.0f - eased);
        xv[1] = 0.0f;
        return t < 1.0f;
    }

    static float evalCurve(int model, float t, int bounce, float stiffness) {
        t = clamp(t, 0.0f, 1.0f);
        if (t <= 0.0f) return 0.0f;
        if (t >= 1.0f) return 1.0f;
        switch (model) {
            case Settings.MODEL_CUBIC_BEZIER: {
                float b = clamp(bounce / 100.0f, 0.0f, 1.0f);
                if (b <= 0.02f) {
                    // Silky One UI / Material Emphasized Decelerate curve
                    return solveCubicBezier(t, 0.16f, 0.84f, 0.22f, 1.0f);
                }
                // Expressive cubic curve with soft overshoot controlled by bounce
                float y2 = 1.0f + (b * 0.45f);
                return solveCubicBezier(t, 0.20f, 0.88f, 0.28f, y2);
            }
            case Settings.MODEL_DECELERATE: {
                float power = clamp(2.0f + (stiffness / 550.0f), 1.8f, 4.2f);
                return 1.0f - (float) Math.pow(1.0f - t, power);
            }
            case Settings.MODEL_OVERSHOOT: {
                float tension = 0.55f + (clamp(bounce / 100.0f, 0.0f, 1.0f) * 2.6f);
                float u = t - 1.0f;
                return (u * u * (((tension + 1.0f) * u) + tension)) + 1.0f;
            }
            default:
                return t;
        }
    }

    /**
     * Evaluates a 1D cubic Bézier easing curve with P0=(0,0), P1=(x1,y1), P2=(x2,y2), P3=(1,1).
     */
    static float solveCubicBezier(float x, float x1, float y1, float x2, float y2) {
        float u = x;
        for (int i = 0; i < 6; i++) {
            float bx = bezier(u, x1, x2) - x;
            if (Math.abs(bx) < 1e-4f) {
                break;
            }
            float d = bezierDeriv(u, x1, x2);
            if (Math.abs(d) < 1e-5f) {
                break;
            }
            u = clamp(u - (bx / d), 0.0f, 1.0f);
        }
        // Bisection refinement if Newton missed
        float lo = 0.0f;
        float hi = 1.0f;
        if (Math.abs(bezier(u, x1, x2) - x) > 2e-3f) {
            u = x;
            for (int i = 0; i < 12; i++) {
                float bx = bezier(u, x1, x2);
                if (bx < x) {
                    lo = u;
                } else {
                    hi = u;
                }
                u = 0.5f * (lo + hi);
            }
        }
        return bezier(u, y1, y2);
    }

    private static float bezier(float u, float p1, float p2) {
        float inv = 1.0f - u;
        return (3.0f * inv * inv * u * p1)
                + (3.0f * inv * u * u * p2)
                + (u * u * u);
    }

    private static float bezierDeriv(float u, float p1, float p2) {
        float inv = 1.0f - u;
        return (3.0f * inv * inv * p1)
                + (6.0f * inv * u * (p2 - p1))
                + (3.0f * u * u * (1.0f - p2));
    }

    /**
     * Computes a normalized stagger rank [0..10] for an element at (cx, cy) inside (left, top, w, h).
     */
    static float computeOrderRank(
            int order,
            int origin,
            float cx,
            float cy,
            float left,
            float top,
            float w,
            float h
    ) {
        float safeW = Math.max(1.0f, w);
        float safeH = Math.max(1.0f, h);
        float nx = clamp((cx - left) / safeW, 0.0f, 1.0f);
        float ny = clamp((cy - top) / safeH, 0.0f, 1.0f);

        switch (order) {
            case Settings.ORDER_SIMULTANEOUS:
                return 0.0f;
            case Settings.ORDER_COLUMN: {
                float v = (origin == Settings.ORIGIN_RIGHT) ? (1.0f - nx) : nx;
                return v * 6.0f;
            }
            case Settings.ORDER_DIAGONAL: {
                float dx = (origin == Settings.ORIGIN_RIGHT) ? (1.0f - nx) : nx;
                float dy = (origin == Settings.ORIGIN_BOTTOM) ? (1.0f - ny) : ny;
                return (dx + dy) * 4.5f;
            }
            case Settings.ORDER_RADIAL: {
                float ox = 0.5f;
                float oy = (origin == Settings.ORIGIN_RADIAL_FINGERPRINT) ? 0.88f : 0.5f;
                float dist = (float) Math.hypot(nx - ox, (ny - oy) * (safeH / safeW));
                float maxDist = (float) Math.hypot(0.5f, Math.max(oy, 1.0f - oy) * (safeH / safeW));
                float norm = clamp(dist / Math.max(0.01f, maxDist), 0.0f, 1.0f);
                // Edges -> Center starts outer icons first; radial from center/fingerprint radiates outward
                if (origin == Settings.ORIGIN_EDGES) {
                    norm = 1.0f - norm;
                }
                return norm * 8.0f;
            }
            case Settings.ORDER_ROW:
            default: {
                float v = (origin == Settings.ORIGIN_BOTTOM || origin == Settings.ORIGIN_RADIAL_FINGERPRINT)
                        ? (1.0f - ny) : ny;
                return v * 9.0f;
            }
        }
    }

    /**
     * Computes initial pixel translation [dx, dy] when progress=0 for an element at (cx, cy).
     * Combines directional/radial origin impulse with user-specified tx/ty dp offsets.
     */
    static void computeOriginOffset(
            int origin,
            float cx,
            float cy,
            float rootLeft,
            float rootTop,
            float rootW,
            float rootH,
            float userTxPx,
            float userTyPx,
            float density,
            float[] outDxDy
    ) {
        float dx = userTxPx;
        float dy = userTyPx;
        float safeW = Math.max(1.0f, rootW);
        float safeH = Math.max(1.0f, rootH);
        float rcx = rootLeft + (safeW * 0.5f);
        float rcy = rootTop + (safeH * 0.5f);

        switch (origin) {
            case Settings.ORIGIN_TOP:
                // Default top pull if user didn't already override with a large Y offset
                if (Math.abs(userTyPx) < 1.0f && Math.abs(userTxPx) < 1.0f) {
                    dy -= 24.0f * density;
                }
                break;
            case Settings.ORIGIN_BOTTOM:
                if (Math.abs(userTyPx) < 1.0f) {
                    dy += 44.0f * density;
                }
                break;
            case Settings.ORIGIN_LEFT:
                if (Math.abs(userTxPx) < 1.0f) {
                    dx -= 56.0f * density;
                }
                break;
            case Settings.ORIGIN_RIGHT:
                if (Math.abs(userTxPx) < 1.0f) {
                    dx += 56.0f * density;
                }
                break;
            case Settings.ORIGIN_EDGES: {
                // iOS Springboard style: elements start displaced outward toward the nearest edge
                float nx = (cx - rcx) / (safeW * 0.5f);
                float ny = (cy - rcy) / (safeH * 0.5f);
                dx += nx * safeW * 0.28f;
                dy += ny * safeH * 0.20f;
                break;
            }
            case Settings.ORIGIN_RADIAL_CENTER: {
                float nx = (cx - rcx) / (safeW * 0.5f);
                float ny = (cy - rcy) / (safeH * 0.5f);
                dx -= nx * 24.0f * density;
                dy -= ny * 24.0f * density;
                break;
            }
            case Settings.ORIGIN_RADIAL_FINGERPRINT: {
                float fx = rcx;
                float fy = rootTop + (safeH * 0.88f);
                float vx = cx - fx;
                float vy = cy - fy;
                float dist = Math.max(1.0f, (float) Math.hypot(vx, vy));
                // Pull slightly toward fingerprint sensor at start so they burst outward
                float pull = Math.min(dist * 0.22f, 64.0f * density);
                dx -= (vx / dist) * pull;
                dy -= (vy / dist) * pull;
                break;
            }
            default:
                break;
        }
        outDxDy[0] = dx;
        outDxDy[1] = dy;
    }

    static float computeRotationSign(int origin, float cx, float rootCx) {
        switch (origin) {
            case Settings.ORIGIN_LEFT:
                return -1.0f;
            case Settings.ORIGIN_RIGHT:
                return 1.0f;
            case Settings.ORIGIN_EDGES:
            case Settings.ORIGIN_RADIAL_CENTER:
            case Settings.ORIGIN_RADIAL_FINGERPRINT:
                return cx < rootCx ? -1.0f : 1.0f;
            default:
                return 1.0f;
        }
    }

    static float computeAlpha(float progress, float startAlphaFrac, float fadeSpeed) {
        float f = clamp(progress * fadeSpeed, 0.0f, 1.0f);
        return clamp(startAlphaFrac + ((1.0f - startAlphaFrac) * f), 0.0f, 1.0f);
    }
}
