Na expedição da Arena, os prêmios vão em caixas de três modelos, e caixas podem ir dentro de outras. O sistema de etiquetas descreve um pacote como uma sequência de símbolos lida da esquerda para a direita: `(`, `[` e `{` abrem uma caixa do modelo redondo, quadrado e chaveado, e `)`, `]` e `}` fecham a caixa do mesmo modelo.

Uma descrição é **válida** quando cada símbolo de fechamento fecha a caixa aberta mais recente que ainda não foi fechada, essa caixa é do mesmo modelo, e no fim nenhuma caixa fica aberta.

Para cada descrição válida, informe a profundidade do pacote: o maior número de caixas abertas ao mesmo tempo.

Para cada descrição inválida, informe a posição em que o erro aparece:

- a posição do primeiro símbolo de fechamento que não tem caixa aberta, ou que fecha uma caixa de outro modelo;
- se esse símbolo não existir e o problema for sobrar caixa aberta no fim, a posição é N + 1, onde N é o tamanho da descrição.

As posições começam em 1.
