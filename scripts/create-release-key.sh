#!/bin/bash
# 只由用户在本地终端运行；不接收密码参数，不读取其他项目密钥，不自动签名或安装。
set +x
set -euo pipefail
umask 077

if [[ ! -t 0 || ! -t 1 ]]; then
    printf '%s\n' '请在 Mac 本地交互终端运行，不要通过聊天、管道或日志重定向输入密码。' >&2
    exit 1
fi
if [[ $# -ne 0 ]]; then
    printf '%s\n' '此脚本不接受参数；不要在命令行传递密码。' >&2
    exit 1
fi

signing_dir="$HOME/Library/Application Support/ParcelFinderSigning"
keystore_path="$signing_dir/parcel-finder-release.p12"
if [[ -e "$keystore_path" || -L "$keystore_path" ]]; then
    printf '%s\n' '签名文件已存在：停止，绝不覆盖。请确认现有密钥用途。' >&2
    exit 1
fi
if [[ -L "$signing_dir" ]]; then
    printf '%s\n' '签名目录是符号链接，停止。' >&2
    exit 1
fi
if [[ -e "$signing_dir" ]] && { [[ ! -d "$signing_dir" || ! -O "$signing_dir" ]] ||
    [[ "$(stat -f '%Lp' "$signing_dir")" != 700 ]]; }; then
    printf '%s\n' '已有签名目录的所有者或权限不符合要求，停止；请人工检查。' >&2
    exit 1
fi

keytool_bin="$(/usr/libexec/java_home)/bin/keytool"
[[ -x "$keytool_bin" ]] || { printf '%s\n' '未找到 JDK keytool。' >&2; exit 1; }
printf '%s\n' \
    "拟创建：$keystore_path" \
    '证书公开名称拟为 CN=ParcelFinder Release；不包含姓名、家庭地址或邮箱。' \
    '格式 PKCS12；RSA 3072；有效期 10000 天；别名 parcel-finder-release。' \
    '这是长期发布身份。请确认该名称，并使用密码管理器准备强密码。' \
    '密码只在随后 keytool 的隐藏输入提示中输入，不发送到聊天。' \
    '创建后请另行安全备份密钥与密码；本脚本不会代为完成备份。'
printf '确认创建请输入 CREATE，其他输入取消：'
read -r confirmation
[[ "$confirmation" == CREATE ]] || { printf '%s\n' '已取消，未创建密钥。'; exit 0; }

if [[ ! -d "$signing_dir" ]]; then mkdir -m 700 "$signing_dir"; fi
"$keytool_bin" -genkeypair -keystore "$keystore_path" -storetype PKCS12 \
    -alias parcel-finder-release -keyalg RSA -keysize 3072 -validity 10000 \
    -dname 'CN=ParcelFinder Release'
[[ -s "$keystore_path" ]] || { printf '%s\n' '密钥未成功生成。' >&2; exit 1; }
chmod 600 "$keystore_path"
printf '%s\n' '密钥创建完成。尚未签名或安装 APK；请安全备份，并只反馈创建结果，不发送密码或密钥。'
