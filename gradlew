#!/usr/bin/env sh
set -eu
if command -v gradle >/dev/null 2>&1; then exec gradle "$@"; fi
echo "Gradle is required. Use the GitHub Actions workflow or install Gradle 8.11+." >&2
exit 1
