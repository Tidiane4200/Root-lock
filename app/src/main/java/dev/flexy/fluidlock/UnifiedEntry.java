package dev.flexy.fluidlock;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class UnifiedEntry implements IXposedHookLoadPackage {
    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (lpparam == null) return;
        try {
            new dev.flexy.fluidmotion.Entry().handleLoadPackage(lpparam);
        } catch (Throwable t) {
            XposedBridge.log("FluidLock[FluidMotion]: " + t);
        }
        try {
            new dev.flexy.pageflow.Entry().handleLoadPackage(lpparam);
        } catch (Throwable t) {
            XposedBridge.log("FluidLock[PageFlow]: " + t);
        }
        try {
            new dev.flexy.verticalstack.Entry().handleLoadPackage(lpparam);
        } catch (Throwable t) {
            XposedBridge.log("FluidLock[VerticalStack]: " + t);
        }
        try {
            new dev.flexy.taskflow.Entry().handleLoadPackage(lpparam);
        } catch (Throwable t) {
            XposedBridge.log("FluidLock[TaskFlow]: " + t);
        }
        try {
            new dev.flexy.powermenu.Entry().handleLoadPackage(lpparam);
        } catch (Throwable t) {
            XposedBridge.log("FluidLock[PowerMenu]: " + t);
        }
        try {
            new dev.flexy.chargeflow.Entry().handleLoadPackage(lpparam);
        } catch (Throwable t) {
            XposedBridge.log("FluidLock[ChargeFlow]: " + t);
        }
        try {
            new dev.flexy.volumeflow.Entry().handleLoadPackage(lpparam);
        } catch (Throwable t) {
            XposedBridge.log("FluidLock[VolumeFlow]: " + t);
        }
        try {
            new dev.flexy.screenfx.Entry().handleLoadPackage(lpparam);
        } catch (Throwable t) {
            XposedBridge.log("FluidLock[ScreenFX]: " + t);
        }
        try {
            new dev.flexy.snapflow.Entry().handleLoadPackage(lpparam);
        } catch (Throwable t) {
            XposedBridge.log("FluidLock[SnapFlow]: " + t);
        }
        try {
            new dev.flexy.backflow.Entry().handleLoadPackage(lpparam);
        } catch (Throwable t) {
            XposedBridge.log("FluidLock[BackFlow]: " + t);
        }
        try {
            new dev.flexy.folderflow.Entry().handleLoadPackage(lpparam);
        } catch (Throwable t) {
            XposedBridge.log("FluidLock[FolderFlow]: " + t);
        }
        try {
            new dev.flexy.hapticflow.Entry().handleLoadPackage(lpparam);
        } catch (Throwable t) {
            XposedBridge.log("FluidLock[HapticFlow]: " + t);
        }
        try {
            new dev.flexy.todayflow.Entry().handleLoadPackage(lpparam);
        } catch (Throwable t) {
            XposedBridge.log("FluidLock[TodayFlow]: " + t);
        }
        try {
            new dev.flexy.soundfx.Entry().handleLoadPackage(lpparam);
        } catch (Throwable t) {
            XposedBridge.log("FluidLock[SoundFX]: " + t);
        }
        try {
            new dev.flexy.applaunchfx.Entry().handleLoadPackage(lpparam);
        } catch (Throwable t) {
            XposedBridge.log("FluidLock[AppLaunchFX]: " + t);
        }
    }
}
