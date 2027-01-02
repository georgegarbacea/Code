"""Turns the project made by `npx cap add android` into the GeoVila app:
Light Studio as a module inside it, the home-screen widget, the alerts, the icon.
Usage: python3 android-extra/prepare.py <Light Studio checkout> <version name> <version code>"""
import re, shutil, sys
from pathlib import Path

light, name, code = Path(sys.argv[1]) / 'android', sys.argv[2], sys.argv[3]
extra = Path(__file__).resolve().parent
A = extra.parent / 'android'
main = A / 'app/src/main'


def edit(path, *pairs):
    s = path.read_text()
    for a, b in pairs:
        assert s.count(a) == 1, f'{path.name}: {s.count(a)} x {a[:60]!r}'
        s = s.replace(a, b)
    path.write_text(s)


src = (light / 'app/build.gradle.kts').read_text()
root = (light / 'build.gradle.kts').read_text()
plug = lambda p: re.search(rf'id\("{re.escape(p)}"\) version "([^"]+)"', root).group(1)
agp, kotlin = plug('com.android.application'), plug('org.jetbrains.kotlin.android')
ls_version = re.search(r'versionName = "([^"]+)"', src).group(1)
min_sdk, compile_sdk = (re.search(rf'{k} = (\d+)', src).group(1) for k in ('minSdk', 'compileSdk'))
bom = re.search(r'platform\("([^"]+)"\)', src).group(1)
deps = re.findall(r'^\s*implementation\("([^"]+)"\)', src, re.M)
assert len(deps) >= 8, deps

# --- build tools at Light Studio's versions
edit(A / 'build.gradle', ("classpath 'com.android.tools.build:gradle:8.7.2'", f"""classpath 'com.android.tools.build:gradle:{agp}'
        classpath 'org.jetbrains.kotlin:kotlin-gradle-plugin:{kotlin}'
        classpath 'org.jetbrains.kotlin:compose-compiler-gradle-plugin:{kotlin}'
        classpath 'org.jetbrains.kotlin:kotlin-serialization:{kotlin}'"""))
v = (A / 'variables.gradle').read_text()
v = re.sub(r'minSdkVersion = \d+', f'minSdkVersion = {min_sdk}', v)
v = re.sub(r'compileSdkVersion = \d+', f'compileSdkVersion = {compile_sdk}', v)
(A / 'variables.gradle').write_text(v)
shutil.copy(light / 'gradle/wrapper/gradle-wrapper.properties', A / 'gradle/wrapper/gradle-wrapper.properties')
shutil.copy(light / 'gradle/wrapper/gradle-wrapper.jar', A / 'gradle/wrapper/gradle-wrapper.jar')
p = (A / 'gradle.properties').read_text()
(A / 'gradle.properties').write_text(re.sub(r'org\.gradle\.jvmargs=.*', 'org.gradle.jvmargs=-Xmx3g -Dfile.encoding=UTF-8', p) + '\norg.gradle.parallel=true\n')
with (A / 'settings.gradle').open('a') as f:
    f.write("\ninclude ':light'\n")

# --- Light Studio as a library
L = A / 'light'
shutil.copytree(light / 'app/src/main', L / 'src/main')
shutil.copy(extra / 'light/GeoVilaBridge.kt', L / 'src/main/java/ro/geovila/lightstudio/GeoVilaBridge.kt')
m = L / 'src/main/AndroidManifest.xml'
s = m.read_text()
theme = re.search(r'<application[^>]*android:theme="([^"]+)"', s, re.S).group(1)
app_class = re.search(r'<application[^>]*android:name="([^"]+)"', s, re.S).group(1)
s = re.sub(r'<application\b[^>]*>', f'<application android:name="{app_class}">', s, count=1, flags=re.S)
s, n = re.subn(r'\s*<intent-filter>\s*<action android:name="android.intent.action.MAIN" />\s*<category android:name="android.intent.category.LAUNCHER" />\s*</intent-filter>', '', s)
assert n == 1, 'launcher entry of Light Studio'
s, n = re.subn(r'(android:name="\.ui\.MainActivity"\s*\n\s*)android:exported="true"', rf'\1android:exported="false"\n            android:label="Light Studio"\n            android:theme="{theme}"', s)
assert n == 1, 'activity of Light Studio'
m.write_text(s)
(L / 'build.gradle').write_text(f"""apply plugin: 'com.android.library'
apply plugin: 'org.jetbrains.kotlin.android'
apply plugin: 'org.jetbrains.kotlin.plugin.compose'
apply plugin: 'org.jetbrains.kotlin.plugin.serialization'

android {{
    namespace 'ro.geovila.lightstudio'
    compileSdk {compile_sdk}
    defaultConfig {{
        minSdk {min_sdk}
        buildConfigField 'String', 'VERSION_NAME', '"{ls_version}"'
        buildConfigField 'String', 'DEFAULT_PIN_HASH', '""'
    }}
    compileOptions {{
        sourceCompatibility JavaVersion.VERSION_17
        targetCompatibility JavaVersion.VERSION_17
    }}
    buildFeatures {{ compose true; buildConfig true }}
    lint {{ checkReleaseBuilds false; abortOnError false }}
}}
kotlin {{ compilerOptions {{ jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17 }} }}
dependencies {{
    implementation platform('{bom}')
""" + ''.join(f"    implementation '{d}'\n" for d in deps) + '}\n')

# --- the app
edit(A / 'app/build.gradle',
     ('versionCode 1\n', f'versionCode {code}\n        ndk {{ abiFilters "arm64-v8a", "armeabi-v7a" }}\n'),
     ('versionName "1.0"', f'versionName "{name}"'),
     ('    buildTypes {\n        release {\n', """    signingConfigs {
        fixed {
            storeFile file('../../signing/debug.keystore')
            storePassword 'android'
            keyAlias 'androiddebugkey'
            keyPassword 'android'
        }
    }
    androidResources { noCompress 'tflite' }
    packagingOptions { jniLibs { useLegacyPackaging = true }; resources { excludes += '/META-INF/{AL2.0,LGPL2.1}' } }
    lint { checkReleaseBuilds false; abortOnError false }
    buildTypes {
        release {
            signingConfig signingConfigs.fixed
"""),
     ("    implementation project(':capacitor-android')\n", "    implementation project(':capacitor-android')\n    implementation project(':light')\n    implementation 'androidx.work:work-runtime:2.10.5'\n"))
res = main / 'res'
for f in [*res.glob('drawable*/splash.png'), *res.glob('mipmap-*dpi/ic_launcher*.png'), res / 'drawable-v24/ic_launcher_foreground.xml', res / 'drawable/ic_launcher_background.xml', res / 'values/ic_launcher_background.xml']:
    f.unlink()
shutil.copytree(extra / 'res', res, dirs_exist_ok=True)
for f in (extra / 'java').glob('*.java'):
    shutil.copy(f, main / 'java/ro/geovila/app' / f.name)
edit(main / 'AndroidManifest.xml',
     ('android:allowBackup="true"', 'android:allowBackup="false"'),
     ('    </application>', """        <receiver android:name=".ClimateWidget" android:exported="true" android:label="GeoVila">
            <intent-filter>
                <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />
            </intent-filter>
            <meta-data android:name="android.appwidget.provider" android:resource="@xml/climate_widget_info" />
        </receiver>
    </application>"""),
     ('<uses-permission android:name="android.permission.INTERNET" />', '<uses-permission android:name="android.permission.INTERNET" />\n    <uses-permission android:name="android.permission.VIBRATE" />\n    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />\n    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />\n    <uses-permission android:name="android.permission.CHANGE_NETWORK_STATE" />\n    <uses-permission android:name="android.permission.ACCESS_WIFI_STATE" />\n    <uses-permission android:name="android.permission.CHANGE_WIFI_STATE" />'))
print(f'GeoVila {name} ({code}) cu Light Studio {ls_version}, AGP {agp}, Kotlin {kotlin}')
