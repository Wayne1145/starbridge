# Starbridge 接手入口

只写现状。过程记录放历史文件，测试结论放 [验证索引](verification.md)。

## 现在的玩法

高级火箭的火箭保持原版实体，负责地面与空间站之间的往返。舰桥放在高级火箭空间站上，整座空间站就是飞船，可以飞往星图上的所有星球。Valkyrien Skies 飞船只在星球表面飞。

一趟航程在代码里的顺序：

1. `voyage/Voyages.depart`：检查权限、导航等级、能量，并由 `station/StationLink.bind` 测出空间站范围。
2. `orbit/OrbitModule`：模拟轨道飞行。
3. `orbit/LandingControl`：勘测火箭降落点。
4. `station/StationVoyage.arrive`：扣航费，调用高级火箭的 `moveStationToBody` 入轨。
5. `compat/rocketry/RocketRouting`：把降落点写进站上火箭的空间站芯片。

高级火箭只认识自己登记过的星球：主世界、Galacticraft 月球和它自己生成的星球。对其余星球，`StationLink.enterOrbit` 补写空间站的环绕编号，`legacy-dock` 的 `DockTransformer` 放行载人火箭的往返，并去掉原版读档时的检查，因为那一刻其他模组还没登记星球；`StationLink.recallStranded` 在服务器启动完成后补做这个检查。改这几处时要一起测，缺一处就会回不了站，或者重启后空间站回到地球。

Retrofit 在每个维度各给玩家一个旧版玩家对象。高级火箭换维度后让旧对象坐进新火箭，`compat/rocketry/RocketRiders` 等火箭实体出现后，把座位交给新对象并同步给真正的玩家。旧火箭在标记死亡前已经改挂到新世界，Retrofit 因此删错了实体表，`DepartedRockets` 负责把它从出发的世界清掉，否则同一发射台第二次发射会被顶住。

管理员诊断命令：`/starbridge station info`、`/starbridge station orbit <目的地>`、`/starbridge rocket target <目的地>`。

## 旧流程的期限

`CabinApproach`、`HullTransit` 的搬运部分、`ArrivalDeck`、`OrbitSpace`、`RocketTransfer`、`SurfaceDeparture` 只用来走完旧存档里进行中的航程。`0.3.x` 保留，**`0.4.0` 删除**。不要给它们加新功能。删除时要一起处理仍走旧流程的 `qa/` 套件。

## 环境

- Forge 1.20.1 / 47.4.28，Java 17，Retrofit 0.6.2-beta，Valkyrien Skies 2.4.11。版本锁定见 `pack/original-spaceflight.lock.json`。
- 公开仓库 `Wayne1145/starbridge`，从 `main` 开短期分支，经 PR 合并。`main` 要求 `build` 通过。
- 本机用 `C:/Program Files/Java/jdk-17` 和仓库内的 `.gradle-user` 构建。
- **本机桌面归用户使用。** 只做构建、单元测试、读档和 `nogui` 专用服务器，不启动游戏客户端。[工作规则](../../AGENTS.md)

## 测试代码在哪里

- `src/test`：单元测试。
- `src/fixtures`：游戏内测试、基准船坞和联机夹具。不进发行包，`verifyProductionJar` 会检查。需要夹具的 QA 用 `./gradlew reobfQaJar` 产出的 `build/qa/fixtures/` 包，整个替换发行包。
- `qa/station-voyage`：空间站航程的专用服务器测试，用的是发行包。改动上面五步中的任何一步都要重跑。
- 其余 `qa/` 套件大多验证旧流程。

## 待办

1. **图形客户端没有核对过新玩法。** 需要用户在自己的客户端里走一遍：星图、入轨仪选点、「进入轨道」、坐火箭下去再回来。
2. **没有测过与 Valkyrien Skies 共存时的空间站航程。** 本机内存不够，全套原包加 VS 启动时物理引擎会崩（`KrunchJni64.dll`）。空间站航程本身不用 VS。
3. **托管测试还停在旧玩法。** `remote-gui.yml` 的 `creative-flight` 验证旧舱段流程，现在无法起航；它和 `qa/native-fuel` 的 `FactoryTrial` 都要改用 `reobfQaJar` 的包。
4. **`0.4.0` 删除旧流程**，范围见上文。
5. 没有调用者的 `ShipCoreBlockEntity.addFuel(ItemStack, Player)` 和仍写着「固定船舱」的 `nav.starbridge.flight.cabin_space`，可以随第 4 项一起处理。

[代码索引](code-map.md) · [验证索引](verification.md) · [测试报告](../../docs/test-report.md) · [融合大纲](../../docs/integration-plan.md) · [2026-12-06 之前的接手记录](development-history-2026-12-06.md) · [更早的历史](development-history-2026-11-23.md)
