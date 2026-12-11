package com.andrewchqng.defaultcameraoverride;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Size;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Configuration UI for selecting default Back/Front Camera2 IDs globally or per-app.
 */
public class MainActivity extends Activity {

    /** Self-hooked by DefaultCameraOverrideHook to return true when active. */
    public static boolean isModuleActive() {
        return false;
    }

    private SharedPreferences mPrefs;
    private boolean mWorldReadable = true;

    private final List<String> mBackIds = new ArrayList<>();
    private final List<String> mBackLabels = new ArrayList<>();
    private final List<String> mFrontIds = new ArrayList<>();
    private final List<String> mFrontLabels = new ArrayList<>();

    private LinearLayout mAppOverridesContainer;
    private boolean mSuppressSpinnerInit = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        mPrefs = openPrefs();
        loadCameraList();

        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root);

        addTitle(root, "Default Camera Override");
        addStatusBanner(root);

        // Global Overrides
        addSectionHeader(root, "Global Default Camera IDs");

        addLabel(root, "Default Back Camera:");
        Spinner globalBackSpinner = new Spinner(this);
        globalBackSpinner.setAdapter(makeAdapter(mBackLabels));
        setSpinnerSelection(globalBackSpinner, mBackIds, mPrefs.getString(Prefs.KEY_GLOBAL_BACK, ""));
        root.addView(globalBackSpinner);

        addLabel(root, "Default Front Camera:");
        Spinner globalFrontSpinner = new Spinner(this);
        globalFrontSpinner.setAdapter(makeAdapter(mFrontLabels));
        setSpinnerSelection(globalFrontSpinner, mFrontIds, mPrefs.getString(Prefs.KEY_GLOBAL_FRONT, ""));
        root.addView(globalFrontSpinner);

        Switch remapSwitch = new Switch(this);
        remapSwitch.setText("Also remap hardcoded openCamera(\"0\"/\"1\") calls");
        remapSwitch.setChecked(mPrefs.getBoolean(Prefs.KEY_REMAP_OPEN, false));
        remapSwitch.setPadding(0, dp(12), 0, dp(8));
        remapSwitch.setOnCheckedChangeListener((btn, checked) -> {
            mPrefs.edit().putBoolean(Prefs.KEY_REMAP_OPEN, checked).apply();
            toast("Saved openCamera remap: " + checked);
        });
        root.addView(remapSwitch);

        globalBackSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (mSuppressSpinnerInit) return;
                String val = mBackIds.get(pos);
                mPrefs.edit().putString(Prefs.KEY_GLOBAL_BACK, val).apply();
                toast("Global back default: " + (val.isEmpty() ? "System Default" : "ID " + val));
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        globalFrontSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (mSuppressSpinnerInit) return;
                String val = mFrontIds.get(pos);
                mPrefs.edit().putString(Prefs.KEY_GLOBAL_FRONT, val).apply();
                toast("Global front default: " + (val.isEmpty() ? "System Default" : "ID " + val));
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        root.post(() -> mSuppressSpinnerInit = false);

        // Per-App Overrides
        addSectionHeader(root, "Per-App Overrides");

        EditText pkgInput = new EditText(this);
        pkgInput.setHint("Target package (e.g. net.sourceforge.opencamera)");
        pkgInput.setSingleLine(true);
        root.addView(pkgInput);

        addLabel(root, "App Back Camera:");
        Spinner appBackSpinner = new Spinner(this);
        appBackSpinner.setAdapter(makeAdapter(mBackLabels));
        root.addView(appBackSpinner);

        addLabel(root, "App Front Camera:");
        Spinner appFrontSpinner = new Spinner(this);
        appFrontSpinner.setAdapter(makeAdapter(mFrontLabels));
        root.addView(appFrontSpinner);

        Button saveAppBtn = new Button(this);
        saveAppBtn.setText("Save App Override");
        saveAppBtn.setOnClickListener(v -> {
            String pkg = pkgInput.getText().toString().trim();
            if (pkg.isEmpty()) {
                toast("Enter a package name");
                return;
            }
            String backId = mBackIds.get(appBackSpinner.getSelectedItemPosition());
            String frontId = mFrontIds.get(appFrontSpinner.getSelectedItemPosition());
            Set<String> pkgs = new HashSet<>(mPrefs.getStringSet(Prefs.KEY_APP_LIST, Collections.emptySet()));
            SharedPreferences.Editor ed = mPrefs.edit();
            if (backId.isEmpty() && frontId.isEmpty()) {
                pkgs.remove(pkg);
                ed.remove(Prefs.PREFIX_APP_BACK + pkg);
                ed.remove(Prefs.PREFIX_APP_FRONT + pkg);
            } else {
                pkgs.add(pkg);
                ed.putString(Prefs.PREFIX_APP_BACK + pkg, backId);
                ed.putString(Prefs.PREFIX_APP_FRONT + pkg, frontId);
            }
            ed.putStringSet(Prefs.KEY_APP_LIST, pkgs);
            ed.apply();
            pkgInput.setText("");
            refreshAppOverridesList();
            toast("Saved override for " + pkg);
        });
        root.addView(saveAppBtn);

        mAppOverridesContainer = new LinearLayout(this);
        mAppOverridesContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(mAppOverridesContainer);
        refreshAppOverridesList();

        // Detected Cameras Info
        addSectionHeader(root, "Detected Cameras on This Device");
        addDetectedCamerasSummary(root);

        setContentView(scroll);
    }

    @SuppressWarnings("deprecation")
    private SharedPreferences openPrefs() {
        try {
            return getSharedPreferences(Prefs.PREFS_NAME, Context.MODE_WORLD_READABLE);
        } catch (SecurityException e) {
            mWorldReadable = false;
            return getSharedPreferences(Prefs.PREFS_NAME, Context.MODE_PRIVATE);
        }
    }

    private void loadCameraList() {
        mBackIds.clear();
        mBackLabels.clear();
        mFrontIds.clear();
        mFrontLabels.clear();

        mBackIds.add("");
        mBackLabels.add("None (System Default)");
        mFrontIds.add("");
        mFrontLabels.add("None (System Default)");

        CameraManager cm = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
        if (cm == null) return;

        try {
            for (String id : cm.getCameraIdList()) {
                CameraCharacteristics cc = cm.getCameraCharacteristics(id);
                Integer facing = cc.get(CameraCharacteristics.LENS_FACING);
                String desc = describeCamera(id, cc);
                if (facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT) {
                    mFrontIds.add(id);
                    mFrontLabels.add(desc);
                } else {
                    mBackIds.add(id);
                    mBackLabels.add(desc);
                }
            }
        } catch (Throwable t) {
            toast("Error querying cameras: " + t.getMessage());
        }
    }

    private String describeCamera(String id, CameraCharacteristics cc) {
        Integer facing = cc.get(CameraCharacteristics.LENS_FACING);
        String facingStr = "External";
        if (facing != null) {
            if (facing == CameraCharacteristics.LENS_FACING_BACK) facingStr = "Back";
            else if (facing == CameraCharacteristics.LENS_FACING_FRONT) facingStr = "Front";
        }

        StringBuilder sb = new StringBuilder();
        sb.append("ID ").append(id).append(" (").append(facingStr);

        Set<String> phys = cc.getPhysicalCameraIds();
        if (phys != null && !phys.isEmpty()) {
            sb.append(", Logical: ").append(TextUtils.join(",", phys));
        }

        float[] focals = cc.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
        if (focals != null && focals.length > 0) {
            sb.append(String.format(Locale.US, ", %.2fmm", focals[0]));
        }

        float[] apertures = cc.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES);
        if (apertures != null && apertures.length > 0) {
            sb.append(String.format(Locale.US, " f/%.1f", apertures[0]));
        }

        Size px = cc.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE);
        if (px != null) {
            sb.append(", ").append(px.getWidth()).append("x").append(px.getHeight());
        }

        sb.append(")");
        return sb.toString();
    }

    private void addDetectedCamerasSummary(LinearLayout root) {
        CameraManager cm = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
        if (cm == null) return;
        try {
            for (String id : cm.getCameraIdList()) {
                TextView tv = new TextView(this);
                tv.setText("• " + describeCamera(id, cm.getCameraCharacteristics(id)));
                tv.setPadding(0, dp(3), 0, dp(3));
                root.addView(tv);
            }
        } catch (Throwable t) {
            addLabel(root, "Failed to list cameras: " + t.getMessage());
        }
    }

    private void refreshAppOverridesList() {
        mAppOverridesContainer.removeAllViews();
        Set<String> pkgs = new HashSet<>(mPrefs.getStringSet(Prefs.KEY_APP_LIST, Collections.emptySet()));
        List<String> sorted = new ArrayList<>(pkgs);
        Collections.sort(sorted);

        if (sorted.isEmpty()) {
            addLabel(mAppOverridesContainer, "No per-app overrides configured.");
            return;
        }

        for (String pkg : sorted) {
            String back = mPrefs.getString(Prefs.PREFIX_APP_BACK + pkg, "");
            String front = mPrefs.getString(Prefs.PREFIX_APP_FRONT + pkg, "");

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, dp(4), 0, dp(4));

            TextView info = new TextView(this);
            info.setLayoutParams(new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            info.setText(pkg + "\n  back=" + (back.isEmpty() ? "default" : back)
                    + ", front=" + (front.isEmpty() ? "default" : front));
            row.addView(info);

            Button rm = new Button(this);
            rm.setText("Remove");
            rm.setOnClickListener(v -> {
                Set<String> updated = new HashSet<>(
                        mPrefs.getStringSet(Prefs.KEY_APP_LIST, Collections.emptySet()));
                updated.remove(pkg);
                mPrefs.edit()
                        .remove(Prefs.PREFIX_APP_BACK + pkg)
                        .remove(Prefs.PREFIX_APP_FRONT + pkg)
                        .putStringSet(Prefs.KEY_APP_LIST, updated)
                        .apply();
                refreshAppOverridesList();
                toast("Removed override for " + pkg);
            });
            row.addView(rm);

            mAppOverridesContainer.addView(row);
        }
    }

    private void addStatusBanner(LinearLayout root) {
        TextView tv = new TextView(this);
        boolean active = isModuleActive();
        if (active && mWorldReadable) {
            tv.setText("Status: Module ACTIVE (XSharedPreferences enabled)");
            tv.setTextColor(0xFF2E7D32);
        } else if (active) {
            tv.setText("Status: Module ACTIVE, but prefs are private (restart app/LSPosed)");
            tv.setTextColor(0xFFEF6C00);
        } else {
            tv.setText("Status: Module NOT ACTIVE. Enable in LSPosed/Vector and scope target camera apps.");
            tv.setTextColor(0xFFC62828);
        }
        tv.setPadding(0, dp(4), 0, dp(12));
        root.addView(tv);
    }

    private ArrayAdapter<String> makeAdapter(List<String> items) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, items);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return adapter;
    }

    private void setSpinnerSelection(Spinner spinner, List<String> ids, String target) {
        int idx = ids.indexOf(target);
        if (idx >= 0) {
            spinner.setSelection(idx, false);
        }
    }

    private void addTitle(LinearLayout root, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(20f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(tv);
    }

    private void addSectionHeader(LinearLayout root, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(16f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(0, dp(16), 0, dp(6));
        root.addView(tv);
    }

    private void addLabel(LinearLayout root, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setPadding(0, dp(8), 0, dp(2));
        root.addView(tv);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}
