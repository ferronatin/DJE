# DJE

Framework de **display entities animadas** para os plugins da agência (Paper **1.21+**, Java 21), com o motor **Bedrock (DBE)** embutido.

O DJE sozinho não faz nada no servidor. Ele é a base comum dos plugins "complementares" (árvore que cai, portões animados, lápide, minério que regenera, entrada cinematográfica...). Assim, cada plugin novo não precisa reescrever spawn de display, matriz, animação, clique, câmera e Bedrock.

---

## Instalação no servidor

1. Coloque `DJE-x.y.z.jar` em `plugins/`.
2. Coloque os plugins que dependem dele.
3. Reinicie.

Geyser-Spigot e Floodgate são opcionais. Com o Geyser no mesmo servidor, o motor Bedrock liga sozinho.

`/dje status` mostra quais plugins estão usando o DJE e quantas entidades, animações e áreas clicáveis cada um tem.

## Usando num plugin

`plugin.yml` do seu plugin:

```yaml
depend: [DJE]
```

`build.gradle.kts` (via JitPack, direto deste repositório):

```kotlin
repositories {
    maven("https://jitpack.io")
}
dependencies {
    compileOnly("com.github.ferronatin:DJE:<tag ou commit>")
}
```

Também dá para usar localmente: rode `./gradlew publishToMavenLocal` aqui, coloque `mavenLocal()` no seu projeto e declare `compileOnly("dev.ferronatin:dje:0.3.0")`.

```java
public final class MeuPlugin extends JavaPlugin {
    private DJEContext dje;

    @Override
    public void onEnable() {
        dje = DJE.of(this); // tudo que passar por aqui é limpo quando o plugin desligar
    }
}
```

---

## O que tem na API

### Displays: `dje.block / item / text / pixel / spawn`

```java
BlockDisplay pedra = dje.block(loc, Material.STONE.createBlockData(),
        DisplayOptions.of().matrix(Transforms.centered()).glow(Color.AQUA).fullBright());

TextDisplay px = dje.pixel(loc, Color.fromARGB(255, 255, 0, 0), null); // quadrado de 1x1 bloco
```

`DisplayOptions` reúne as opções: matriz, billboard, brilho, glow, distância de visão, sombra, caixa de corte, `teleportDuration`, persistência e tags.

Por padrão as entidades **não são salvas no mundo**: somem ao descarregar o chunk e são apagadas quando o seu plugin desliga. Com `persistent(true)` elas ficam salvas e passam a ser responsabilidade sua.

### Matrizes prontas: `Transforms`

- `centered()` / `grounded()`: bloco centralizado (o padrão do jogo é o canto).
- `segment(a, b, grossura)`: bloco esticado de A até B (cabo, corrente, corda, viga).
- `rotateAround(pivô, eixo, ângulo)` e `rotationTo(de, para)`.
- `pixel(x, y, z, w, h)` / `pixelUnit()`: retângulo de cor com text display.

### Grupos: `DisplayGroup` + `Pose`

Vários displays que se movem como um objeto só. Todas as partes ficam na mesma posição de entidade (a origem do grupo), e a forma de cada uma está na matriz local dela. Mover ou girar o grupo é trocar a `Pose`, e o cliente interpola tudo junto.

```java
DisplayGroup g = dje.group(origem);
g.block(Material.OAK_PLANKS.createBlockData(), new Matrix4f().translate(0, 0, 0));
g.block(Material.OAK_PLANKS.createBlockData(), new Matrix4f().translate(0, 1, 0));

Pose aberta = Pose.identity().pivot(0, 0, 0).rotateY((float) Math.toRadians(-90));
dje.animate(g, aberta, 20, Easing.BACK_OUT);
```

A `Pose` guarda posição, rotação (quaternion), escala e pivô. `Pose.lerp` mistura duas poses sem deformar (usa slerp na rotação).

### Copiar blocos do mundo: `dje.capture`

```java
Set<Block> arvore = BlockScan.connected(tronco,
        b -> Tag.LOGS.isTagged(b.getType()) || Tag.LEAVES.isTagged(b.getType()), 400, true);
DisplayGroup g = dje.capture(arvore, tronco.getLocation(), true); // true = tira os blocos do mundo
// ... anima ...
g.restoreBlocks(); // devolve os blocos originais (portão fechando, por exemplo)
```

`BlockScan.connected(...)` busca blocos ligados entre si (árvores, veios de minério). `BlockScan.box(...)` pega todos os blocos de uma área.

### Animação: `dje.animate`, `dje.timeline`, `Easing`

```java
dje.timeline()
   .pose(portao, aberto, 20, Easing.BACK_OUT)
   .run(() -> world.playSound(loc, Sound.BLOCK_IRON_DOOR_OPEN, 1, 1))
   .wait(60)
   .pose(portao, fechado, 20, Easing.EASE_IN)
   .loop(false)
   .play();
```

- **Curvas:** `LINEAR`, `EASE_IN/OUT/IN_OUT`, `CUBIC_*`, `BACK_OUT`, `BOUNCE_OUT`, `ELASTIC_OUT`, `STEP`.
- **Interpolação nativa:** `LINEAR` manda um pacote só e o jogo interpola. As outras curvas mandam uma pose a cada `animacao.passo-ticks` (padrão 2) e o cliente interpola o meio.
- **Espera automática:** peças recém-criadas esperam 2 ticks antes de animar. Sem isso, o cliente pularia direto para o fim.
- **Um relógio por plugin:** fica parado quando nada está animando. Também dá para tocar animações próprias implementando `Animation`.

### Áreas clicáveis: `dje.hitbox`

```java
dje.hitbox(loc, 1.5f, 2f)
   .onRightClick(p -> abrir())
   .onLeftClick(p -> fechar())
   .permission("meuplugin.usar")
   .cooldown(20)
   .data(meuPortao);
```

É uma entidade `Interaction`, então funciona até de mão vazia. O clique direito no ar com a mão vazia não chega ao servidor, por isso não serve para isso.

### Blocos temporários: `dje.tempBlock`

```java
dje.tempBlock(minerio, Material.STONE.createBlockData(), 20 * 30,
        b -> b.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, b.getLocation().add(.5, .5, .5), 10));
```

O bloco volta sozinho depois do tempo.

- As trocas ficam salvas em `plugins/DJE/blocos-temporarios.yml`. Se o servidor cair, os blocos voltam quando ele ligar.
- Quando o servidor ou o seu plugin desliga, tudo é devolvido na hora.

### Câmera cinematográfica: `CameraPath` + `dje.cinematic`

```java
CameraPath path = new CameraPath().add(p1).add(p2).add(p3); // Location com yaw/pitch
dje.cinematic(player, path, 20 * 8, Easing.EASE_IN_OUT, () -> player.sendMessage("Bem-vindo!"));
```

- **Trajeto:** curva Catmull-Rom que passa por todos os pontos, com direção suave. `path.save(section)` e `CameraPath.load(section)` gravam e leem o trajeto no config.
- **Java:** o jogador vira espectador dentro de um ItemDisplay invisível que anda liso pelo trajeto. Shift não sai da cinemática.
- **Bedrock:** o próprio jogador é teleportado pelo trajeto, em espectador.
- **Segurança:** o modo de jogo e o lugar de antes ficam salvos no jogador. Se ele sair ou o servidor cair, volta ao normal.

### Bedrock: `dje.isBedrock`, `dje.bedrock()`

```java
if (dje.isBedrock(player)) { /* versão alternativa */ }

dje.bedrock().onlyJava(displayBonito);   // só Java vê
dje.bedrock().onlyBedrock(alternativa);  // só Bedrock vê
```

- **Detecção:** `isBedrock` usa o motor DBE quando o Geyser está no servidor. Sem ele, usa a API do Floodgate ou do Geyser, o que também funciona com Geyser no proxy.
- **Pixels e colisão:** o motor DBE embutido atua nas entidades com a tag `dje`. Pixels (text displays de cor) viram formas nativas do Bedrock, sem deformar, e os shulkers invisíveis de colisão ganham o tamanho certo no cliente Bedrock.
- **Comando:** `/dje bedrock [status|pixels <modo>|colisao <modo>] [jogador]`.
- **Limite importante:** o Geyser **não desenha BlockDisplay/ItemDisplay** no Bedrock. Para quem joga no Bedrock, use pixels, que o DBE desenha, ou dê uma alternativa com `onlyBedrock` e `isBedrock`.
- **Convivência:** o DJE e o DE Studio podem rodar no mesmo servidor. Cada motor só mexe nas entidades da própria tag (`dje` / `destudio`).

### Modelos do Blockbench: `dje.loadModel` + `dje.spawnModel`

O DJE lê o `.bbmodel` direto, com a textura embutida, os grupos e as **animações do Blockbench**. Não precisa passar pelo DE Studio.

```java
BakedModel rena = dje.loadModel(new File(getDataFolder(), "rena.bbmodel"),
        BakeOptions.of().mode(BakeOptions.Mode.CORES).scale(0.4f).fullBright(true));

ModelInstance m = dje.spawnModel(rena, local, 150, pronto -> pronto.play("walk", true));
m.pose(Pose.identity().rotateY(yaw), 0);     // gira o modelo inteiro
m.moveTo(outroLugar, 3);                      // move tudo com 1 pacote por veículo, liso
m.select("tampa", p -> p.from()[1] >= 7);     // grupo de peças por regra
m.posePart("tampa", Pose.identity().translate(0, 1, 0), 10);
m.addExtra(display, matriz, "paraquedas");    // peças suas presas ao modelo
m.removePart("paraquedas");
```

| Modo | Uma peça por | Bedrock | Quando usar |
|---|---|---|---|
| `CORES` | face, com a cor que mais aparece nela | ✅ (DBE) | Padrão; bom equilíbrio |
| `DETALHE` | célula de uma grade de até N×N por face, juntando vizinhos de mesma cor | ✅ (DBE) | Modelos pequenos de perto |
| `BLOCOS` | cubo, usando o bloco de cor mais parecida | ❌ | O mais leve |

- **Faces escondidas:** faces entre cubos encostados não viram entidade.
- **Cores:** `quantize(n)` arredonda as cores, o que junta mais peças. `colorFilter` recolore o modelo (`BakeOptions.hueShift(120)`, `BakeOptions.tint(0xFFC21A)`).
- **Peças por veículo:** cada veículo leva no máximo 64 peças. O jogo procura cada passageiro numa lista, então um veículo com milhares de peças custa caro: no teste, o trenó com 3.000 peças caiu de ~50 ms para ~8 ms por tick.
- **Animações:** rotação, posição e escala por osso, com interpolação linear, catmullrom e step, nos modos loop, once e hold. Use `animationStep(n)` para mandar uma pose a cada n ticks; o cliente interpola o meio.
- **Limites:** não lê malhas livres (mesh) nem expressões molang.

**Desempenho:** ao aplicar matrizes, o DJE separa giro e escala sozinho (`Transforms.decompose`) e só usa o SVD lento do jogo quando a matriz tem cisalhamento.

### Utilidades comuns (`dev.ferronatin.dje.util`)

Coisas que todo plugin da agência repete:

- **`Messages`:** mensagens em MiniMessage lidas do config (seção `mensagens:` com `prefixo`). Tem `send`, `sendLines` (lista de linhas), `title` e os placeholders `Messages.ph("nome", valor)`.
- **`Selection` + `Region`:** seleção de área com `/x pos1` e `/x pos2`, mostrando o contorno com partículas. `Region` é uma caixa de blocos com `contains`, `blocks`, `center`, além de `save` e `load` no YAML.
- **`Items`:** guarda itens como texto (Base64) sem perder encantos, nomes ou componentes. É o que a lápide usa.
- **`DisplayGroup.partCenter(part)` / `worldPoint(local)`:** mostram onde cada peça está no mundo depois de animar. Servem para dropar itens onde a árvore caiu ou recolocar blocos onde a ponte parou.
- **`dje.tempBlock(bloco, temporário, original, ticks, aoVoltar)`:** informa o bloco original, útil dentro do `BlockBreakEvent`, quando no mundo já só tem ar. `tempBlocks().restoreWhere(...)` e `countWhere(...)` devolvem ou contam os blocos temporários de uma área.

### Tarefas: `dje.later / dje.timer`

Agendamentos que são cancelados sozinhos quando o plugin desliga.

---

## Demonstrações

`/dje demo <grupo|arvore|pixel|camera|bloco>` (permissão `dje.admin`):

| Demo | O que mostra |
|---|---|
| `grupo` | Parede 3x3 que tomba com `BOUNCE_OUT` e levanta com `BACK_OUT` |
| `arvore` | Olhando para um tronco: a árvore vira displays, cai e depois volta |
| `pixel` | Carinha 5x5 de pixels girando (o que o Bedrock vê pelo DBE) |
| `camera` | Cinemática de 6 s em volta do jogador |
| `bloco` | O bloco que você olha vira bedrock por 3 s e volta |

## Estrutura

```
dev.ferronatin.dje
├── DJE, DJEContext, DJEPlugin, DJECommand
├── display/   DisplayOptions, Transforms, Pose, DisplayGroup, BlockCapture
├── anim/      Easing, Animation, Animator, PoseTween, Timeline
├── interact/  Hitbox, HitboxRegistry
├── block/     BlockScan, TempBlocks
├── camera/    CameraPath, Cinematics
├── model/     BBModel, ModelBaker, BakeOptions, BakedModel, ModelInstance
├── bedrock/   Bedrock (fachada) + motor DBE (BedrockBridge, PixelEngine, GeyserWire, ...)
└── util/      Keys
```

## Compilar

```
./gradlew build
```

O jar sai em `build/libs/DJE-<versão>.jar` (também gera `-sources` e `-javadoc`). Testes: `./gradlew test`.

## Estado

- **Testado** num Paper 1.21.4 com um bot: grupos, captura de árvore, pixels, câmera, blocos temporários e limpeza.
- **Ainda sem teste visual com cliente Bedrock real:** o motor DBE veio do DE Studio, onde os pixels e a colisão foram validados.
