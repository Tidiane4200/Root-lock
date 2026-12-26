package dev.flexy.todayflow;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

final class TodayFlowHook {
    private static final String CLS_WORKSPACE_RV =
            "com.honeyspace.ui.honeypots.workspace.presentation.WorkspaceFastRecyclerView";

    private static float downX = 0f;
    private static float downY = 0f;
    private static boolean trackingPageZero = false;
    private static boolean launchedThisGesture = false;
    private static long lastLaunchMs = 0L;

    static void install(ClassLoader cl) {
        Class<?> wsCls = XposedHelpers.findClassIfExists(CLS_WORKSPACE_RV, cl);
        if (wsCls == null) {
            XposedBridge.log("TodayFlow: WorkspaceFastRecyclerView not found");
            return;
        }

        try {
            XposedHelpers.findAndHookMethod(ViewGroup.class, "dispatchTouchEvent", MotionEvent.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (!wsCls.isInstance(param.thisObject)) return;
                        ViewGroup rv = (ViewGroup) param.thisObject;
                        MotionEvent ev = (MotionEvent) param.args[0];
                        if (ev == null) return;
                        handleWorkspaceTouch(rv, ev);
                    } catch (Throwable ignored) {
                    }
                }
            });
            XposedBridge.log("TodayFlow: hooked WorkspaceFastRecyclerView touch");
        } catch (Throwable t) {
            XposedBridge.log("TodayFlow: hook failed: " + t);
        }
    }

    private static void handleWorkspaceTouch(ViewGroup rv, MotionEvent ev) {
        Context ctx = rv.getContext();
        if (ctx == null) return;
        Settings cfg = RemoteSettings.get(ctx);
        if (!cfg.enabled) {
            trackingPageZero = false;
            return;
        }

        // Ignore when launcher is zoomed out in Edit/Overview mode
        if (rv.getScaleX() < 0.96f || rv.getScaleY() < 0.96f) {
            trackingPageZero = false;
            return;
        }

        int action = ev.getActionMasked();
        float density = ctx.getResources().getDisplayMetrics().density;

        if (action == MotionEvent.ACTION_DOWN) {
            launchedThisGesture = false;
            trackingPageZero = isOnLeftmostPage(rv);
            downX = ev.getRawX();
            downY = ev.getRawY();
            return;
        }

        if (!trackingPageZero || launchedThisGesture) return;

        if (action == MotionEvent.ACTION_MOVE) {
            float dx = ev.getRawX() - downX;
            float dy = Math.abs(ev.getRawY() - downY);
            float threshold = cfg.swipeDp * density;

            // Cancel if user swiped left (to page 1) or vertically (drawer/shade)
            if (dx < -14f * density || dy > threshold * 0.95f) {
                trackingPageZero = false;
                return;
            }

            if (dx >= threshold && dx > dy * 1.4f) {
                long now = SystemClock.uptimeMillis();
                if (now - lastLaunchMs < 850L) return;
                lastLaunchMs = now;
                launchedThisGesture = true;
                trackingPageZero = false;

                if (cfg.haptic) {
                    try {
                        rv.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    } catch (Throwable ignored) {
                    }
                }
                launchTodayView(ctx);
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            trackingPageZero = false;
            launchedThisGesture = false;
        }
    }

    private static boolean isOnLeftmostPage(ViewGroup rv) {
        int count = rv.getChildCount();
        if (count <= 0) return false;
        int scrollX = rv.getScrollX();
        int minScroll = Integer.MAX_VALUE;
        try {
            Object arr = XposedHelpers.getObjectField(rv, "pageScrolls");
            if (arr instanceof int[]) {
                int[] ps = (int[]) arr;
                for (int i = 0; i < Math.min(ps.length, count); i++) {
                    if (ps[i] < minScroll) minScroll = ps[i];
                }
            }
        } catch (Throwable ignored) {
        }
        if (minScroll == Integer.MAX_VALUE) {
            for (int i = 0; i < count; i++) {
                View c = rv.getChildAt(i);
                if (c != null) {
                    int s = c.getLeft() - rv.getPaddingLeft();
                    if (s < minScroll) minScroll = s;
                }
            }
        }
        if (minScroll == Integer.MAX_VALUE) minScroll = 0;
        return scrollX <= minScroll + 8;
    }

    private static void launchTodayView(Context ctx) {
        try {
            Intent intent = new Intent();
            intent.setComponent(new ComponentName(
                    "dev.flexy.fluidlock",
                    "dev.flexy.todayflow.TodayActivity"
            ));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP
                    | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            ctx.startActivity(intent);
        } catch (Throwable t) {
            XposedBridge.log("TodayFlow: launch failed: " + t);
        }
    }
}
