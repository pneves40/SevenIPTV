# Seven IPTV

Fase 2: ecrã inicial com meteorologia (Open-Meteo, CC BY 4.0), validade, atualização por secção e conta Xtream em ⚙.
**Ainda não foi compilado.** Faltam: lista de perfis, M3U no ecrã, TV ao vivo, EPG (XMLTV), VOD/séries, player Media3 e DataStore (perfil ativo e preferências).

## Build
JDK 17 e Android SDK 35. Abrir no Android Studio, ou (com Gradle instalado):

    gradle wrapper --gradle-version 8.9
    ./gradlew assembleDebug

## Fire TV Stick
Ativar Depuração ADB nas opções de programador e depois:

    adb connect IP_DA_STICK:5555
    adb install -r app/build/outputs/apk/debug/app-debug.apk

## Teste
- A app aparece na lista de apps e abre com o foco em "TV".
- Esquerda/direita percorre os cartões; cima leva a "Actualizar" e a ⚙ sem perder o foco.

## Decisões
- minSdk 22 para suportar Fire OS 5; nessa versão as credenciais não são cifradas.
- Listas com `LazyColumn`/`LazyRow` de Compose Foundation (sem `tv-foundation`).
- HTTP permitido, porque muitos servidores IPTV não têm HTTPS.

## TV ao vivo (fase 3)
No player: cima/baixo ou CH+/CH- mudam de canal, esquerda abre a lista, OK mostra os controlos (áudio e legendas), Menu alterna Ajustar/Esticar/Zoom. Reconecta até 5 vezes.
Falta: EPG, pré-visualização, proporção 16:9, Filmes e Séries.

## Fase 4
Splash de 3 s; 1.º OK pré-visualiza, 2.º abre em ecrã inteiro. Utilizadores e PIN em ⚙. Premir OK sem largar num canal bloqueia/desbloqueia.

## Fase 5
EPG agora/a seguir (só Xtream, hora local). Controlo parental em ⚙: PIN, tipo, categoria, marcar e Guardar. O bloqueio de filmes/séries fica guardado mas só terá efeito quando esses ecrãs existirem.

## Fase 6
Ordem do fornecedor (carregar uma vez em Actualizar). EPG XMLTV das próximas 24 h. Atualização automática quando os dados têm mais de 24 h, com a app aberta no ecrã inicial.

## Fase 7: Filmes
Categorias, posters, pesquisa, detalhes, continuar a ver e bloqueio por PIN. No player: esquerda/direita recua ou avança.
