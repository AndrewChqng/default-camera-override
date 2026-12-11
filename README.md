# Default Camera Override

A universal Android **LSPosed / Xposed** module that lets you choose which Camera2 ID acts as the default **Back** or **Front** camera — globally or per-app — on any Android device.

> [!NOTE]
> Module scaffolding and documentation were assisted by Antigravity (Google DeepMind). Experimental root/Xposed modification — use at your own risk.

---

## Features
- **Works across all Android devices:** Dynamically queries `CameraManager.getCameraIdList()` and `CameraCharacteristics` on your device (showing facing, logical physical IDs, focal length, aperture, and sensor resolution).
- **Global Default Overrides:** Pick any Back or Front Camera2 ID as the default.
- **Per-App Overrides:** Configure different default Back/Front Camera2 IDs for specific package names (e.g. `net.sourceforge.opencamera`).
- **Optional `openCamera("0"/"1")` Remap:** Optionally intercepts hardcoded `openCamera("0")` / `openCamera("1")` calls in apps that bypass `getCameraIdList()`.

---

## How It Works
1. **Reorders `CameraManager.getCameraIdList()`:** Moves your selected Back camera ID to index `0` (and Front camera ID right after it), so any Camera2 app that picks the first camera of a given facing automatically opens your chosen lens.
2. **Optional `CameraManager.openCamera()` Remap:** When enabled, rewrites hardcoded `"0"` / `"1"` requests to your configured Back / Front IDs.
3. **Self-Excluded:** Never reorders `getCameraIdList()` inside its own configuration UI, so you always see the true hardware camera list.

---

## Build & Install

```bash
chmod +x build_apk.sh
./build_apk.sh
adb install -r default-camera-override.apk
```

1. Open **LSPosed / Vector** and enable **Default Camera Override**.
2. Scope **Default Camera Override** to the target camera apps you want to override (plus **Default Camera Override** itself if not auto-scoped, so the active status banner updates).
3. Open **Default Camera Override** from your launcher to select your preferred Back/Front Camera IDs, then force-stop and reopen your target camera app.
