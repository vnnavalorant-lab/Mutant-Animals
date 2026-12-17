# MutantsAnimals (Forge 1.20.1)

Mod com a entidade **Bird2027** (monstro mutante), renderizada direto do arquivo animado
`src/main/resources/assets/mutantsanimals/glb/bird2027.glb` (animações `idle`, `walk` e `attack`).

## Como compilar
No GitHub: o workflow `.github/workflows/build.yml` compila a cada push; baixe o .jar em Actions > execução > Artifacts.

No computador:
1. Requer JDK 17.
2. Este projeto NÃO inclui o gradle wrapper. Copie `gradlew`, `gradlew.bat` e a pasta `gradle/` do
   Forge MDK 1.20.1 (https://files.minecraftforge.net, "Mdk" da versão 47.3.0),
   ou rode `gradle wrapper --gradle-version 8.1.1` se já tiver Gradle instalado.
3. `./gradlew build` -> o .jar fica em `build/libs/`. Coloque na pasta `mods` do Forge 1.20.1.
4. Para testar: `./gradlew runClient`.

## Conteúdo
- Entidade `mutantsanimals:bird2027` (20 de vida, ataque corpo a corpo, ataca jogadores)
- Ovo de spawn na aba "Ovos de spawn" do criativo: `/give @p mutantsanimals:bird2027_spawn_egg`
- Spawn natural no Overworld (data/mutantsanimals/forge/biome_modifier/spawn_bird2027.json)
- Drop: 0-2 penas

## Seal2029
- Entidade `mutantsanimals:seal2029` (30 de vida, 4 de dano, mais lenta, respira debaixo d'água)
- Ovo de spawn: `/give @p mutantsanimals:seal2029_spawn_egg`
- Spawn natural em praias, com as regras de monstro (escuro)
- Drop: 0-2 bacalhaus

## Lion2029
- Entidade `mutantsanimals:lion2029` (40 de vida, 6 de dano, mais rápido)
- Ovo de spawn: `/give @p mutantsanimals:lion2029_spawn_egg`
- Spawn natural em savanas, com as regras de monstro (escuro)
- Drop: 0-2 couros

## Ajustes rápidos
- Tamanho visual: escala de cada modelo em `ClientSetup` (bird 2.5, seal 4.15, lion 3.4 — todos com ~2,5 blocos de altura)
- Tamanho da hitbox: `.sized(...)` em `ModEntities`
- Vida/velocidade/dano: `Bird2027Entity.createAttributes()`
- Velocidade do ciclo de caminhada: fator `1.4F` em `GlbMobRenderer`
- Não quer que seja hostil? Troque `Monster` por `PathfinderMob`/`Animal` e remova os goals de ataque.
