# Banco de problemas

Problemas originais do ArenaCode (issue #42), em português. Cada diretório é um problema; o nome do diretório é o slug.

## Problemas

| Problema | Dificuldade | Tags | Testes |
|---|---|---|---|
| [Espelho de frases](espelho-de-frases/statement.md) | EASY | strings | 10 |
| [Letra da sorte](letra-da-sorte/statement.md) | EASY | strings, contagem | 11 |
| [Placar do torneio](placar-do-torneio/statement.md) | EASY | implementação, tabela hash | 13 |
| [Relógio quebrado](relogio-quebrado/statement.md) | EASY | matemática, aritmética modular | 10 |
| [Caixas aninhadas](caixas-aninhadas/statement.md) | MEDIUM | pilha, strings | 11 |
| [Estoque em faixas](estoque-em-faixas/statement.md) | MEDIUM | somas de prefixo, vetor de diferenças | 9 |
| [Janela de energia](janela-de-energia/statement.md) | MEDIUM | dois ponteiros, janela deslizante | 11 |
| [Primeiro a chegar](primeiro-a-chegar/statement.md) | MEDIUM | busca binária, matemática | 12 |
| [Fuga do armazém](fuga-do-armazem/statement.md) | HARD | grafos, busca em largura, bitmask | 13 |
| [Mochila do entregador](mochila-do-entregador/statement.md) | HARD | programação dinâmica, mochila | 12 |

## Formato

```
problems/<slug>/
  problem.json   metadados, limites e a lista de testes
  statement.md   enunciado (texto livre, em português)
  Main.java      solução de referência — gera as saídas esperadas
  Brute.java     solução ingênua e independente — confere a referência nos testes pequenos
  Gen.java       gerador dos testes grandes, com semente fixa (opcional)
  tests/NN.in    entrada do teste NN
  tests/NN.out   saída esperada do teste NN (gerada, não editar à mão)
```

`Main.java` e `Brute.java` declaram `public class Main`, como o sandbox exige.

`problem.json`:

```json
{
  "slug": "placar-do-torneio",
  "title": "Placar do torneio",
  "difficulty": "EASY",
  "tags": ["implementação", "tabela hash"],
  "timeLimitMs": 2000,
  "memoryLimitKb": 262144,
  "inputSpecification": "...",
  "outputSpecification": "...",
  "constraintsDescription": "...",
  "tests": [
    { "name": "01", "visibility": "PUBLIC", "small": true },
    { "name": "11", "visibility": "PRIVATE", "small": false, "generator": "11 50000 20000 random" }
  ]
}
```

| Campo de teste | Significado |
|---|---|
| `name` | Nome dos arquivos `tests/<name>.in` e `.out`; vira a ordem de cadastro |
| `visibility` | `PUBLIC` (exemplo mostrado ao jogador) ou `PRIVATE` |
| `small` | `true` se a força bruta roda dentro do limite; esses testes conferem `Main` contra `Brute` |
| `generator` | Argumentos de `Gen.java`; sem ele, `tests/<name>.in` é escrito à mão |
| `weight` | Peso do caso (1–100), opcional; padrão da API |

Todo problema precisa de pelo menos um teste `PUBLIC`, um `PRIVATE` e um `small`. Cada arquivo de teste tem no máximo 1 MiB.

## Gerar os testes

```bash
scripts/generate-tests.sh placar-do-torneio   # um problema
scripts/generate-tests.sh --all               # todos
```

Para cada teste, o script roda o gerador (se houver), grava a saída da referência em `.out` e, nos testes `small`, confere que a força bruta dá a mesma resposta. Requer Java 21 e `jq`.

## Validar

- `./gradlew test` roda `ProblemSetStructureTest`: formato, limites e arquivos, sem Docker.
- `./gradlew sandboxTest` roda `ProblemSetSandboxTest`: `Main.java` precisa ser aceita em todos os casos e `Brute.java` nos casos `small`, no sandbox real e com os limites do problema.

## Carregar numa instância

O script usa a API administrativa com uma conta `ADMIN` ou `MODERATOR` (veja `APP_ADMIN_EMAILS` em [configuração](../docs/operations/configuration.md#administradores)):

```bash
ADMIN_EMAIL=ana@exemplo.com ADMIN_PASSWORD='...' scripts/import-problems.sh http://localhost:8080
ADMIN_EMAIL=... ADMIN_PASSWORD=... scripts/import-problems.sh http://localhost:8080 placar-do-torneio
```

Para cada problema: cria, cadastra os casos de teste e publica. Rodar de novo é seguro: problemas já publicados (ou arquivados) são pulados e um rascunho deixado por uma carga interrompida é retomado. Requer `bash`, `curl` e `jq` (no Windows, Git Bash ou WSL).

Problema publicado não muda. Para corrigir um, arquive-o pela API e publique uma versão com outro slug.
