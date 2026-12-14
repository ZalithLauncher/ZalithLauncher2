# Plag Launcher

Launcher de **Minecraft: Java Edition para Android** (motor PojavLauncher) pensado para **PvP e FPS em celular fraco**: o launcher e o jogo tentam ficar na taxa de atualização máxima da tela, com FPS estável, e o app gasta pouco (fundos leves, vídeos que pausam, animações curtas).

- **Publicada:** r0.0.1 (branch `plag`).
- **Em construção:** r0.0.2 (branch `plag-r002`). Só é compilada no GitHub Actions e **ainda não foi testada num aparelho**; tudo que está listado abaixo como r0.0.2 foi escrito no código e vai ser conferido no APK de teste.

Criadores: **Claude, pedznb**

> **Versão Modificada Não Oficial** do [Zalith Launcher 2](https://github.com/ZalithLauncher/ZalithLauncher2).
> Não é afiliada nem endossada pelos desenvolvedores do Zalith Launcher.

## Branches deste repositório

| Branch | O que é |
|---|---|
| `plag` | Plag Launcher publicado (hoje r0.0.1). É daqui que os jogadores leem o aviso remoto (`tokito-update.json`). |
| `plag-r002` | r0.0.2 em construção. Cada push gera o APK de teste em *Actions*. |
| `main` | Tokito Launcher 0.11.4 (versão estável antiga). |
| `preview` | Tokito Preview 0.11.5. |
| `plag-dev`, `fps-bench`, `wip/t003`, `Pc-plaglauncher` | Trabalho e testes. Não apague. |

## O que a r0.0.2 tem no código

- **Visual Neon 2:** janelas, botões, painéis e barras com brilho neon (kit em `ui/components/pixel/` e `ui/theme/NeonKit.kt`).
- **Menu do jogo novo:** painel central neon, com duas colunas de categorias e tamanho ajustável.
- **FPS e fluidez:** o launcher usa a maior taxa da tela; no jogo o limite de FPS sobe e desce sozinho conforme o aparelho aguenta. Quantos FPS você ganha depende do celular: não existe número garantido.
- **Fundos mais leves:** vídeos de fundo mais leves e controles de saturação, brilho e contraste.
- **Fontes** à escolha (Lilita One e Monocraft, esta no estilo do Minecraft), **bolha de FPS** e painel lateral de desempenho.
- **Música:** player com músicas originais, lista de faixas do aparelho, importar músicas, letra (`.lrc`), equalizador e uma *ilha* flutuante no topo. **Em andamento:** a parte visual de importar e a ilha ainda estão sendo escritas.
- **Modo manutenção** (veja abaixo).

Fica para a **r0.0.3**: Live dentro do app (login só pelo TikTok, parecida com o OBS no celular) e o conserto dos *ticks* durante a live; limites de CPU e GPU; temas em tela própria; Shizuku Booster.

## Modo manutenção

Serve para avisar todos os jogadores de que o launcher está com problemas e, na r0.0.2 em diante, **impedir o uso** até sair a versão nova. Tudo é controlado pelo arquivo `tokito-update.json` **da branch `plag`** (não precisa de build):

```json
{
  "id": 1,
  "maintenance": true,
  "maintenanceUpToVersionCode": 1,
  "title": { "pt": "Plag Launcher em manutenção", "en": "Plag Launcher is under maintenance" },
  "message": { "pt": "texto do aviso", "en": "notice text" },
  "url": ""
}
```

- `maintenance`: `true` liga, `false` desliga.
- `maintenanceUpToVersionCode`: até qual versão vale. `1` = só a r0.0.1 (a r0.0.2, de código 2, abre normal). `0` ou sem a linha = todas as versões.
- **r0.0.1:** não tem a tela de bloqueio. Ela só mostra o aviso (uma vez para cada número de `id`, com o botão *Fechar*), até 6 horas depois de a pessoa abrir o app com internet.
- **r0.0.2 em diante:** tela toda vermelha com *ATENÇÃO*, o título, a mensagem, um sinal de alerta e o botão **Entendi**, que fecha o app. O jogo também não abre. A checagem repete a cada 10 minutos com o launcher na tela e o estado fica lembrado por 3 dias sem internet. Um aparelho com a licença de administrador do TokiAuth passa pela manutenção.
- Para avisar sem manutenção (por exemplo, versão nova): troque `id` por um número **maior que o último usado** (2, 3...), deixe `maintenance` em `false` e preencha `title`, `message`, e, se quiser, `url` (https), `versionCode` e `versionName`.
- Só funciona com o repositório **público**. Um commit na branch `plag` com `[skip ci]` na mensagem muda o arquivo sem gerar build.

## Como gerar o APK (sem PC)

1. O workflow **Build CI** roda sozinho a cada push em qualquer branch (ou em *Actions > Build CI > Run workflow*, escolhendo a branch).
2. Quando terminar, baixe o artefato **debug apk (arm64)** (a maioria dos celulares atuais) em *Actions*.
3. **Não roda** se a mensagem do último commit tiver `[skip ci]` e **também não roda para um commit vazio** (o workflow ignora push sem arquivo alterado).

## Histórico: Tokito Launcher

O Plag Launcher nasceu do **Tokito Launcher** (branches `main`, 0.11.4, e `preview`, 0.11.5), que tinha visual próprio em vermelho, rosa e roxo, vários estilos de launcher, **modos de otimização**, **Mini Wallpaper**, **Painel de Stream**, biblioteca de **skins** e a conta própria **TokiAuth**. O texto abaixo descreve essas versões.

## Tokito Preview 0.11.5 (versão de teste)

Esta branch (`preview`) gera o **Tokito Preview**: um app separado (`com.tokito.preview`), com nome e versão próprios, que **instala ao lado** do Tokito Launcher estável e não mexe nos dados dele. Serve para testar as novidades antes de irem para a `main`. Pode ter bugs.

- **Modos de otimização só no launcher.** Nada é escrito nas opções de dentro do jogo (distância de renderização, shaders, gráficos ficam como você escolheu). Se uma versão antiga do Tokito tinha mudado o `options.txt`, o que foi mudado volta ao normal.
  - **FPS de 10 em 10:** o limitador de FPS do launcher sobe e desce de 10 em 10. Com o celular quente o limite cai (cerca de 80, depois 70, depois menos); quando ele não segura o FPS pedido, o limite desce para o que ele segura; quando segura por um tempo, tenta 10 a mais (com pausa maior depois de cada queda).
  - **Benchmark do aparelho** (cerca de 2 s: processador, chip gráfico, memória e taxa da tela) que define o FPS de partida. Funciona em celulares fracos e com tela abaixo de 120 Hz: a lista de taxas vem da própria tela.
  - **Mesmo Hz e FPS em tempo real:** a cada mudança de limite a tela é posta na taxa que combina com o FPS (60 FPS em tela de 120 Hz usa 60 Hz, 90 usa 90...). O status (limite, Hz da tela e calor) aparece no menu do jogo.
  - **PVP:** FPS estável pelo controle acima, desempenho sustentado, launcher e boneco menores.
  - **Survival:** o mesmo controle, mais calmo (teto de 90 FPS), calibra o FPS (guarda o que o celular segurou e começa dali), cache de shaders maior e, com o jogo em segundo plano, cai para 10 FPS.
  - **Brutal:** tudo isso mais as **chunks leves e rápidas**: a JVM é ajustada (pausas curtas do coletor de lixo e limpeza de classes) para uma chunk que carrega não travar nem derrubar o jogo.
  - Quantos FPS cada modo ganha depende do celular: não existe número garantido.
- **Tela inicial nova.** O cartão do **PLAY** (boneco 3D, conta e versão) ficou **pequeno no canto inferior direito**: o tamanho (300 a 900 px) e o **fundo (foto ou vídeo da galeria)** são escolhidos por você. O **Mini Wallpaper** é uma imagem só, perto do meio, com uma animação de flores ao abrir (até 50 FPS; depois fica parada e não gasta nada). As **Principais coisas** viraram uma **faixa no topo**, que se arrasta para o lado. A gaveta de puxar para baixo saiu. As cartas de versões e servidores estão em **Meus cartões**.
- **Avisos e Modpacks atualizados** ficam no começo da faixa: os avisos dos criadores e, ao lado, os seus modpacks que **podem** ter versão nova (é um palpite pelo nome, buscado no Modrinth) e os que foram atualizados há pouco; tocar abre a página do modpack para instalar.
- **Painel de Stream** (TikTok, YouTube e Twitch): **Modo Live** (FPS no máximo 60, clock estável, chunks leves, cache de shaders maior e jogo sem perder velocidade com o app da live na frente), **teclas** (mutar o microfone, mutar o som, **tela preta**, Modo Live, Discord; também funcionam com as letras M, S, B, L, D num teclado físico), cartões das plataformas com números sugeridos, atalho para abrir o app e copiar o servidor, e a parte de voz (call do Discord, permissão do microfone, mod de chat de voz). **O Tokito ainda não codifica nem envia vídeo sozinho**: a live é enviada pelo app da plataforma. As mesmas teclas estão numa aba do menu do jogo.
- **Menu do jogo:** as categorias da esquerda agora **deslizam para o lado**.
- **Fundos** em Mods, Versões (agrupadas por família, como 1.8 a 1.8.9), Texturas, Shaders e Modpacks. Telas do launcher a **60 Hz**.
- **Início mais seguro:** um driver gráfico que impede o jogo de abrir várias vezes seguidas é deixado de lado (o Rust do Horizon não foi portado: não é portável para este launcher).
- **Skins com categorias:** *Minhas skins* (com filtro pelo nome) e *Pesquisar*: digite o nome de um jogador de Minecraft Java, veja a skin, guarde ou use. A consulta usa o serviço de perfis da Mojang e baixa só a imagem da skin.
- **TokiAuth com senha:** a senha (mínimo 6 caracteres) é guardada neste aparelho só como hash (PBKDF2-HMAC-SHA256, sal aleatório) e é pedida antes de abrir o jogo (uma vez a cada vez que o launcher abre). Contas TokiAuth antigas podem ganhar senha pela gaveta. Há um botão para abrir o site https://tokitolauncher.base44.app. **A conta ainda não conversa com o site** (veja *Notas*).
- **Aberturas mais rápidas:** a troca entre telas ficou cerca de 40% mais rápida, a animação de entrada é bem mais curta e o cache de imagens foi aumentado.

## Novidades da 0.11.4

- **Modos de otimização:** Desligado, **PVP**, **Survival** e **Brutal**. Dá para escolher no card *Modos de otimização* da tela inicial, no atalho ao lado do botão JOGAR e em *Ajustes*.
  - **PVP:** trava o FPS na maior taxa de atualização da tela (v-sync desligado), pede desempenho sustentado ao celular, diminui um pouco o DPI do launcher e deixa o boneco menor.
  - **Survival:** chunks rápidas e leves (distância de renderização limitada a 10, menos detalhes de entidades e partículas) e cache de shaders maior, para jogar e explorar por horas.
  - **Brutal:** junta tudo dos outros modos **sem** limitar a distância de renderização, para manter muitas chunks jogáveis. O porém: o jogo é renderizado em 80% da resolução, as distâncias de simulação e de entidades e as partículas diminuem e as nuvens ficam desligadas (imagem mais simples e celular mais quente).
  - As opções do jogo que um modo muda voltam ao normal quando você o desliga.
  - **Importante:** quantos FPS cada modo ganha depende do celular. Não existe um número fixo garantido (nem "5 em 5 FPS", nem "nunca cair de 10 FPS"): o objetivo é dar mais fluidez e evitar quedas bruscas, e isso precisa ser testado no seu aparelho.
- **Chunks leves e rápidas:** chave própria (já faz parte do Survival e do Brutal). Chunks mais baratas de montar (sem iluminação suave, mistura de biomas pequena, gráficos rápidos, sem sombras de entidades), distância de simulação menor e chunks atualizadas em segundo plano, pensando em celulares de geração passada.
- **Personagem da tela de jogar** não fica mais cortado em cima e embaixo e ficou menor.
- **Painel *Principais coisas*** (antigo painel de Novidades, no canto direito da tela inicial): toque no lápis para **mostrar, esconder e reordenar** Biblioteca, Modos de otimização, Skins, Pop-ups e Novidades do jeito que quiser. O aviso de versão não oficial sempre fica no fim (a licença exige).
- **Pop-ups com fotos e vídeos** na tela inicial (como mini wallpapers flutuantes): até 6 pop-ups, arraste para mover, 3 tamanhos, X para fechar até abrir o app de novo. As fotos são reduzidas para no máximo 1280 px. Os vídeos (até 60 MB) tocam **mudos, em loop, só enquanto a tela inicial está aberta e no máximo 2 ao mesmo tempo**; os outros mostram uma imagem parada, e um toque pausa ou toca.
- **Skins:** biblioteca de skins PNG 64x64 (um PNG ou um ZIP com vários), com pré-visualização de frente. Dá para usar uma skin na conta **Offline** ou **TokiAuth** e guardar a skin atual da conta. Contas online usam a skin do próprio serviço.
- **TokiAuth:** conta própria do Tokito Launcher. Fica sempre ativa neste aparelho (sem login, sem internet e sem expirar). É uma conta do tipo offline: servidores que verificam o login online (premium) não a aceitam.
- **Aviso de atualização:** depois de atualizar, a janela **Novidades** abre uma vez (não abre numa instalação nova), com um botão para **compartilhar** um texto pronto avisando os outros jogadores. Veja *Como avisar todos os jogadores*.
- **JNA:** ajustes para melhorar a compatibilidade em celulares de outras marcas (veja *Notas*).
- **Removidos:** Minecraft Rust Edition e a opção de sincronização vertical (v-sync) do Zink.
- **Nome corrigido** para **Tokito Launcher**, com os criadores *Claude, pedznb* na aba Sobre e no card da tela inicial.

## O que o Tokito tem em relação ao Zalith Launcher 2

- **Nome e identidade:** Tokito Launcher (`applicationId` próprio: `com.tokito.laucher`). Instala separado do Zalith e dos apps antigos (PolyJav / Prestigie).
- **Ícone:** flor recolorida em vermelho, rosa e roxo (ícone adaptativo, com versão monocromática para o tema do Android). O nome do app aparece **ao lado direito do ícone** na barra de cima, na tela de entrada e na tela de carregamento.
- **Layout novo:**
  - **Menu lateral:** Início, Versões, Baixar, **Mods**, **Texturas**, **Modpacks** e Ajustes.
  - **Barra de cima** com nome e versão do launcher, seletor de versão, seletor de conta, pasta do jogo e multiplayer.
  - **Início:** personagem 3D (sua skin) sobre um chão em grade, botão grande **JOGAR** com lista de versões e, à direita, o painel **Principais coisas**.
  - O layout usa só a *ideia* de organização de launchers modernos; nenhuma arte, texto ou código de outro launcher foi copiado.
- **Estilos do launcher:** Tokito, Liquid Glass (modos Normal, Leve e Frio), Transparente, Neon, Minecraft e Zalith, com wallpaper combinando e controles do jogo no mesmo estilo.
- **Pacotes ZIP:** importe um ZIP com setas do mouse, wallpapers e HUD de controle.
- **Tema Tokito Rosa (padrão):** fundo ameixa escuro com destaques rosa, roxo e vermelho, com variante clara. Em *Ajustes* dá para trocar para o Ciano, o OneClient e os temas do Zalith.
- **Nova forma de entrar:** toda vez que o launcher abre, o ícone gira, o nome aparece ao lado e:
  - com conta logada: "Bem-vindo de volta, <nome>" e o launcher abre sozinho (ou ao tocar);
  - sem conta: botões **Entrar com Microsoft**, **Outras formas de entrar** e **Entrar sem conta**.
- **Animação ao abrir o Minecraft:** tela cheia com anel girando, brilho pulsando e barra de progresso. A lista de tarefas e o botão de cancelar continuam por cima.
- **Aba principal:** card fixo com o aviso "Versão Modificada Não Oficial", os criadores e o crédito ao OneClient (Polyfrost).
- **Atualizações:** a checagem de atualização do Zalith foi desativada, para o app não oferecer o Zalith oficial como "atualização".

Arquivos novos da 0.11.4: `tokito/TokitoPopups.kt`, `tokito/TokitoSkins.kt`, `tokito/TokitoNotice.kt`, `game/launch/OptimizationProfile.kt`, `game/launch/JnaNatives.kt`, `setting/enums/OptimizationMode.kt`, `ui/components/TokitoOptimizationUi.kt`, `ui/components/TokitoPopupLayer.kt`, `ui/components/TokitoSkinsUi.kt`, `ui/components/TokitoNoticeUi.kt`, `ui/screens/content/home/HomeMainItems.kt` e `ui/screens/content/home/TokitoPanelCards.kt`.

## Como avisar todos os jogadores

1. **Dentro do app:** quem atualiza para uma versão nova vê a janela **Novidades** uma vez. O mesmo texto fica sempre no card *Novidades* do painel, com o botão **Compartilhar** (abre o menu do celular com uma mensagem pronta).
2. **Aviso remoto (opcional):** o launcher lê o arquivo `tokito-update.json` deste repositório (no máximo a cada 6 horas e só com internet) e mostra o aviso uma vez para cada número de `id`. Para avisar todo mundo:
   - edite `tokito-update.json` no GitHub, troque `id` por um número **maior que o último usado** (1, 2, 3...) e escreva `title` e `message` (pode ser texto simples ou um objeto com `pt` e `en`);
   - se for aviso de versão nova, preencha também `versionCode` (o `launcher_version_code` do `gradle.properties`) e `versionName`; quem já está nessa versão ou numa mais nova não vê o aviso;
   - se quiser um botão de link, preencha `url` (precisa começar com `https://`);
   - faça o commit na branch `main`.
   - Limites: só chega em quem já tem a **0.11.4 ou mais nova** (as versões antigas não têm esse recurso) e só funciona com o repositório **público**.
3. **Texto pronto para colar** (Discord, WhatsApp...):

   > O Tokito Launcher 0.11.4 chegou! Novidades: modos de otimização (PVP, Survival e Brutal), chunks leves e rápidas, painel Principais coisas personalizável, pop-ups com fotos e vídeos, biblioteca de skins e a conta própria TokiAuth. Atualize o seu launcher! Criadores: Claude, pedznb.

## Notas

- **JNA em outras marcas de celular:** o launcher agora decide se o processo é 32 ou 64 bits pelo próprio processo (não pelo modelo do aparelho), escolhe a biblioteca nativa do JNA mais próxima da versão que o jogo pede, confere e repara os arquivos antes de abrir o jogo e define `jna.nosys=true` para não usar uma biblioteca do sistema. Não foi possível reproduzir o problema em aparelhos reais, então, se ele continuar numa marca específica, envie o log do launcher e o texto do erro (marca e modelo do celular ajudam).
- **Site do TokiAuth (Preview):** o site https://tokitolauncher.base44.app não pôde ser lido daqui (a página não carregou para o assistente) e o contrato dele (endereços, cadastro, login) não foi informado. Por isso a senha do TokiAuth vale **neste aparelho** e o site só abre por link. Para a conta conversar de verdade com o site é preciso saber como o site cria e valida contas (por exemplo, a API do app Base44).
- **Compilação:** o projeto só é compilado no GitHub Actions. Se o *Build CI* acusar erro, o texto do erro mostra o arquivo e a linha para corrigir.

## Como gerar o APK (sem PC)

1. Suba este projeto para um repositório seu no GitHub.
2. O workflow **Build CI** roda sozinho a cada push (ou em *Actions > Build CI > Run workflow*).
3. Quando terminar, baixe o artefato **debug apk (arm64)** (a maioria dos celulares atuais) em *Actions*.

Para um APK de release assinado, cadastre os segredos `STORE_PASSWORD` e `KEY_PASSWORD` do seu keystore e publique uma *Release*.

## Créditos e licença

- **Zalith Launcher 2**, de MovTery e colaboradores, licença **GPL-3.0** com os termos adicionais da seção 7 (nome diferente, aviso de versão não oficial, avisos de copyright mantidos). Veja `LICENSE` e `README_EN_US.md`.
- **PojavLauncher** e as demais bibliotecas listadas no `README_EN_US.md`, cada uma com sua licença.
- **OneClient**, de Polyfrost (GPL-3.0): apenas os valores de cor do tema OneClient (opcional) foram usados como inspiração; nenhum código ou arte foi copiado.
- **Cryogenic Launcher** (RussoViller) não foi usado: o repositório dele não publica código-fonte e a identidade visual é protegida por licença própria.
- **Arte do ícone:** a flor foi feita a partir da imagem enviada pelo dono do projeto e recolorida. Se essa imagem veio de um banco de imagens ou de outro autor, confira a licença antes de publicar o app.
- **Tokito Launcher:** criado por **Claude, pedznb**.

Este projeto como um todo é distribuído sob **GPL-3.0**. Ao distribuir o APK, disponibilize também o código-fonte correspondente.

Nota: o código Kotlin e os símbolos JNI continuam no pacote `com.movtery.zalithlauncher` de propósito; mudar isso exigiria alterar também o código nativo.
