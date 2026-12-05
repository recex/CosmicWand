# Cosmic Wand (Forge 1.20.1)

Varinha com 9 poderes x 4 skills (36 skills).

## Como usar o codigo
- Ja tem um projeto Forge 1.20.1? Copie a pasta `src/` para ele (o mod id e `cosmicwand`).
- Ou use este projeto: precisa do Gradle wrapper (copie `gradlew`, `gradlew.bat` e a pasta `gradle/` do MDK 1.20.1) e rode `./gradlew runClient`.

## No jogo
- Pegue a varinha na aba criativa "Cosmic Wand" (ha uma por poder) ou craft: nether star + 2 end rods na diagonal.
- Botao direito (ou tecla H): menu para escolher o poder.
- Skills Q/E/R/F = teclas Z/X/C/V por padrao (Q e E ja sao do Minecraft). Troque em Controles.
- Asas de Luz: segure Shift para voar na direcao que olha (servidor precisa de allow-flight=true).

## Config (config/cosmicwand-common.toml)
- blockDamage: skills destroem blocos (padrao true)
- affectPlayers: skills ferem outros jogadores (padrao false)
- maxCraterRadius: raio maximo de cratera (padrao 32)

## Efeitos 3D (GLSL + modelos)
Servidor -> cliente: cada skill envia efeitos via pacote `VfxMsg`; o cliente desenha em `VfxManager` (depois das particulas).

Shaders GLSL (`assets/cosmicwand/shaders/core`):
- `cosmic_sphere`: estrela, nebulosa, buraco negro, omniverso, luz, rocha derretida e halo (ruido fbm 3D, fresnel)
- `cosmic_beam`: feixes/lasers/raios eletricos com fluxo de energia
- `cosmic_flat`: onda de choque, galaxia espiral, disco de acrecao, portal, corte em crescente, fenda, grade da prisao, penas das asas, estrela de 4 pontas, rastro da lamina
- `cosmic_screen`: efeito de tela cheia (clarao de luz, escuridao, arco-iris)

Modelos: esferas, discos, cilindros, fitas e asas gerados por codigo (`Meshes`), e a varinha tem modelo 3D de elementos (`models/item/cosmic_wand.json`).

Se o jogo fechar com erro de shader ao iniciar, o log mostra a linha do GLSL com problema.

## Acabamento
- **Sliders** no menu (botão direito): Dano (0.25x-3x), Poder (0.5x-2x: raio de crateras e explosões) e Velocidade (0.5x-2x: divide a recarga). Ficam salvos na varinha.
- **HUD** acima da hotbar: as 4 skills do poder atual com a tecla de cada uma e a barra de recarga.
- **Bloom**: os efeitos de luz são desenhados num alvo separado, desfocados em meia resolução (GLSL `cosmic_blur`) e somados de volta. Desligue em `config/cosmicwand-common.toml` (`bloom = false`) se algo ficar estranho (ex.: com shaders de terceiros ou gráficos Fabulosos).

## Visual (referencias: galaxias, Interstellar, grade do espaco-tempo, cupula rachada)
- **Galaxias** = nuvem de ~10 mil pontos brilhantes (cosmic_points), 2 bracos com poeira, nucleo quente e rotacao diferencial.
- **Buraco negro** = sombra opaca + anel de fotons + arcos da lente + disco de acrecao em filamentos (so a metade voltada para a camera).
- **Gravidade Extrema / Singularidade** = funil de grade do espaco-tempo.
- **Prisao Dimensional / Destruicao Universal** = cupula de paineis escuros com luz saindo das rachaduras.
- **Estrelas** = granulacao + corona com raios finos; **Ruptura do Multiverso** = dois buracos negros ligados por filamentos.
- **Explosoes** deixam poeira estelar brilhante.

## Compilar no GitHub Actions
`.github/workflows/build.yml` compila com JDK 17 + Gradle 8.1.1 e publica o .jar em Actions > (execucao) > Artifacts.

## Skills restantes refeitas (sem cara de gradiente generico)
- **Lasers** (Raio Estelar, Flecha Estelar, Laser Celestial): nucleo branco finissimo, bainha de borda dura, fitas helicoidais e tremulacao, com flare no inicio e no impacto.
- **Pilares de luz** (Chuva de Luz, Ceu dos Mil Deuses, Iluminacao Universal): faixas verticais, nucleo fino e particulas caindo.
- **Corte Dimensional / Portal Cosmico / Lamina de Materia Negra**: vazio escuro com estrelas dentro e borda irregular brilhante.
- **Asas de Luz**: 3 camadas de penas com raquis e barbas, base branca virando cor na ponta.
- **Nevoa Estelar / Explosao Nebular**: poeira escura + nuvens de emissao em camadas + estrelas dentro.
- **Chuva Cosmica**: meteoros com rastro de fogo e brasas; impacto com poeira, flare e onda.
- **Supernova Burst**: casca de filamentos expandindo. **Colapso do Multiverso**: cupulas rachando + buraco negro.
- **Manipulacao Cosmica**: duas galaxias miniatura orbitando o jogador. **Esfera Sombria / Apagao**: buraco negro com disco roxo visivel.
