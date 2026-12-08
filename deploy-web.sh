#!/bin/bash
# Builds the web version of Kalulu, pointed at your online server.
#
#   bash deploy-web.sh https://kalulu-backend.onrender.com
#
# Then drag the folder app/build/web onto https://app.netlify.com/drop
cd "$(dirname "$0")/app"
API="$1"
if [ -z "$API" ]; then
  echo "Give your server's address, e.g.:  bash deploy-web.sh https://kalulu-backend.onrender.com"
  exit 1
fi
API="${API%/}"
flutter build web --release --dart-define=API_URL="$API" || exit 1
echo ""
echo "Done. Now drag this folder onto https://app.netlify.com/drop :"
echo "  $(pwd)/build/web"
open "$(pwd)/build" 2>/dev/null
