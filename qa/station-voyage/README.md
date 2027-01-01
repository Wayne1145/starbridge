# 空间站航程测试

在独立的 `nogui` 专用服务器里，用原版高级火箭和 Galacticraft 飞完空间站玩法的一整圈，再重启一次检查存档。不需要图形界面。

测试附属只调用玩家操作会触发的服务端入口，不改 Starbridge 的数据。它做的事：

1. 地面上的舰桥起航必须被拒绝。
2. 按高级火箭的流程展开一座空间站，放上舰桥、货箱和发射台，用原版组装机造一枚火箭。
3. 依次飞往**月球、母港、火星**。每一程核对：空间站环绕的星球、星图出发地、航费、降落点在实地上、舰桥和驾驶员没有移动、箱里 17 颗钻石还在。
4. 每到一站，核对站上火箭的芯片拿到了降落点；驾驶员右键坐进火箭，由高级火箭自己降落到该位置，再从地面发射，回到空间站甲板。三站用的是同一枚火箭，都从甲板上同一个位置出发。落地后和回站后都核对人还在座椅上。
5. 重启服务器，核对空间站仍在火星轨道，三处降落点都还在。另一座环绕着不存在的星球的空间站，要被送回地球轨道。

月球和火星要分开测：高级火箭自己登记了 Galacticraft 月球（Luna），其余原包星球它都不认识。火箭必须真的载人：高级火箭对带座椅的火箭多一道发射检查，而空火箭返站时直接出现在站台中心，没有原版对接垫就会从甲板里掉下去。

## 运行

需要一份启动过一次的完整专用服务器：Forge 47.4.28、已接受的 `eula.txt`、`mods/` 和 `retrofit/mods/` 里的原包。ExtraPlanets 和 GalaxySpace 可以不装，航程只用 Galacticraft 的星球。脚本只复制它，不改动原目录，也不复制其中的存档。

```sh
./gradlew reobfJar reobfStationVoyageQaJar -I qa/station-voyage/fixture.init.gradle
./gradlew dockJar -PretrofitInstance=<服务器目录>
python qa/station-voyage/run.py --server <服务器目录> --run <新的空目录> --java <JDK 17 的 java>
```

Valkyrien Skies 给每个维度各建一个物理世界，全套原包约有 90 个维度，内存不够时物理引擎会让 JVM 直接崩溃（日志里有 `KrunchJni64.dll`），这不是航程失败。空间站航程不使用它，内存紧张时可以从 `mods/` 里拿掉，但这样就没有测到与它共存的情况。

另有两种单独的测试，参数相同，各自启动一次服务器：

- 加 `--crew`：两名会受伤的生存玩家穿着安装说明里的装备，各带一枚火箭同乘一座空间站，飞月球和火星。途中有人离线重进，有人留在月面，有人在降落途中退出。本机约 12 分钟。
- 加 `--seats`：坐在每种 Galacticraft、ExtraPlanets、GalaxySpace 载具里退出再进来，核对座位、燃料和货物。约 3 分钟。

装了 ExtraPlanets 和 GalaxySpace 时，先按[安装说明](../../docs/install-original.md)改好两项共存设置，否则 Retrofit 会跳过 GalaxySpace。

结果写在 `<新的空目录>/station-voyage-fly.json` 和 `station-voyage-reopen.json`，`result` 应为 `PASS`。

## 没有覆盖

- 图形客户端：星图、入轨仪、舰桥按钮的画面和点击。这些由托管的 [`creative-flight`](../remote-ui/README.md) 场景核对，它共用本目录 `src/shared/java` 里搭空间站和驾驶火箭的代码。
- 真人玩家。驾驶员是服务器里的模拟玩家。只有 `--crew` 的两名玩家会受伤。
- 用火箭把空间站发射上天。测试从空间站到达轨道、开始展开的那一步接手。
- 导航校准和站上发电。测试直接设为 2 级导航并充满能量。
- 轨道随机事件，测试中关闭。
