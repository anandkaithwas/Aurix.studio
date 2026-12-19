#!/usr/bin/env bash
# Runs the unit tests that failed in the last :app:testDebugUnitTest once more, on their own. A few depend on live
# services or on timing; one that is really broken fails again, and so does the build. Names every test that needed it.
set -euo pipefail
cd "$(dirname "$0")/.."
results=app/build/test-results/testDebugUnitTest
most=10 # more than this isn't chance

failed="$(python3 - "$results" <<'PY'
import glob, sys
import xml.etree.ElementTree as ET
for f in sorted(glob.glob(sys.argv[1] + "/*.xml")):
    for t in ET.parse(f).getroot().iter("testcase"):
        if t.find("failure") is not None or t.find("error") is not None:
            print(t.get("classname") + "." + t.get("name"))
PY
)"
if [ -z "$failed" ]; then echo "::error::The tests failed without a failed test (did they compile?)"; exit 1; fi
count="$(wc -l <<< "$failed")"
if [ "$count" -gt "$most" ]; then echo "::error::$count tests failed"; exit 1; fi

args=()
while IFS= read -r t; do args+=(--tests "$t"); echo "Again: $t"; done <<< "$failed"
./gradlew :app:testDebugUnitTest --no-daemon --continue "${args[@]}"
while IFS= read -r t; do echo "::warning::Passed only the second time: $t"; done <<< "$failed"
