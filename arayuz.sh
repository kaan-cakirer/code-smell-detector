#!/bin/sh
# Grafik arayuzu acar. Istege bagli olarak analiz edilecek yol verilebilir:
#   ./arayuz.sh ornekler/kucuk-ornek/classes
cd "$(dirname "$0")" || exit 1
[ -d out ] || ./derle.sh || exit 1
exec java -cp lib/asm-9.7.jar:out AnalizPenceresi "$@"
