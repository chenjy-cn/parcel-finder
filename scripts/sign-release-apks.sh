#!/bin/bash
# 用户本地交互签名。只生成文件，不调用 adb，不读取旧 App 数据，不接受密码参数。
set +x
set -euo pipefail
umask 077
if [[ ! -t 0 || ! -t 1 || $# -ne 0 ]]; then
    printf '%s\n' '仅在本地终端无参数运行；密码只输入工具的交互提示，不使用管道或日志重定向。' >&2
    exit 1
fi

project_dir="$(cd "$(dirname "$0")/.." && pwd -P)"
signing_dir="$HOME/Library/Application Support/ParcelFinderSigning"
keystore_path="$signing_dir/parcel-finder-release.p12"
sdk_dir="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
build_tools="$sdk_dir/build-tools/35.0.0"
keytool_bin="$(/usr/libexec/java_home)/bin/keytool"

if [[ ! -f "$keystore_path" || -L "$keystore_path" || -L "$signing_dir" ||
      ! -O "$keystore_path" || ! -O "$signing_dir" ]]; then
    printf '%s\n' '未找到用户拥有的正式密钥，或路径为符号链接；停止，不回退到 Debug 签名。' >&2
    exit 1
fi
if [[ "$(stat -f '%Lp' "$signing_dir")" != 700 || "$(stat -f '%Lp' "$keystore_path")" != 600 ]]; then
    printf '%s\n' '请先人工确认签名目录权限为 700，密钥权限为 600。' >&2
    exit 1
fi
for tool in "$keytool_bin" "$build_tools/zipalign" "$build_tools/apksigner" "$build_tools/aapt2"; do
    [[ -x "$tool" ]] || { printf '缺少工具：%s\n' "$tool" >&2; exit 1; }
done

release_apk="$project_dir/app/build/outputs/apk/release/app-release-unsigned.apk"
rc_apk="$project_dir/app/build/outputs/apk/rc/app-rc-unsigned.apk"
check_identity() {
    local metadata
    metadata="$("$build_tools/aapt2" dump badging "$1")"
    [[ "$metadata" == *"package: name='$2'"* ]] || { printf '%s\n' 'APK applicationId 不符。' >&2; exit 1; }
    [[ "$metadata" != *'application-debuggable'* ]] || { printf '%s\n' '拒绝签名 debuggable APK。' >&2; exit 1; }
}
check_identity "$release_apk" com.example.parcelfinder
check_identity "$rc_apk" com.example.parcelfinder.rc

printf '%s\n' '将对本地已有的正式 Release 和 RC 产物签名；不会构建、安装或覆盖旧产物。' \
    '请先确认上述产物来自当前已审查的构建。工具会多次要求在本地输入密钥密码。'
printf '确认签名请输入 SIGN，其他输入取消：'
read -r confirmation
[[ "$confirmation" == SIGN ]] || { printf '%s\n' '已取消。'; exit 0; }

mkdir -p "$project_dir/outputs"
output_dir="$(mktemp -d "$project_dir/outputs/release-signing.XXXXXX")"
# 只导出公开证书，用于拒绝 Debug 密钥和核对两个最终产物的签名指纹。
"$keytool_bin" -exportcert -rfc -keystore "$keystore_path" -storetype PKCS12 \
    -alias parcel-finder-release -file "$output_dir/release-certificate.pem"
subject="$(openssl x509 -in "$output_dir/release-certificate.pem" -noout -subject -nameopt RFC2253)"
[[ "$subject" == 'subject=CN=ParcelFinder Release' ]] || {
    printf '%s\n' '证书名称与经用户确认的正式身份不一致，停止。' >&2; exit 1;
}
expected_fingerprint="$(openssl x509 -in "$output_dir/release-certificate.pem" -noout -fingerprint -sha256 |
    cut -d= -f2 | tr -d ':' | tr '[:upper:]' '[:lower:]')"

sign_one() {
    local input="$1" name="$2" expected_id="$3" report actual_fingerprint
    "$build_tools/zipalign" -P 16 4 "$input" "$output_dir/$name-aligned.apk"
    "$build_tools/apksigner" sign --ks "$keystore_path" --ks-key-alias parcel-finder-release \
        --out "$output_dir/$name.apk" "$output_dir/$name-aligned.apk"
    report="$("$build_tools/apksigner" verify --verbose --print-certs "$output_dir/$name.apk")"
    actual_fingerprint="$(printf '%s\n' "$report" | sed -n 's/^Signer #1 certificate SHA-256 digest: //p')"
    [[ "$actual_fingerprint" == "$expected_fingerprint" ]] || { printf '%s\n' '签名指纹不符，停止。' >&2; exit 1; }
    "$build_tools/zipalign" -c -P 16 4 "$output_dir/$name.apk"
    check_identity "$output_dir/$name.apk" "$expected_id"
    printf '%s\n' "$report"
    "$build_tools/aapt2" dump badging "$output_dir/$name.apk" |
        sed -n '/^package:/p; /^application-label:/p'
    shasum -a 256 "$output_dir/$name.apk"
    stat -f '文件大小：%z bytes' "$output_dir/$name.apk"
}
sign_one "$release_apk" parcel-finder-release com.example.parcelfinder
sign_one "$rc_apk" parcel-finder-rc-acceptance com.example.parcelfinder.rc
printf '两个已签名产物已验证，目录：%s\n' "$output_dir"
printf '%s\n' '尚未安装。正式包禁止覆盖当前手机旧 App；下一步先核对 RC 身份和签名，再单独安装验收版。'
