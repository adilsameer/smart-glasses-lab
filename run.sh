#!/bin/bash
# Starts everything: Python backend, Android emulator, the app and the live page.
#   ./run.sh            simulated glasses in an emulator
#   ./run.sh --webcam   same, with this Mac's camera as the live view
# With a phone plugged in over USB (ANDROID_SERIAL=<id> if there are several), it uses the phone.
set -euo pipefail
cd "$(dirname "$0")"
root=$PWD
port=8000
sdk="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
adb="$sdk/platform-tools/adb"
avd=object_finder
image="system-images;android-33;google_apis;arm64-v8a"
export ANDROID_HOME="$sdk"
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home}"
case "$(uname -m)" in x86_64) image="${image/arm64-v8a/x86_64}" ;; esac
camera=virtualscene
case "${1:-}" in
  "") ;;
  --webcam) camera=webcam0 ;;
  *) echo "Usage: ./run.sh [--webcam]" >&2; exit 2 ;;
esac
mkdir -p .run

# Runs again if the last install was cut short or the requirements changed.
if ! cmp -s backend/requirements.txt backend/.venv/installed.txt; then
  python3 -c 'import sys; sys.exit(sys.version_info < (3, 12))' || { echo "Python 3.12 or newer is needed; python3 is $(python3 --version 2>&1)." >&2; exit 1; }
  echo "Installing the backend..."
  [ -x backend/.venv/bin/python ] || python3 -m venv backend/.venv
  backend/.venv/bin/python -m pip install -q -r backend/requirements.txt
  cp backend/requirements.txt backend/.venv/installed.txt
fi

if lsof -nP -iTCP:$port -sTCP:LISTEN >/dev/null; then
  echo "Port $port is already in use. Stop that program first (another run.sh?)." >&2
  exit 1
fi
(cd backend && exec .venv/bin/uvicorn app.main:app --port $port --no-access-log) &
backend=$!
trap 'kill $backend 2>/dev/null || true' EXIT
until curl -fs "http://127.0.0.1:$port/state" >/dev/null; do
  kill -0 $backend 2>/dev/null || { echo "The backend did not start; see above." >&2; exit 1; }
  sleep 0.5
done

"$adb" start-server >/dev/null 2>&1
devices=$("$adb" devices | awk 'NR>1 && $2=="device"' | wc -l)
if [ "$devices" -gt 1 ] && [ -z "${ANDROID_SERIAL:-}" ]; then
  echo "Several devices are connected. Pick one with ANDROID_SERIAL=<id> ./run.sh" >&2
  "$adb" devices >&2
  exit 1
fi
emulator=
if [ "$devices" -eq 0 ]; then
  if ! "$sdk/emulator/emulator" -list-avds | grep -qx $avd; then
    echo "Creating the emulator..."
    # `yes` always dies of a broken pipe here, which pipefail would take for a failure.
    (yes || true) | "$sdk/cmdline-tools/latest/bin/sdkmanager" "$image" >/dev/null
    echo no | "$sdk/cmdline-tools/latest/bin/avdmanager" create avd -n $avd -k "$image" -d pixel_7 >/dev/null
  fi
  echo "Starting the emulator..."
  nohup "$sdk/emulator/emulator" -avd $avd -no-snapshot-save -camera-back $camera >.run/emulator.log 2>&1 &
  emulator=$!
elif [ "$camera" = webcam0 ]; then
  echo "Note: a device is already running. Close the emulator first for --webcam to take effect."
fi
until [ "$("$adb" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; do
  [ -z "$emulator" ] || kill -0 "$emulator" 2>/dev/null || { echo "The emulator did not start; see .run/emulator.log" >&2; exit 1; }
  sleep 1
done

"$adb" reverse tcp:$port tcp:$port >/dev/null
echo "Building and installing the app..."
[ -f android/local.properties ] || echo "sdk.dir=$sdk" >android/local.properties
(cd android && ./gradlew -q :app:assembleDebug)
"$adb" install -r "$root/android/app/build/outputs/apk/debug/app-debug.apk" >/dev/null
view=()
if [ "$camera" = webcam0 ]; then
  "$adb" shell pm grant dev.objectfinder android.permission.CAMERA
  view=(--ez live_camera true)
fi
"$adb" shell am start -n dev.objectfinder/.MainActivity ${view[@]+"${view[@]}"} >/dev/null
open "http://127.0.0.1:$port"
echo
echo "Ready. Live page: http://127.0.0.1:$port   Press Ctrl+C to stop the backend."
wait $backend
