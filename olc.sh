#!/bin/sh
# Komut satiri araci. Ornek:
#   ./olc.sh ornekler/kucuk-ornek/classes -v
#   ./olc.sh ornekler/buyuk-ornek/commons-lang-classes -csv sonuclar/commons-lang.csv
cd "$(dirname "$0")" || exit 1
[ -d out ] || ./derle.sh || exit 1
exec java -cp lib/asm-9.7.jar:out MetricsAnalyzer "$@"
