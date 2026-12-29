#!/bin/sh
# Offline smoke test on synthetic media only. Does not access provider streams.
set -eu
for tool in gst-launch-1.0 gst-inspect-1.0; do
  command -v "$tool" >/dev/null 2>&1 || { echo "Missing $tool" >&2; exit 1; }
done
for plugin in videotestsrc fakesink audiotestsrc opusenc oggmux oggdemux opusdec; do
  gst-inspect-1.0 "$plugin" >/dev/null 2>&1 || { echo "Missing GStreamer element: $plugin" >&2; exit 1; }
done
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT HUP INT TERM
gst-launch-1.0 --version | head -2
gst-launch-1.0 -q videotestsrc num-buffers=90 ! video/x-raw,width=320,height=240,framerate=30/1 ! fakesink sync=false
gst-launch-1.0 -q audiotestsrc num-buffers=100 ! opusenc ! oggmux ! filesink location="$work/synthetic.ogg"
gst-launch-1.0 -q filesrc location="$work/synthetic.ogg" ! oggdemux ! opusdec ! fakesink sync=false
echo 'Synthetic video pipeline and open audio roundtrip: OK'
