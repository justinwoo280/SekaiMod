#!/usr/bin/env bash
# Validate PreviewRelease on an ephemeral Linux x86_64 Android runner.
set -euo pipefail
trap 'echo "Preview validation failed at line $LINENO" >&2' ERR
test "$(uname -sm)" = 'Linux x86_64'
test "$(git rev-parse --is-shallow-repository)" = false
[[ -z ${KEYSTORE_PASS+x} && -z ${LOCAL_PROPERTIES+x} && ! -e local.properties && ! -e sekai-release.keystore ]]
test ! -e app/libs/libcore.aar
[[ ! -e ../sing-box && ! -e ../libneko ]]
mkdir verification
report=$PWD/verification
work=$(mktemp -d)
cleanup() {
  # Go makes downloaded module directories read-only by default. Limit
  # permission changes to this job's temporary tree, without following links.
  find "$work" -type d ! -writable -exec chmod u+w -- {} +
  rm -rf -- "$work"
}
trap cleanup EXIT

for jdk in "${JAVA_HOME:-}" /usr/lib/jvm/*17* "$HOME"/.sdkman/candidates/java/17*; do
  if [[ -n $jdk && -x "$jdk/bin/javac" && $("$jdk/bin/javac" -version 2>&1) == 'javac 17.'* ]]; then
    export JAVA_HOME=$jdk
    break
  fi
done
export PATH="${JAVA_HOME:?Missing JDK 17}/bin:$PATH"
javac -version | grep '^javac 17\.'
export ANDROID_SDK_ROOT=${ANDROID_HOME:?Missing Android SDK}
export GRADLE_USER_HOME=$work/gradle BUILD_PLUGIN=none
export GOPATH=$work/gopath GOCACHE=$work/go-cache GOWORK=off GOTOOLCHAIN=local
export GONOPROXY=github.com/justinwoo280/cronet-go
export PATH="$work/go/bin:$GOPATH/bin:$PATH"
curl -fsSL --retry 3 https://go.dev/dl/go1.27.4.linux-amd64.tar.gz -o "$work/go.tgz"
echo "7226736c2339719cda28fbf3a54d71aa63bcefe376e98cef00034268dab24840  $work/go.tgz" | sha256sum -c -
tar -xzf "$work/go.tgz" -C "$work"
go version | grep -Fx 'go version go1.27.4 linux/amd64'
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/26.1.10909125"
if [[ ! -f "$ANDROID_NDK_HOME/source.properties" ]]; then
  curl -fsSL --retry 3 https://dl.google.com/android/repository/android-ndk-r26b-linux.zip -o "$work/ndk.zip"
  echo "ad73c0370f0b0a87d1671ed2fd5a9ac9acfd1eb5c43a7fbfbd330f85d19dd632  $work/ndk.zip" | sha256sum -c -
  unzip -q "$work/ndk.zip" -d "$work"
  export ANDROID_NDK_HOME=$work/android-ndk-r26b
fi
grep -F '26.1.10909125' "$ANDROID_NDK_HOME/source.properties"
export NDK=$ANDROID_NDK_HOME

# Stop before binding if a dependency checkout or tool bootstrap failed.
source buildScript/lib/core/get_source_env.sh
bash -e buildScript/lib/core/init.sh
test "$(git -C ../sing-box rev-parse HEAD)" = "$COMMIT_SING_BOX"
test "$(git -C ../libneko rev-parse HEAD)" = "$COMMIT_LIBNEKO"
test "$(git -C ../sing-box rev-parse --is-shallow-repository)" = false
git -C ../sing-box describe --tags
go version -m "$GOPATH/bin/gomobile" > "$report/gomobile.txt"
go -C libcore mod download
go -C libcore mod verify
go -C libcore list -mod=readonly -m -f '{{.Path}} {{.Version}} {{with .Replace}}{{.Path}} {{.Version}}{{end}}' \
  github.com/justinwoo280/sing-ewp github.com/ebitengine/purego github.com/sagernet/cronet-go \
  github.com/sagernet/cronet-go/all github.com/sagernet/cronet-go/lib/android_{386,amd64,arm,arm64} > "$report/modules.txt"
for arch in 386 amd64 arm arm64; do
  dir=$(go -C libcore list -mod=readonly -m -f '{{.Dir}}' "github.com/sagernet/cronet-go/lib/android_$arch")
  sha256sum "${dir:?}/libcronet.a" >> "$report/cronet.sha256"
done
bash -e buildScript/lib/core/build.sh

# The Android tests export the actual serialized configurations for the Go tests.
mkdir "$work/fixtures"
export SEKAIMOD_XHTTP_FIXTURES=$work/fixtures
export SEKAIMOD_CONFIG14_FIXTURE=$work/fixtures/config14.json
export SEKAIMOD_PROTOCOL_FIXTURE=$work/fixtures/protocol14.json
export SEKAIMOD_ROUTING_FIXTURE=$work/fixtures/routing.json
printf 'sdk.dir=%s\n' "$ANDROID_HOME" >local.properties
./run init action gradle
./gradlew --no-daemon --max-workers=4 --stacktrace app:testPreviewReleaseUnitTest app:assemblePreviewRelease

export CGO_ENABLED=1 CC=clang CXX=clang++ GOFLAGS=-mod=readonly
linker=$(bash buildScript/init/cronet_ld.sh)
export CGO_LDFLAGS="-fuse-ld=$linker -Wl,-z,max-page-size=16384"
tags=$(cat libcore/build_tags)
test_core() {
  local label=$1
  shift
  if ! go -C libcore test -json -count=1 -timeout=5m "$@" > "$report/$label.jsonl"; then
    tail -n 50 "$report/$label.jsonl"
    return 1
  fi
}
for mode in core browser; do
  flags=$tags
  if [[ $mode == browser ]]; then flags+=,with_cronet,with_cronet_test; fi
  go -C libcore vet -tags "$flags" ./...
  go -C libcore build -tags "$flags" ./...
  test_core "$mode" -tags "$flags" ./...
done
test_core lwip -tags "$tags" -run '^TestLWIP' github.com/sagernet/sing-tun
test_core race -race -tags "$tags" ./...
git diff --exit-code -- libcore/go.mod libcore/go.sum
python3 buildScript/ci/check-preview.py
