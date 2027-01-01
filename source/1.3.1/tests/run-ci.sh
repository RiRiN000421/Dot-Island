#!/usr/bin/env bash
set -eu
out=$(mktemp -d)/checks.jar
trap 'rm -f "$out"' EXIT
d=app/src/main/java/com/example/nothingisland
lib=$(dirname "$(dirname "$(readlink -f "$(command -v gradle)")")")/lib
files=("$d"/{ChargeInfo,ReleasePolicy,ExpandedText,GlassOptics,ClockHints,LiveEvents,ScreenCare,ChatPolicy,ActivityHints,IslandMotion,PauseTimer,SeekWindow,DotMeter}.kt tests/*.kt)
if command -v kotlinc >/dev/null; then
 kotlinc "${files[@]}" -include-runtime -d $out
else
 stdlib=$(find "$lib" -name 'kotlin-stdlib-[0-9]*.jar'|head -1)
 java -cp "$lib/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -classpath "$stdlib" -d $out "${files[@]}"
fi
for name in ChargeInfoTest ReleasePolicyTest ExpandedTextTest GlassOpticsTest ClockHintsTest LiveEventsTest ScreenCareTest ChatPolicyTest ActivityHintsTest IslandMotionTest PauseTimerTest SeekWindowTest DotMeterTest; do
 java -cp "$out:$lib/*" com.example.nothingisland.${name}Kt
done
