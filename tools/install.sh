#!/usr/bin/env bash
# Install 映湾桌面 on a TV over ADB and make it the home screen.
#
#   TV=<tv-ip> tools/install.sh               # standard build (declares HOME)
#   KEEP_ADB=1 TV=<tv-ip> tools/install.sh    # also switch ADB back on whenever the TV turns it off
#   TV=<tv-ip> tools/install.sh repair        # Home went back to the TV's launcher: restart Home Guard
#
# The APK comes from the latest GitHub release (weenas/castbay-launcher; versioned CastBay asset): needs adb, curl
# and unzip to check the download.
#   BUILD=1        build it from this checkout instead (JDK 17 + Android SDK)
#   APK_FILE=<apk> install this file instead
#   STAY_CONNECTED=1  stay connected to the TV afterwards (otherwise adb lets go of it at the end)
#
# Takeover, gentlest first. Nothing is uninstalled or disabled:
#   1. Ask Android: HOME role / preferred home activity. Works on stock Android TV and Google TV.
#   2. If the firmware pins Home to its own launcher anyway (Xiaomi PatchWall, TCL, most China-market
#      firmware), 映湾桌面 Home Guard takes over: an accessibility service that answers the Home key
#      and steps in front of the stock launcher. Firmwares that force-stop third-party apps on standby
#      (Xiaomi) switch accessibility services off; a notification-listener binding brings 映湾桌面 back
#      (or, where Android refuses listeners, a sync adapter about 30 s later: guard/RevivalSync.kt)
#      and 映湾桌面 switches the guard on again, which is what WRITE_SECURE_SETTINGS is granted for.
#
# Firmwares that block every ADB install (TCL's package verifier) get it through TCL's own 多屏互动,
# with one confirmation on the TV; failing that, the APK is pushed to Download and installed through
# an app store's local install (Dangbei).
#
# tools/restore.sh undoes all of it.
set -euo pipefail
cd "$(dirname "$0")/.."

: "${TV:?set TV to the TV IP address, e.g. TV=<tv-ip> $0}"
REPO=weenas/castbay-launcher
SITE=https://launcher.weenas.com
command -v adb >/dev/null || { echo "adb not found. macOS: brew install android-platform-tools; Linux: install android-tools / adb." >&2; exit 1; }
MODE="${1:-standard}"
case "$MODE" in standard|repair) ;; *) echo "mode must be standard or repair" >&2; exit 1 ;; esac
PKG=com.weenas.tv
GUARD="$PKG/$PKG.guard.HomeGuardService"

export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
if [ "${BUILD:-0}" = 1 ]; then
  export JAVA_HOME="${JAVA_HOME:-$(/usr/libexec/java_home -v 17 2>/dev/null || echo /opt/homebrew/opt/openjdk@17)}"
  [ -f local.properties ] || echo "sdk.dir=$ANDROID_HOME" > local.properties
fi

case "$TV" in *:*) SERIAL="$TV" ;; *) SERIAL="$TV:5555" ;; esac
export ANDROID_SERIAL="$SERIAL"
# Let go of the TV at the end unless it was connected before: some TVs take one computer at a time,
# and the phone apps the owner uses next (甲壳虫 and the like) could not connect until this
# computer's adb server dropped it (issue #764). STAY_CONNECTED=1 keeps it.
if [ "${STAY_CONNECTED:-0}" != 1 ] && ! adb devices 2>/dev/null | grep -q "^$SERIAL[[:space:]]"; then
  trap 'adb disconnect "$SERIAL" >/dev/null 2>&1 || true; [ -n "${MAIN_SERIAL:-}" ] && adb disconnect "$MAIN_SERIAL" >/dev/null 2>&1; true' EXIT
fi
adb connect "$SERIAL" >/dev/null
STATE=$(adb get-state 2>&1 || true)
if [ "$STATE" != device ]; then
  case "$STATE" in
    *unauthorized*) echo "The TV is asking \"Allow USB debugging?\". Choose Allow (and Always allow) on the TV, then run again." ; exit 1 ;;
  esac
  # Android 11+ "Wireless debugging" never answers on 5555: adbd speaks TLS on ports that change
  # every visit, and the first connection needs a 6-digit pairing code (TCL Q9M / Q10L and other
  # 2026 firmwares only expose this mode, issue #31). Pair once, then put adbd back on 5555 so
  # the runs after this one (and KEEP_ADB) work the usual way. Some TCL firmwares (Q10M, 鹤 7 Pro)
  # have no pairing-code entry at all; the only way in there is a USB cable, then adb tcpip 5555.
  # Android 11+ TVs with only wireless debugging use a TLS port of their own and refuse an
  # unpaired computer's certificate (TCL 85T7L Ultra, issue #480).
  PAIRED=0
  if [ -n "${ADB_PAIR:-}" ] && [ -n "${ADB_CODE:-}" ] && [ -n "${ADB_CONNECT:-}" ]; then
    adb pair "$ADB_PAIR" "$ADB_CODE" || echo "Pairing failed: check the code, it expires quickly." >&2
    if adb connect "$ADB_CONNECT" >/dev/null && [ "$(adb get-state 2>/dev/null)" = device ]; then
      PAIRED=1; MAIN_SERIAL="$ADB_CONNECT"
    fi
  elif [ -t 0 ]; then
    echo "The TV did not accept $SERIAL. On Android 11+ it may be on wireless debugging, which pairs first:"
    echo "on the TV open Developer options → Wireless debugging → Pair device with pairing code."
    printf "IP:port shown on the pairing screen (blank to skip): "; read -r PAIR
    if [ -n "$PAIR" ]; then
      printf "6-digit pairing code: "; read -r CODE
      adb pair "$PAIR" "$CODE" || echo "Pairing failed: check the code, it expires quickly." >&2
      echo "The main wireless-debugging screen shows another IP:port (it changes every time)."
      printf "IP:port to connect to: "; read -r MAIN
      if [ -n "$MAIN" ] && adb connect "$MAIN" >/dev/null && [ "$(adb get-state 2>/dev/null)" = device ]; then
        PAIRED=1; MAIN_SERIAL="$MAIN"
      else
        echo "Connecting to $MAIN did not work; read the IP:port on the wireless-debugging screen again." >&2
      fi
    fi
  else
    echo "Could not connect to $SERIAL. Check that ADB debugging is on and the IP is right. A TV that offers only wireless debugging (Android 11+) needs pairing first: adb pair <IP>:<pairing port> with the code the TV shows, then run again with TV=<IP>:<port the TV shows>." >&2
    echo "Or rerun with ADB_PAIR=<pair-screen ip:port> ADB_CODE=<6-digit code> ADB_CONNECT=<main-screen ip:port> set." >&2
  fi
  if [ "$PAIRED" = 1 ]; then
    # Plaintext 5555 keeps working without pairing again; the pairing only authorizes this key.
    if adb tcpip 5555 >/dev/null 2>&1; then sleep 2; adb connect "$SERIAL" >/dev/null; fi
    if [ "$(adb get-state 2>/dev/null)" = device ]; then
      echo "Paired; adbd is back on 5555. The usual IP works for later runs."
    else
      export ANDROID_SERIAL="$MAIN_SERIAL"; echo "Staying on $MAIN_SERIAL for this run; the next run pairs again." >&2
    fi
  else
    # Pairing was tried and did not get through; without a terminal the hint above says it all.
    if [ -n "${ADB_PAIR:-}" ] || [ -t 0 ]; then
      echo "Still not connected. Read the IP:port and code on the TV's wireless-debugging screen again, then run again." >&2
    fi
    exit 1
  fi
fi

# What counts is the service Android actually runs, not the settings entry: after an update, Xiaomi
# MiTV-MFTP0 (Android 9) kept the entry while system_server still pointed at the old APK directory
# and never bound it (issue #72).
# Some firmwares show the class name where the label goes (Xiaomi MiTV-ASTP0, Android 9, issue #183).
guard_bound() { adb shell dumpsys accessibility 2>/dev/null | grep -q -E "label=(CastBay Launcher|映湾桌面|com\.weenas\.tv)"; }

wait_guard() {
  for _ in $(seq 1 "$1"); do sleep 1; guard_bound && return 0; done
  return 1
}

# Stopping 映湾桌面 makes system_server load it afresh, from the APK that is really installed; the
# guard is bound again when it starts (verified on MiTV-MFTP0, issue #72).
restart_yingwan() {
  adb shell am force-stop "$PKG"
  sleep 3
  adb shell am start -W -n "$PKG/.MainActivity" >/dev/null 2>&1 || true
}

# Grants that only ADB can give; 映湾桌面 never asks for them on screen. Again on repair: an APK
# installed without this script has none of them, and Home Guard never came on (issue #853).
grant() {
  adb shell pm grant "$PKG" android.permission.ACCESS_FINE_LOCATION 2>/dev/null || true   # Wi-Fi name
  adb shell pm grant "$PKG" android.permission.WRITE_SECURE_SETTINGS 2>/dev/null || true  # keep Home Guard (and ADB) on
  adb shell appops set "$PKG" SYSTEM_ALERT_WINDOW allow 2>/dev/null || true             # open 映湾桌面 after boot
  adb shell appops set "$PKG" WRITE_SETTINGS allow 2>/dev/null || true                  # brightness
  adb shell appops set "$PKG" REQUEST_INSTALL_PACKAGES allow 2>/dev/null || true        # update from Control Center
  # What is in front, where a launcher hides from accessibility (Xiaomi Android 6, issue #81).
  # Android 5 knows the op only by this name.
  adb shell appops set "$PKG" GET_USAGE_STATS allow 2>/dev/null || true
  adb shell appops set "$PKG" android:get_usage_stats allow 2>/dev/null || true
  # Android 13 and later restrict an app installed from a file (a USB stick, a file manager, 映湾桌面's
  # own update before 1.63): its accessibility service may not be switched on. Both TVs where Home
  # Guard kept going off had it denied (OBE R3 Ultra Max and TCL 75T7M Pro, Android 14, issues #811
  # #829). Older Android does not know the op, which is fine.
  adb shell appops set "$PKG" ACCESS_RESTRICTED_SETTINGS allow 2>/dev/null || true
  # TCL's 自启动管理 (TclAppBootManager in system_server) refuses to start or bind third-party apps
  # after a reboot unless these TCL-only app ops allow it; without them the TV boots to TCL's launcher.
  # FFALCON T966D5 (Android 14) names them AUTO_START / ASSOC_START (issue #817); it also puts them
  # back to ignore on every boot, so there they last until the next reboot only.
  # Other firmwares do not know the op names and refuse them, which is fine.
  for op in APP_AUTO_START APP_ASSOC_START AUTO_START ASSOC_START; do
    adb shell appops set "$PKG" "$op" allow >/dev/null 2>&1 || true
  done
  adb shell cmd notification allow_listener "$PKG/$PKG.guard.RevivalListener" 2>/dev/null || true  # come back after a kill
  # Android 6 and 7 have no `cmd` (LeTV X4-43 and Dangbei F3, Android 6: "cmd: not found", issues
  # #1127 #1145): add the listener to the setting itself, keeping the ones already there.
  LISTENER="$PKG/$PKG.guard.RevivalListener"
  LISTENERS=$(adb shell settings get secure enabled_notification_listeners 2>/dev/null | tr -d '\r')
  case "$LISTENERS" in
    *"$LISTENER"*) ;;
    ""|null) adb shell settings put secure enabled_notification_listeners "$LISTENER" >/dev/null 2>&1 || true ;;
    *) adb shell settings put secure enabled_notification_listeners "${LISTENERS}:${LISTENER}" >/dev/null 2>&1 || true ;;
  esac
}

# Never pass an interrupted or corrupt download to the TV, even if curl exits successfully.
# A subshell keeps this temporary-file trap separate from the ADB disconnect trap.
download_apk() (
  local flavor=$1 asset out partial url
  command -v unzip >/dev/null || { echo "unzip is required to check downloaded APKs. Install unzip and run again." >&2; return 1; }
  case "$flavor" in
    standard) asset=castbay-launcher.apk ;;
    *) echo "unknown APK flavor: $flavor" >&2; return 1 ;;
  esac
  out="${TMPDIR:-/tmp}/$asset"
  partial=$(mktemp "${TMPDIR:-/tmp}/${asset}.XXXXXX") || return 1
  trap 'rm -f "$partial"' EXIT
  for url in "$SITE/download/$asset" "https://github.com/$REPO/releases/latest/download/$asset" "https://github.com/$REPO/releases/latest/download/castbay-tv.apk"; do
    echo "Downloading $url" >&2
    if curl -fL --progress-bar --connect-timeout 10 -o "$partial" "$url"; then
      if unzip -tq "$partial" </dev/null >/dev/null 2>&1; then
        mv -f "$partial" "$out" || return 1
        echo "$out"
        return 0
      fi
      echo "Downloaded APK is incomplete or corrupt: $url" >&2
    fi
  done
  echo "Could not download a complete $asset" >&2
  return 1
)

SDK=$(adb shell getprop ro.build.version.sdk 2>/dev/null | tr -d '\r')
if [ -z "$SDK" ] || [ "$SDK" -lt 21 ] 2>/dev/null; then
  echo "CastBay Launcher requires Android 5.0 (SDK 21) or later; this TV reports SDK ${SDK:-unknown}." >&2
  exit 1
fi
# Redmi Projector 4 / 5 Pro (model mt5873, Android 13) repeatedly hung at boot when the app was the
# default Home (issue #684). The retired Guard build avoided this by omitting CATEGORY_HOME. The
# single supported build declares HOME, so fail closed before changing this TV.
if [ "$MODE" = standard ] && [ "$(adb shell getprop ro.product.model 2>/dev/null | tr -d '\r')" = mt5873 ]; then
  echo "Installation stopped: this projector model has a documented boot hang when a launcher is set as Home (issue #684). The retired Guard build is no longer available." >&2
  exit 1
fi

if [ "$MODE" = repair ]; then
  adb shell pm path "$PKG" >/dev/null 2>&1 || { echo "映湾桌面 is not installed on this TV." >&2; exit 1; }
  grant
  restart_yingwan
  if wait_guard 8; then echo "Home Guard is running again. Press Home on the remote."; exit 0; fi
  echo "映湾桌面 is open, but Home Guard is not running. Run the install command again." >&2
  exit 1
fi

# Path of the APK: APK_FILE, a local build, or the latest release.
build() {
  local mode=$1
  if [ -n "${APK_FILE:-}" ] && [ "$mode" = "$MODE" ]; then
    echo "$APK_FILE"
  elif [ "${BUILD:-0}" = 1 ]; then
    local task="assembleRelease"
    # build runs in a command substitution, where bash may clear errexit.
    ./gradlew -q --console=plain "$task" || return $?
    echo "app/build/outputs/apk/release/app-release.apk"
  else
    download_apk "$mode"
  fi
}

version_code() {   # versionCode of the APK on disk; empty without the Android SDK
  # Several build-tools versions may be installed; a bare glob would pass the others as arguments.
  local aapt2
  aapt2=$(ls "$ANDROID_HOME"/build-tools/*/aapt2 2>/dev/null | sort -V | tail -1)
  [ -n "$aapt2" ] || return 0
  "$aapt2" dump badging "$1" 2>/dev/null | sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p" | head -1
}

installed_code() {
  adb shell dumpsys package "$PKG" 2>/dev/null | sed -n 's/.*versionCode=\([0-9]*\).*/\1/p' | head -1
}

# Installed by now: the expected versionCode when known, else any change from before.
installed_now() {
  local now
  now=$(installed_code)
  if [ -n "$WANT" ]; then [ "$now" = "$WANT" ]; else [ -n "$now" ] && [ "$now" != "$BEFORE" ]; fi
}

# From Android 9 the APK goes with its own dex metadata (assets/aerial-dm in release builds, as
# Control Center's updates do), so Android compiles 映湾桌面 as it installs. Without it Xiaomi
# MiTV-MFTR0 (Android 14) installs it interpreted and compiles "speed" as "speed-profile", which
# straight after the install has no profile yet: 映湾桌面 stayed interpreted ("verify"), focus moves
# over the aerial wallpaper at p90 46 ms against 28 ms compiled. Any failure falls back to the APK alone.
install_apk() {
  local apk=$1 tmp out
  if [ "${SDK:-0}" -ge 28 ] 2>/dev/null && command -v unzip >/dev/null; then
    tmp=$(mktemp -d)
    if unzip -p "$apk" "assets/aerial-dm/$([ "$SDK" -ge 31 ] && echo 31 || echo 28).dm" >"$tmp/castbay-launcher.dm" 2>/dev/null && [ -s "$tmp/castbay-launcher.dm" ]; then
      cp "$apk" "$tmp/castbay-launcher.apk"
      if out=$(adb install-multiple -r "$tmp/castbay-launcher.apk" "$tmp/castbay-launcher.dm" 2>&1) && printf '%s\n' "$out" | grep -q Success; then
        rm -rf "$tmp"
        printf '%s\n' "$out"
        return 0
      fi
    fi
    rm -rf "$tmp"
  fi
  adb install -r "$apk" 2>&1
}

BEFORE=$(installed_code)
APK=$(build "$MODE")
echo "Installing $APK"
# Some firmwares exit 0 on a failed install (TCL p331, Android 5.1: "Failure [INSTALL_PARSE_FAILED_
# INCONSISTENT_CERTIFICATES]" with exit 0, issue #1017), so only "Success" counts.
# Catch a nonzero exit here so errexit does not skip the fallback and error explanations below.
RC=0
OUT=$(install_apk "$APK") || RC=$?
if [ "$RC" -ne 0 ] || ! printf '%s\n' "$OUT" | grep -q Success; then
  echo "$OUT" >&2
  case "$OUT" in
    *INCONSISTENT_CERTIFICATES*|*UPDATE_INCOMPATIBLE*)
      echo "The 映湾桌面 on this TV is signed with another key (a build of someone else's), so it cannot be updated in place." >&2
      echo "Uninstall it first (this drops its settings, wallpapers and photos): adb uninstall $PKG" >&2
      exit 1
      ;;
    *VERIFICATION_FAILURE*|*"install apk has be disabled from pm"*|*"INSTALL_FAILED_DUPLICATE_PERMISSION"*)
      echo "This firmware refuses the single supported launcher APK because it declares the Android Home category. The retired Guard build is no longer available; installation stopped without changing system apps or settings." >&2
      exit 1
      ;;
    *)
      echo "The CastBay Launcher APK could not be installed. No alternate launcher build is available." >&2
      exit 1
      ;;
  esac
fi

grant
# Android 9 on Xiaomi MiTV-MFTP0 reports success but never binds it (issue #72): low-RAM devices
# get no notification listeners at all. 映湾桌面's sync adapter brings it back there instead, later.
if ! adb shell dumpsys notification 2>/dev/null | grep -q "$PKG/$PKG.guard.RevivalListener"; then
  echo "Note: this TV refuses notification listeners. After the TV stops 映湾桌面 (Xiaomi does at standby)," >&2
  echo "映湾桌面 comes back through Android's sync service about 30-60 seconds later, not at once: after a" >&2
  echo "short standby the TV's launcher can show for up to a minute. Keep auto-sync on. If Home ever stays" >&2
  echo "on the TV's launcher: TV=$TV $0 repair" >&2
fi
# TVs on Android's standard screensaver (TCL's carries a membership upsell) get 映湾桌面's instead,
# so it also starts while another app sits idle. Xiaomi uses its own; 映湾桌面 covers it from Home.
if [ "$(adb shell settings get secure screensaver_enabled | tr -d '\r')" = 1 ]; then
  adb shell settings put secure screensaver_components "$PKG/$PKG.dream.AerialDream"
  # Some firmwares (TCL) put their own back on every boot; 映湾桌面 restores it when it starts.
  adb shell am broadcast -a "$PKG.CONFIG" -n "$PKG/.guard.ConfigReceiver" --ez own_screensaver true >/dev/null
  echo "映湾桌面's screensaver is now the TV's screensaver."
fi
# TCL's "open at power-on" (system boot_app_mode / boot_app_componentname, read by com.tcl.ttvs at
# boot): with 映湾桌面 there it is the first screen after power-on, before TCL's launcher ever shows.
# Without it the guard brings 映湾桌面 back over the launcher some 10 s later, and once on TCL MT5879
# not at all (2026-11-03, the owner's TV, two reboots each way). Thunderbird He 6 2027 (T966D5) the
# same (issue #1185). Only where the firmware has it: com.tcl.ttvs installed, or a value already
# set. The old values are kept on the TV for restore.sh ("none" for an empty one).
BOOT_APP=$(adb shell settings get system boot_app_componentname 2>/dev/null | tr -d '\r')
if adb shell pm path com.tcl.ttvs 2>/dev/null | grep -q package: || { [ -n "$BOOT_APP" ] && [ "$BOOT_APP" != null ]; }; then
  if [ "$BOOT_APP" != "$PKG/.MainActivity" ]; then
    BOOT_MODE=$(adb shell settings get system boot_app_mode 2>/dev/null | tr -d '\r')
    case "$BOOT_APP" in ""|null) BOOT_APP=none ;; esac
    case "$BOOT_MODE" in ""|null) BOOT_MODE=none ;; esac
    adb shell settings put global aerial_boot_app_componentname "$BOOT_APP" >/dev/null
    adb shell settings put global aerial_boot_app_mode "$BOOT_MODE" >/dev/null
    [ "$BOOT_MODE" = none ] && adb shell settings put system boot_app_mode boot_launcher >/dev/null
    adb shell settings put system boot_app_componentname "$PKG/.MainActivity" >/dev/null
    echo "TCL: the TV now opens 映湾桌面 at power-on."
  fi
fi
if [ "${KEEP_ADB:-0}" = 1 ]; then
  adb shell am broadcast -a "$PKG.CONFIG" -n "$PKG/.guard.ConfigReceiver" --ez keep_adb true >/dev/null
  echo "映湾桌面 will switch ADB debugging back on whenever the TV turns it off."
fi

if ! adb shell am start -W -n "$PKG/.MainActivity" | grep -q "Status: ok"; then
  echo "映湾桌面 did not start; Home was left untouched." >&2
  exit 1
fi

# Compose runs much smoother ahead-of-time compiled on TV chips: Home's tiles show in about half the
# time. For TVs the dex metadata above did not reach (Android 8 and older, a debug build, a refused
# install-multiple). After 映湾桌面's first start, not before: some firmwares compile "speed" as "speed-profile"
# (Xiaomi MiTV-MFTR0, Android 14), which needs the profile 映湾桌面 writes as it starts; compiled
# straight after the install it was left interpreted ("verify").
sleep 5
adb shell cmd package compile -m speed -f "$PKG" >/dev/null 2>&1 || true

# With CATEGORY_DEFAULT, as Home itself is resolved: on XGIMI m7642 (Android 9) a query without it
# lists Settings' FallbackHome too, and Android drops the default Home over the changed set (#767).
resolve_home() {
  adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME -c android.intent.category.DEFAULT \
    | tail -n 1 | tr -d '\r'
}

if [ "$MODE" = standard ]; then
  # Hisense VIDAA (MT9653, Android 11, #40) starts the launcher named in this property by explicit
  # component, past the HOME role and unseen by Home Guard. Firmwares that have it set; and where
  # it is empty but 聚好看 (com.jamdeo.tv.vod) is the launcher: VIDAA_TV MT9603 (Android 11, #1679)
  # left it empty, opened 聚好看 by explicit component on Home all the same, has no key filter for
  # the guard, and took the property (Home straight to 映湾桌面, kept over a reboot). The old value
  # is kept on the TV for restore.sh, "-" for empty.
  VT_HOME=$(adb shell getprop persist.vt.use_home_pkg | tr -d '\r')
  if [ -z "$VT_HOME" ] && adb shell pm path com.jamdeo.tv.vod 2>/dev/null | grep -q package:; then
    VT_HOME=-
  fi
  if [ -n "$VT_HOME" ] && [ "$VT_HOME" != "$PKG" ]; then
    adb shell settings put global aerial_vt_home_pkg "$VT_HOME"
    adb shell setprop persist.vt.use_home_pkg "$PKG"
    echo "Hisense: Home now opens 映湾桌面 instead of ${VT_HOME/#-/com.jamdeo.tv.vod}."
  fi
  # VIDAA on Android 14 (MT9655, 07.02.70 firmwares) also opens the app named here at power-on and
  # on wake (TileTransition's AppSwitchManager.switchToAppForSTR). With only the property above,
  # 聚好看 took the front for minutes after a cold boot and the guard lost the race; with both, the
  # boot went straight to Aerial: three TVs, each set by hand (#1274, #1495, #1727). Android 11
  # firmwares have it too: Vidda X75 Ultra (MT9653, 02.02.70) booted straight into CastBay Launcher with it
  # set by hand (#1788). Only where it is empty and 聚好看 is there; restore.sh empties it again
  # ("-" kept on the TV).
  if [ "${SDK:-0}" -ge 30 ] 2>/dev/null && adb shell pm path com.jamdeo.tv.vod 2>/dev/null | grep -q package: &&
     [ -z "$(adb shell getprop persist.sys.boot.source_pkg | tr -d '\r')" ]; then
    adb shell settings put global aerial_boot_source_pkg -
    adb shell setprop persist.sys.boot.source_pkg "$PKG"
    echo "Hisense: power-on opens 映湾桌面 (persist.sys.boot.source_pkg)."
  fi
  # Not on Xiaomi (PatchWall, com.mitv.tvhome installed): most firmwares ignore it, but one Android 9
  # set took it, PatchWall then ran as an ordinary app outside the home stack, and Xiaomi's short
  # press of the power key crashed its settings app and never put the TV to sleep (#848). Home
  # Guard takes over there as everywhere else on Xiaomi.
  if [ -z "$(adb shell pm path com.mitv.tvhome 2>/dev/null | tr -d '\r')" ]; then
    adb shell cmd role add-role-holder --user 0 android.app.role.HOME "$PKG" >/dev/null 2>&1 \
      || adb shell cmd package set-home-activity --user 0 "$PKG/.MainActivity" >/dev/null 2>&1 || true
  fi
  HOME_NOW=$(resolve_home)
  case "$HOME_NOW" in
    "$PKG"/*)
      echo "映湾桌面 is the home screen ($HOME_NOW)."
      exit 0 ;;
  esac
  echo "The firmware still sends Home to $HOME_NOW; turning on 映湾桌面 Home Guard."
fi

# 映湾桌面 switches the guard on itself when it starts (it has WRITE_SECURE_SETTINGS by now). Do it
# here as well, appending to the list so no other service is dropped.
CURRENT=$(adb shell settings get secure enabled_accessibility_services | tr -d '\r')
case "$CURRENT" in
  *"$GUARD"*) ;;
  null|"") adb shell settings put secure enabled_accessibility_services "$GUARD" ;;
  *) adb shell settings put secure enabled_accessibility_services "'$CURRENT:$GUARD'" ;;
esac
adb shell settings put secure accessibility_enabled 1

if wait_guard 6; then
  echo "Home Guard is running. Press Home on the remote."
  exit 0
fi
echo "Home Guard is enabled but Android has not started it; restarting 映湾桌面."
restart_yingwan
if wait_guard 8; then
  echo "Home Guard is running. Press Home on the remote."
  exit 0
fi
echo "Home Guard is enabled but Android has not started it." >&2
echo "Some TCL / Hisense firmwares block sideloaded accessibility services: allow 映湾桌面 under the" >&2
echo "TV's security app (自启动 / 无障碍 / 权限管理), then run this script again." >&2
exit 1

