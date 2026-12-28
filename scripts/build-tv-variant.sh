#!/usr/bin/env bash
# SPDX-License-Identifier: LicenseRef-MITNC-1.1
# Copyright (c) 2026 AsukaYaka
set -euo pipefail
variant=${1:?expected regular or legacy}
shift
case "$variant" in
  legacy) exec bash scripts/gradle-lock.sh "$@" -Pani.android.legacy=true ;;
  regular) ;;
  *) echo "Unsupported TV variant: $variant" >&2; exit 1 ;;
esac

# AGP submits a worker for each split APK. Serialize the regular build and
# collect a bounded diagnostic if packaging stops reporting progress on CI.
watch_packaging() {
  local log=.build.lock/output.log pid
  until grep -q '^> Task :app:android:packageDefaultTvRelease$' "$log" 2>/dev/null; do sleep 15; done
  sleep 180
  grep -q '^> Task :app:android:assembleDefaultTvRelease' "$log" && return 0
  echo '::warning::Regular TV packaging has taken over three minutes'
  df -h .
  free -m
  for pid in $(jps -l | awk '$2 == "org.gradle.launcher.daemon.bootstrap.GradleDaemon" {print $1}'); do
    timeout 10s jstat -gcutil "$pid" 1000 3 || true
    timeout 15s jcmd "$pid" Thread.print |
      grep -E 'java.lang.Thread.State|^\s+at .*([Pp]ackag|[Ss]ign|zipflinger|apkzlib)|deadlock' |
      sort | uniq -c | head -100 || true
  done
}
if [[ "${GITHUB_ACTIONS:-}" == true ]]; then
  # Keep the watcher and its sleep in one process group for cleanup.
  set -m
  watch_packaging &
  watcher=$!
  set +m
  trap 'kill -- "-$watcher" 2>/dev/null || true' EXIT
fi
bash scripts/gradle-lock.sh "$@" --max-workers=1
