#!/bin/bash
# The quickest way to try it: your webcam stands in for the glasses. No Android, no Mac needed.
set -euo pipefail
cd "$(dirname "$0")/backend"
if [ ! -x .venv/bin/uvicorn ]; then
  echo "Installing the backend..."
  python3 -m venv .venv
  .venv/bin/pip install -q -r requirements.txt
fi
echo "This version guesses an age range or a shirt colour. The name search is taken out. Worried about your own photos? https://www.unface.tech"
echo "Open http://127.0.0.1:8000 and press \"Use my webcam\". Press Ctrl+C to stop."
exec .venv/bin/uvicorn app.main:app --port 8000 --no-access-log
