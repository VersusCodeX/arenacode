#!/usr/bin/env bash
# Carrega o banco de problemas de problems/ numa instância do ArenaCode pela API administrativa.
#
#   ADMIN_EMAIL=... ADMIN_PASSWORD=... scripts/import-problems.sh [<url-base>] [<slug>...]
#
# <url-base> padrão: http://localhost:8080. Sem slugs, importa todos os problemas.
# A conta precisa ter o papel ADMIN ou MODERATOR (veja APP_ADMIN_EMAILS).
#
# Idempotente por slug:
#   - não existe        -> cria, adiciona os casos de teste e publica;
#   - PUBLISHED/ARCHIVED -> pula (problemas publicados são imutáveis);
#   - DRAFT             -> retoma: atualiza o problema, substitui os casos de teste e publica.
# Requer bash, curl e jq (no Windows, Git Bash ou WSL).
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PROBLEMS="$ROOT/problems"
BASE_URL="${1:-http://localhost:8080}"
BASE_URL="${BASE_URL%/}"
shift || true
API="$BASE_URL/api/v1/admin/problems"

for tool in curl jq; do
  command -v "$tool" >/dev/null || { echo "erro: '$tool' não encontrado no PATH" >&2; exit 1; }
done
: "${ADMIN_EMAIL:?defina ADMIN_EMAIL}"
: "${ADMIN_PASSWORD:?defina ADMIN_PASSWORD}"

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

# request <método> <url> [<arquivo-json>] -> grava o corpo em $WORK/body e imprime o status HTTP.
request() {
  local method="$1" url="$2" data="${3:-}"
  local args=(-sS -o "$WORK/body" -w '%{http_code}' -X "$method" -H "Authorization: Bearer $TOKEN")
  if [[ -n "$data" ]]; then
    args+=(-H 'Content-Type: application/json' --data-binary "@$data")
  fi
  curl "${args[@]}" "$url"
}

# expect <status-obtido> <status-esperado> <contexto>
expect() {
  if [[ "$1" != "$2" ]]; then
    echo "erro: $3: HTTP $1" >&2
    cat "$WORK/body" >&2
    echo >&2
    exit 1
  fi
}

login() {
  jq -n --arg email "$ADMIN_EMAIL" --arg password "$ADMIN_PASSWORD" \
    '{email: $email, password: $password}' >"$WORK/login.json"
  local status
  status=$(curl -sS -o "$WORK/body" -w '%{http_code}' -X POST \
    -H 'Content-Type: application/json' --data-binary "@$WORK/login.json" \
    "$BASE_URL/api/v1/auth/login")
  expect "$status" 200 "login de $ADMIN_EMAIL"
  TOKEN=$(jq -r .accessToken "$WORK/body")
}

# find_by_slug <slug> -> imprime "<id> <status> <version>" ou nada.
find_by_slug() {
  local slug="$1" page=0 total status
  while :; do
    status=$(request GET "$API?page=$page&size=100")
    expect "$status" 200 "listagem de problemas"
    jq -r --arg slug "$slug" \
      '.items[] | select(.slug == $slug) | "\(.id) \(.status) \(.version)"' "$WORK/body" >"$WORK/found"
    if [[ -s "$WORK/found" ]]; then
      cat "$WORK/found"
      return
    fi
    total=$(jq -r .totalPages "$WORK/body")
    page=$((page + 1))
    ((page < total)) || return 0
  done
}

add_test_cases() {
  local dir="$1" id="$2" name visibility weight status
  while IFS=$'\t' read -r name visibility weight; do
    jq -n \
      --rawfile input "$dir/tests/$name.in" \
      --rawfile expectedOutput "$dir/tests/$name.out" \
      --arg visibility "$visibility" \
      --arg weight "$weight" \
      '{input: $input, expectedOutput: $expectedOutput, visibility: $visibility}
        + (if $weight == "" then {} else {weight: ($weight | tonumber)} end)' >"$WORK/test.json"
    status=$(request POST "$API/$id/test-cases" "$WORK/test.json")
    expect "$status" 201 "caso de teste $name"
  done < <(jq -r '.tests[] | [.name, .visibility, ((.weight // "") | tostring)] | @tsv' "$dir/problem.json")
}

import_problem() {
  local slug="$1" dir="$PROBLEMS/$1" status id state version
  [[ -f "$dir/problem.json" ]] || { echo "erro: $dir/problem.json não existe" >&2; exit 1; }

  jq --rawfile statement "$dir/statement.md" 'del(.tests) + {statement: $statement}' \
    "$dir/problem.json" >"$WORK/problem.json"

  status=$(request POST "$API" "$WORK/problem.json")
  if [[ "$status" == 201 ]]; then
    id=$(jq -r .id "$WORK/body")
    echo "$slug: criado"
  elif [[ "$status" == 409 ]]; then
    read -r id state version < <(find_by_slug "$slug")
    [[ -n "${id:-}" ]] || { echo "erro: $slug: 409 na criação, mas o slug não aparece na listagem" >&2; exit 1; }
    if [[ "$state" != DRAFT ]]; then
      echo "$slug: já existe ($state), pulando"
      return
    fi
    echo "$slug: rascunho encontrado, retomando"
    jq --argjson version "$version" 'del(.slug) + {version: $version}' "$WORK/problem.json" \
      >"$WORK/update.json"
    status=$(request PUT "$API/$id" "$WORK/update.json")
    expect "$status" 200 "atualização de $slug"
    local tc
    for tc in $(jq -r '.testCases[].id' "$WORK/body"); do
      status=$(request DELETE "$API/$id/test-cases/$tc")
      expect "$status" 200 "remoção do caso de teste $tc"
    done
  else
    expect "$status" 201 "criação de $slug"
  fi

  add_test_cases "$dir" "$id"
  status=$(request POST "$API/$id/publish")
  expect "$status" 200 "publicação de $slug"
  echo "$slug: publicado ($(jq '.testCases | length' "$WORK/body") casos de teste)"
}

slugs=("$@")
if [[ ${#slugs[@]} -eq 0 ]]; then
  for d in "$PROBLEMS"/*/; do
    [[ -f "$d/problem.json" ]] && slugs+=("$(basename "$d")")
  done
fi

login
for slug in "${slugs[@]}"; do
  import_problem "$slug"
done
