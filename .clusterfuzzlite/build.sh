#!/bin/bash -eu
# Copyright 2026 Better Sober Authors
# SPDX-License-Identifier: GPL-3.0-or-later

./gradlew :app:testDebugUnitTestClasses --no-daemon

mkdir -p "$OUT/classes"
javac -cp "$JAZZER_API_PATH:app/build/tmp/kotlin-classes/debug" \
    -d "$OUT/classes" \
    .clusterfuzzlite/BackupFuzzer.java

cp -r app/build/tmp/kotlin-classes/debug/* "$OUT/classes/"

cat >"$OUT/BackupFuzzer" <<'EOF'
#!/bin/sh
# LLVMFuzzerTestOneInput for ClusterFuzzLite Jazzer launcher.
this_dir=$(dirname "$0")
LD_LIBRARY_PATH="$JVM_LD_LIBRARY_PATH:$this_dir" \
exec "$this_dir/jazzer_driver" \
    --agent_path="$this_dir/jazzer_agent_deploy.jar" \
    --cp="$this_dir/classes" \
    --target_class=BackupFuzzer \
    --jvm_args="-Xmx1024m" \
    "$@"
EOF
chmod +x "$OUT/BackupFuzzer"
