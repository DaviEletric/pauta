# Pauta

App Android nativo de notas em blocos, no estilo do Notion, escrito em Kotlin + Jetpack Compose.
Não é site nem WebView: é um APK de verdade e funciona offline.

## O que tem

- Páginas e subpáginas em árvore, com ícone (emoji), capa colorida e trilha de navegação no topo
- Blocos: texto, título 1/2/3, lista com marcadores, lista numerada, lista de tarefas, lista alternante (toggle), citação, destaque (callout), código, divisor e link para subpágina
- Menu **/** com busca, como no Notion
- Atalhos no começo da linha: `# ` `## ` `### ` `- ` `1. ` `[] ` `> ` `" ` `---`
- Enter cria o próximo item da lista. Enter numa lista vazia sai da lista. Apagar no começo da linha volta o bloco para texto ou junta com o de cima
- Barra acima do teclado: inserir, transformar, negrito, itálico, sublinhado, tachado, código, cores, recuo, mover e excluir
- Favoritos, visitados recentemente, busca em títulos e textos, lixeira com restaurar e apagar de vez
- Tema claro, escuro ou do sistema, 3 fontes por página, compartilhar página como texto, backup em JSON

## O que foi acrescentado: marca-texto de arrastar

1. Abra uma página e toque no ícone de **marca-texto** no topo.
2. Escolha a cor na barra de baixo.
3. **Passe o dedo** (ou arraste com o mouse) sobre o texto. A marcação aparece enquanto você arrasta e pode continuar de um parágrafo para o outro. Se o dedo chegar perto do topo ou do fim da tela, a página rola sozinha.
4. Toque numa marcação para apagá-la, ou use a **Borracha** e passe o dedo por cima.
5. Em **⋯ › Ver marcações** aparece a lista de tudo que foi marcado na página. Toque num item para ir até ele.

No modo de edição também dá para selecionar um trecho e tocar no marca-texto da barra do teclado.

## Como gerar o APK no GitHub

1. Crie um repositório novo no GitHub (pode ser privado).
2. Envie **todo o conteúdo desta pasta**, inclusive a pasta `.github`.
3. Abra a aba **Actions**. A compilação "Compilar APK" começa sozinha e leva uns 5 a 8 minutos.
4. Quando terminar, abra a aba **Releases** (na página inicial do repositório, à direita) e baixe o arquivo `Pauta-vN.apk` no celular.
5. Instale. O Android vai pedir permissão para instalar apps desta fonte.

Cada novo envio para o repositório gera uma versão nova. Como todas usam a mesma chave de assinatura (`app/pauta-release.jks`), a atualização instala por cima sem perder as notas.

## Estrutura

```
app/src/main/java/com/pauta/app/
  MainActivity.kt        abertura do app e abas de baixo
  AppViewModel.kt        páginas, blocos, navegação, salvar
  model/Model.kt         página, bloco e marcações (negrito, marca-texto…)
  data/Store.kt          salva tudo em JSON no armazenamento do app
  ui/PageScreen.kt       editor, marca-texto de arrastar, barras e menus
  ui/Blocks.kt           desenho de cada tipo de bloco
  ui/Screens.kt          início, busca, lixeira, ajustes
  ui/Theme.kt            cores, capas, emojis
```
