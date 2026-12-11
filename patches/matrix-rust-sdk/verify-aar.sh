#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-only

set -euo pipefail
export LC_ALL=C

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

subscription_method=uniffi_matrix_sdk_ffi_fn_method_client_set_image_pack_enabled_globally
subscription_checksum=uniffi_matrix_sdk_ffi_checksum_method_client_set_image_pack_enabled_globally
for abi in "$@"; do
    case "$abi" in
        arm64-v8a) elf_class=ELF64; elf_machine=AArch64 ;;
        armeabi-v7a) elf_class=ELF32; elf_machine=ARM ;;
        x86) elf_class=ELF32; elf_machine='Intel 80386' ;;
        x86_64) elf_class=ELF64; elf_machine='Advanced Micro Devices X86-64' ;;
        *) echo "Unsupported Android ABI: $abi" >&2; exit 1 ;;
    esac
    library="$scratch/libmatrix_sdk_ffi.so"
    unzip -p "$aar" "jni/$abi/libmatrix_sdk_ffi.so" > "$library"
    if ! readelf -h "$library" | awk -v class="$elf_class" -v machine="$elf_machine" '
        $1 == "Class:" && $2 == class { class_matches = 1 }
        $1 == "Machine:" {
            sub(/^[[:space:]]*Machine:[[:space:]]*/, "")
            if ($0 == machine) machine_matches = 1
        }
        $1 == "Type:" && $2 == "DYN" { is_shared_object = 1 }
        END { exit !(class_matches && machine_matches && is_shared_object) }
    '; then
        echo "The SDK native library for $abi is not a matching ELF shared object" >&2
        exit 1
    fi
    if [[ "$elf_class" == ELF64 ]]; then
        program_headers=$(readelf --program-headers --wide "$library")
        if ! awk '$1 == "LOAD" { print $NF }' <<< "$program_headers" | (
            found=false
            while read -r alignment; do
                [[ "$alignment" =~ ^0x[0-9a-fA-F]+$ ]] && (( alignment >= 0x4000 )) || exit 1
                found=true
            done
            "$found"
        ); then
            echo "The SDK native library for $abi has invalid 16 KiB load segment alignment" >&2
            exit 1
        fi
    fi
    if ! readelf --dyn-syms --wide "$library" | awk -v method="$subscription_method" -v checksum="$subscription_checksum" '
        $4 == "FUNC" && $5 == "GLOBAL" && $6 == "DEFAULT" && $7 != "UND" {
            if ($8 == method) method_found = 1
            if ($8 == checksum) checksum_found = 1
        }
        END { exit !(method_found && checksum_found) }
    '; then
        echo "The SDK native library for $abi does not expose the image pack subscription binding" >&2
        exit 1
    fi
done

printf 'Verified favourite order and image pack subscription bindings and native libraries for %s\n' "$*"
