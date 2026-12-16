#!/usr/bin/env bash
set -euo pipefail
APP_DIR="android/app"
JAVA_DIR="$APP_DIR/src/main/java/com/freefireautoeditor/app"
mkdir -p "$JAVA_DIR"
cp native/android/NativeExportPlugin.java "$JAVA_DIR/NativeExportPlugin.java"
cp native/android/NativeExportService.java "$JAVA_DIR/NativeExportService.java"
cp native/android/MainActivity.java "$JAVA_DIR/MainActivity.java"
python3 - <<'PY'
from pathlib import Path
import re
gradle = Path("android/app/build.gradle")
s = gradle.read_text()
deps = '''
    implementation "androidx.media3:media3-transformer:1.5.1"
    implementation "androidx.media3:media3-effect:1.5.1"
    implementation "androidx.media3:media3-common:1.5.1"
    implementation "com.google.mlkit:text-recognition:16.0.1"
'''
if "media3-transformer" not in s:
    s = re.sub(r'(dependencies\s*\{)', r'\1' + deps, s, count=1)
gradle.write_text(s)
manifest = Path("android/app/src/main/AndroidManifest.xml")
m = manifest.read_text()
permissions = '''
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_DATA_SYNC" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
'''
if "FOREGROUND_SERVICE_DATA_SYNC" not in m:
    m = m.replace("<application", permissions + "\n    <application", 1)
service = '''
        <service
            android:name=".NativeExportService"
            android:exported="false"
            android:foregroundServiceType="dataSync" />
'''
if "NativeExportService" not in m:
    m = m.replace("</application>", service + "\n    </application>", 1)
manifest.write_text(m)
variables = Path("android/variables.gradle")
if variables.exists():
    v = variables.read_text()
    v = re.sub(r'compileSdkVersion\s*=\s*34', 'compileSdkVersion = 35', v)
    variables.write_text(v)
PY
