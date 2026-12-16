#!/usr/bin/env bash
# Gera as saídas esperadas de um problema do banco em problems/<slug>.
#
#   scripts/generate-tests.sh <slug> [<slug>...]
#   scripts/generate-tests.sh --all
#
# Para cada teste de problem.json:
#   1. se tiver "generator", roda `java Gen.java <args>` e grava tests/NN.in;
#   2. roda a solução de referência (Main.java) e grava tests/NN.out;
#   3. se for "small", roda a força bruta (Brute.java) e confere que concorda.
# Requer Java 21+ e jq.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PROBLEMS="$ROOT/problems"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

for tool in java jq; do
  command -v "$tool" >/dev/null || { echo "erro: '$tool' não encontrado no PATH" >&2; exit 1; }
done

normalize() {
  # Mesma tolerância do juiz: ignora espaços no fim das linhas, \r e linhas vazias no fim.
  sed -e 's/\r$//' -e 's/[[:space:]]*$//' "$1" | sed -e ':a' -e '/^\n*$/{$d;N;ba' -e '}'
}

compile() {
  # Compila um arquivo cuja classe pública é Main em um diretório próprio.
  local source="$1" out="$2"
  mkdir -p "$out"
  cp "$source" "$out/Main.java"
  javac -d "$out" "$out/Main.java"
}

generate() {
  local slug="$1" dir="$PROBLEMS/$1"
  [[ -f "$dir/problem.json" ]] || { echo "erro: $dir/problem.json não existe" >&2; return 1; }
  echo "== $slug"

  local main="$WORK/$slug/main" brute="$WORK/$slug/brute" gen="$WORK/$slug/gen"
  compile "$dir/Main.java" "$main"
  compile "$dir/Brute.java" "$brute"
  if [[ -f "$dir/Gen.java" ]]; then
    mkdir -p "$gen"
    javac -d "$gen" "$dir/Gen.java"
  fi

  mkdir -p "$dir/tests"
  local name small args
  while IFS=$'\t' read -r name small args; do
    local input="$dir/tests/$name.in" output="$dir/tests/$name.out"
    if [[ -n "$args" ]]; then
      # shellcheck disable=SC2086 # os argumentos do gerador são separados por espaço de propósito
      java -cp "$gen" Gen $args >"$input"
    fi
    [[ -f "$input" ]] || { echo "erro: $input não existe e o teste não tem gerador" >&2; return 1; }

    java -Xss64m -cp "$main" Main <"$input" >"$output"

    local note=""
    if [[ "$small" == "true" ]]; then
      java -Xss64m -cp "$brute" Main <"$input" >"$WORK/brute.out"
      if ! diff -q <(normalize "$output") <(normalize "$WORK/brute.out") >/dev/null; then
        echo "erro: $slug/$name: Main e Brute discordam" >&2
        diff <(normalize "$output") <(normalize "$WORK/brute.out") | head -20 >&2
        return 1
      fi
      note=" (força bruta confere)"
    fi
    printf '   %s  %8s bytes de entrada%s\n' "$name" "$(wc -c <"$input" | tr -d ' ')" "$note"
  done < <(jq -r '.tests[] | [.name, (.small | tostring), (.generator // "")] | @tsv' "$dir/problem.json")
}

if [[ $# -eq 0 ]]; then
  echo "uso: $0 <slug>... | --all" >&2
  exit 2
fi

slugs=("$@")
if [[ "$1" == "--all" ]]; then
  slugs=()
  for d in "$PROBLEMS"/*/; do
    [[ -f "$d/problem.json" ]] && slugs+=("$(basename "$d")")
  done
fi

for slug in "${slugs[@]}"; do
  generate "$slug"
done
