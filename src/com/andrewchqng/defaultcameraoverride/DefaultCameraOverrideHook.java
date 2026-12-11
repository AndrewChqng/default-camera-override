package com.andrewchqng.defaultcameraoverride;

import android.util.Log;

import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XSharedPreferences;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * Generic LSPosed hook that reorders CameraManager.getCameraIdList() (and optionally
 * remaps hardcoded openCamera("0"/"1") calls) based on user-configured preferences.
 */
public class DefaultCameraOverrideHook implements IXposedHookLoadPackage {
    private static final String TAG = "DefaultCamOverride";
    private static final String SELF_PKG = "com.andrewchqng.defaultcameraoverride";

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if ("android".equals(lpparam.packageName)) {
            return;
        }

        if (SELF_PKG.equals(lpparam.packageName)) {
            hookSelfActiveCheck(lpparam.classLoader);
            return;
        }

        final String pkg = lpparam.packageName;
        final XSharedPreferences prefs = new XSharedPreferences(SELF_PKG, Prefs.PREFS_NAME);

        try {
            Class<?> cmCls = XposedHelpers.findClass(
                    "android.hardware.camera2.CameraManager", lpparam.classLoader);

            XposedBridge.hookAllMethods(cmCls, "getCameraIdList", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.hasThrowable()) {
                        return;
                    }
                    Object res = param.getResult();
                    if (!(res instanceof String[])) {
                        return;
                    }
                    prefs.reload();
                    String backId = resolveTarget(prefs, Prefs.PREFIX_APP_BACK + pkg, Prefs.KEY_GLOBAL_BACK);
                    String frontId = resolveTarget(prefs, Prefs.PREFIX_APP_FRONT + pkg, Prefs.KEY_GLOBAL_FRONT);
                    if (backId.isEmpty() && frontId.isEmpty()) {
                        return;
                    }

                    String[] orig = (String[]) res;
                    String[] reordered = reorderIds(orig, backId, frontId);
                    if (reordered != null) {
                        param.setResult(reordered);
                    }
                }
            });

            XposedBridge.hookAllMethods(cmCls, "openCamera", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.args.length < 1 || !(param.args[0] instanceof String)) {
                        return;
                    }
                    prefs.reload();
                    if (!prefs.getBoolean(Prefs.KEY_REMAP_OPEN, false)) {
                        return;
                    }
                    String reqId = (String) param.args[0];
                    if ("0".equals(reqId)) {
                        String backId = resolveTarget(prefs, Prefs.PREFIX_APP_BACK + pkg, Prefs.KEY_GLOBAL_BACK);
                        if (!backId.isEmpty() && !"0".equals(backId)) {
                            param.args[0] = backId;
                            XposedBridge.log(TAG + ": Remapped openCamera(\"0\") -> \"" + backId + "\" in " + pkg);
                        }
                    } else if ("1".equals(reqId)) {
                        String frontId = resolveTarget(prefs, Prefs.PREFIX_APP_FRONT + pkg, Prefs.KEY_GLOBAL_FRONT);
                        if (!frontId.isEmpty() && !"1".equals(frontId)) {
                            param.args[0] = frontId;
                            XposedBridge.log(TAG + ": Remapped openCamera(\"1\") -> \"" + frontId + "\" in " + pkg);
                        }
                    }
                }
            });

            XposedBridge.log(TAG + ": Hooked CameraManager in " + pkg);
        } catch (Throwable t) {
            Log.e(TAG, "Failed hooking CameraManager in " + pkg, t);
        }
    }

    private void hookSelfActiveCheck(ClassLoader cl) {
        try {
            Class<?> cls = XposedHelpers.findClass(SELF_PKG + ".MainActivity", cl);
            XposedBridge.hookAllMethods(cls, "isModuleActive", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    param.setResult(Boolean.TRUE);
                }
            });
        } catch (Throwable t) {
            Log.e(TAG, "Failed hooking isModuleActive", t);
        }
    }

    private static String resolveTarget(XSharedPreferences prefs, String appKey, String globalKey) {
        String appVal = prefs.getString(appKey, "");
        if (appVal != null && !appVal.isEmpty()) {
            return appVal;
        }
        String globalVal = prefs.getString(globalKey, "");
        return globalVal != null ? globalVal : "";
    }

    private static String[] reorderIds(String[] orig, String backId, String frontId) {
        boolean hasBack = !backId.isEmpty() && contains(orig, backId);
        boolean hasFront = !frontId.isEmpty() && !frontId.equals(backId) && contains(orig, frontId);
        if (!hasBack && !hasFront) {
            return null;
        }

        List<String> out = new ArrayList<>(orig.length);
        if (hasBack) {
            out.add(backId);
        }
        if (hasFront) {
            out.add(frontId);
        }
        for (String id : orig) {
            if ((!hasBack || !id.equals(backId)) && (!hasFront || !id.equals(frontId))) {
                out.add(id);
            }
        }
        return out.toArray(new String[0]);
    }

    private static boolean contains(String[] arr, String target) {
        for (String s : arr) {
            if (target.equals(s)) {
                return true;
            }
        }
        return false;
    }
}
