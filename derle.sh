#!/bin/sh
# Araci (komut satiri + arayuz) derler. Cikti: out/
cd "$(dirname "$0")" || exit 1
rm -rf out
javac --release 11 -encoding UTF-8 -cp lib/asm-9.7.jar -d out src/*.java && echo "Derlendi: out/"
