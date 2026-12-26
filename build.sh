#!/bin/bash
# JDK8=/path/to/jdk8 PROGUARD=/path/to/proguard ./build.sh
set -e
cd "$(dirname "$0")"
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
[ -x "$JDK8/bin/javac" ] || { echo "JDK8 has to point to a JDK 8"; exit 1; }
[ -f "$PROGUARD/lib/proguard.jar" ] || { echo "PROGUARD has to point to ProGuard 7"; exit 1; }

rm -rf out
mkdir -p out/classes out/jar
"$JDK8/bin/javac" -nowarn -encoding UTF-8 -g:none -source 1.3 -target 1.3 -bootclasspath lib/api.jar -extdirs "" \
    -d out/classes $(find src -name '*.java') 2>&1 | grep -v -E '^warning|^Note|^[0-9]+ warning' || true

# some optimizations are off, they put in calls that CLDC doesn't have
"$JDK8/bin/java" -jar "$PROGUARD/lib/proguard.jar" -injars out/classes -outjars out/small.jar -libraryjars lib/api.jar \
    -microedition -dontusemixedcaseclassnames -keep "public class ktracker.KTracker { public <init>(); }" -dontnote \
    -optimizationpasses 3 -repackageclasses "''" -allowaccessmodification \
    -optimizations '!code/simplification/cast,!code/simplification/object,!field/*,!class/merging/*,!code/allocation/variable'

(cd out/jar && "$JDK8/bin/jar" xf ../small.jar && rm -rf META-INF)
cp res/icon.png LICENSE.txt out/jar/
"$JDK8/bin/jar" cfm KTracker.jar manifest.txt -C out/jar .
python3 check.py KTracker.jar
{ grep -v Manifest-Version manifest.txt; echo "MIDlet-Jar-URL: KTracker.jar"; echo "MIDlet-Jar-Size: $(wc -c < KTracker.jar | tr -d ' ')"; } > KTracker.jad
ls -l KTracker.jar
