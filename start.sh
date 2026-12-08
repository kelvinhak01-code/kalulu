#!/bin/bash
# Kalulu: start the server and the app with one command.
#
#   bash start.sh            -> iPhone 17 simulator
#   bash start.sh android    -> Pixel Android emulator
#
# Press q in this window to quit the app. The server stops with it.

cd "$(dirname "$0")"
ROOT="$(pwd)"
TARGET="${1:-iphone}"
STARTED_SERVER=""

server_up() { curl -s -o /dev/null --max-time 2 http://localhost:8080; }

stop_server() {
  if [ -n "$STARTED_SERVER" ]; then
    echo ""
    echo "Stopping the Kalulu server..."
    kill "$STARTED_SERVER" 2>/dev/null
  fi
}
trap stop_server EXIT

# 1. Server
if server_up; then
  echo "The Kalulu server is already running."
else
  echo "Starting the Kalulu server (details go to backend/server.log)..."
  cd "$ROOT/backend"
  if [ -f target/kalulu-backend-0.1.0.jar ]; then
    java -jar target/kalulu-backend-0.1.0.jar > server.log 2>&1 &
  else
    mvn -q spring-boot:run > server.log 2>&1 &
  fi
  STARTED_SERVER=$!
  cd "$ROOT"

  for i in $(seq 1 90); do
    if server_up; then break; fi
    if ! kill -0 "$STARTED_SERVER" 2>/dev/null; then
      echo "The server stopped with an error. Last lines of backend/server.log:"
      tail -n 20 "$ROOT/backend/server.log"
      exit 1
    fi
    sleep 1
  done
  if ! server_up; then
    echo "The server didn't start within 90 seconds. See backend/server.log."
    exit 1
  fi
  echo "Server is running on http://localhost:8080"
fi

# 2. Phone + app
cd "$ROOT/app"
if [ "$TARGET" = "android" ]; then
  if ! flutter devices 2>/dev/null | grep -q emulator-; then
    echo "Starting the Android emulator..."
    flutter emulators --launch Pixel_API_36
    for i in $(seq 1 120); do
      flutter devices 2>/dev/null | grep -q emulator- && break
      sleep 2
    done
  fi
  DEVICE=$(flutter devices 2>/dev/null | grep -o 'emulator-[0-9]*' | head -n 1)
  flutter run -d "$DEVICE" --dart-define=API_URL=http://10.0.2.2:8080
else
  echo "Opening the iPhone 17 simulator..."
  xcrun simctl boot "iPhone 17" 2>/dev/null
  open -a Simulator 2>/dev/null
  flutter run -d "iPhone 17" --dart-define=API_URL=http://localhost:8080
fi
