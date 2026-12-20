#!/bin/bash
# Arma ejemplo.m4a con las voces en español de macOS a partir de dialogo.tsv.
# Es una Reunión inventada: no tiene personas ni datos reales.
set -euo pipefail
cd "$(dirname "$0")"
tmp=$(mktemp -d)
i=0
while IFS=$'\t' read -r voz texto; do
  i=$((i+1))
  say -v "$voz" -o "$tmp/$(printf %02d $i).aiff" "$texto"
  printf "file '%s'\n" "$tmp/$(printf %02d $i).aiff" >> "$tmp/lista.txt"
done < dialogo.tsv
ffmpeg -loglevel error -y -f concat -safe 0 -i "$tmp/lista.txt" -af "apad=pad_dur=0.6" -ac 1 -c:a aac -b:a 64k ejemplo.m4a
rm -rf "$tmp"
echo "Listo: $(pwd)/ejemplo.m4a"
