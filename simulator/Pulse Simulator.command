#!/bin/bash
# Double-click this file to open the Ola Pulse HMI Simulator in your browser.
# It starts a tiny local web server (only on your own Mac) and opens the page.
# Everything stays on your machine — nothing is uploaded anywhere.
cd "$(dirname "$0")"
PORT=8777
echo "Starting the Pulse HMI Simulator…"
# Start the local server (ignore the error if it is already running on this port)
python3 -m http.server "$PORT" --bind 127.0.0.1 >/tmp/pulse-simulator.log 2>&1 &
sleep 1
open "http://127.0.0.1:$PORT/"
echo ""
echo "  Pulse HMI Simulator is now open in your browser:"
echo "      http://127.0.0.1:$PORT/"
echo ""
echo "  Leave this Terminal window open while you use it."
echo "  To stop the simulator, close this window."
