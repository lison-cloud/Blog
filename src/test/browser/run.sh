#!/bin/sh
# Runs the browser checks (checks.js) in Chromium, Firefox and WebKit, inside Microsoft's Playwright
# image (pinned by digest; it holds Node and the three browsers of Playwright 1.65.1), against the
# blog already running at BLOG_URL (default http://localhost:8080/blog), for example:
#
#   docker compose down -v && docker compose up -d --wait db   # fresh seed data
#   ./mvnw verify cargo:run                                    # in another terminal
#   src/test/browser/run.sh                                    # or: run.sh firefox webkit
#
# The packages of package-lock.json are installed into the container on each run (nothing is written
# to this directory). Results go to target/browser-checks/: summary.json and, per engine,
# screenshots and ARIA snapshots. Exits non-zero if a check failed. Needs Docker; the container uses
# the host's network, so that localhost is the blog.
set -eu

image='mcr.microsoft.com/playwright:v1.65.1-noble@sha256:1507cbfc550a63a6b7396791ca4f00df17beb56342d2447b3f106c306f525579'
here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../../.." && pwd)
out="$root/target/browser-checks"
mkdir -p "$out"

exec docker run --rm --init --network host --ipc host \
  --user "$(id -u):$(id -g)" --env HOME=/tmp/home --env BLOG_URL --env OUT=/out \
  --volume "$here:/checks:ro" --volume "$out:/out" \
  "$image" sh -c '
    set -e
    mkdir -p /tmp/deps && cp /checks/package.json /checks/package-lock.json /tmp/deps/
    npm ci --prefix /tmp/deps --ignore-scripts --no-audit --no-fund --loglevel=error
    NODE_PATH=/tmp/deps/node_modules exec node /checks/checks.js "$@"' sh "$@"
