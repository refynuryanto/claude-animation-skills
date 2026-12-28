#!/usr/bin/env bash
# Mengunggah hasil build ke hosting lewat FTPS. Pakai: FTP_HOST FTP_USER FTP_DIR LFTP_PASSWORD deploy/ftp.sh <folder>
# Tidak pernah menghapus berkas, dan menolak folder yang tampaknya berisi situs lain.
set -euo pipefail
fail() { echo "::error::$1"; exit 1; }

if [[ -z "${FTP_HOST:-}${FTP_USER:-}${FTP_DIR:-}${LFTP_PASSWORD:-}" ]]; then
    echo "::notice::Data FTP belum diisi di Secrets, jadi panel hanya dibangun dan tidak diunggah."
    exit 0
fi
for name in FTP_HOST FTP_USER FTP_DIR LFTP_PASSWORD; do
    [[ -n "${!name:-}" ]] || fail "Secret ${name/LFTP/FTP} belum diisi."
    [[ "${!name}" != *$'\n'* ]] || fail "Secret ${name/LFTP/FTP} berisi baris baru. Isi ulang."
done
[[ "$FTP_DIR$FTP_USER$FTP_HOST" != *[\"\'\\\;\ ]* ]] || fail "FTP_HOST, FTP_USER, atau FTP_DIR berisi spasi atau tanda kutip."

ftp() {
    lftp -c "set cmd:fail-exit yes; set net:max-retries 2; set net:timeout 20; set ftp:ssl-force yes; set ftp:ssl-protect-data yes;
        ${FTP_CA:+set ssl:ca-file \"$FTP_CA\";}
        open --user \"$FTP_USER\" --env-password \"ftp://$FTP_HOST\"; $1"
}
files=$(ftp "cd \"$FTP_DIR\"; cls -1a") || fail "Tidak bisa masuk atau membuka folder FTP. Periksa keempat Secret; penyebabnya ada di baris di atas."
if grep -qE '(^|/)(index\.(html?|php)|wp-config\.php)$' <<<"$files" && ! grep -qE '(^|/)slw-panel\.txt$' <<<"$files"; then
    fail "Folder tujuan sudah berisi situs lain, jadi tidak ada yang diunggah. Periksa FTP_DIR, atau hapus halaman bawaan hosting di folder itu."
fi
# Penanda dan aset lebih dulu, halaman belakangan: panel tidak pernah menunjuk aset yang belum ada.
ftp "cd \"$FTP_DIR\"; put \"$1/slw-panel.txt\"; mirror -R --no-perms \"$1/_next\" _next; mirror -R --no-perms \"$1\" ."
echo "Panel terunggah."
