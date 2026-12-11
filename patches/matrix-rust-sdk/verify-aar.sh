#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-only

set -euo pipefail

if (( $# < 1 )); then
    echo "Usage: $0 AAR [ABI ...]" >&2
    exit 2
fi

aar=$1
shift
if (( $# == 0 )); then
    set -- arm64-v8a armeabi-v7a x86 x86_64
fi

aar_entries=$(unzip -Z1 "$aar")
for abi in "$@"; do
    if ! grep -Fxq "jni/$abi/libmatrix_sdk_ffi.so" <<< "$aar_entries"; then
        echo "Missing libmatrix_sdk_ffi.so for $abi" >&2
        exit 1
    fi
done

scratch=$(mktemp -d)
trap 'rm -rf -- "$scratch"' EXIT
unzip -p "$aar" classes.jar > "$scratch/classes.jar"
javap_output=$("${JAVA_HOME:+$JAVA_HOME/bin/}javap" -classpath "$scratch/classes.jar" org.matrix.rustcomponents.sdk.RoomInfo)
if ! grep -Fq 'java.lang.Double getFavouriteOrder();' <<< "$javap_output"; then
    echo "The SDK binding does not expose RoomInfo.favouriteOrder" >&2
    exit 1
fi

javap_output=$("${JAVA_HOME:+$JAVA_HOME/bin/}javap" -classpath "$scratch/classes.jar" org.matrix.rustcomponents.sdk.Client)
if ! grep -Fq 'setImagePackEnabledGlobally(java.lang.String, java.lang.String, boolean,' <<< "$javap_output"; then
    echo "The SDK binding does not expose Client.setImagePackEnabledGlobally" >&2
    exit 1
fi

printf 'Verified favourite order and image pack subscription bindings and native libraries for %s\n' "$*"
