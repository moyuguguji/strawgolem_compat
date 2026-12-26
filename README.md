# Straw Golem Compat（稻草傀儡通用兼容附属）

[中文](#中文简介) | [English](#english)

---

## 中文简介

为 [Straw Golem Updated (Straw Golem Rebaled Updated)](https://www.curseforge.com/minecraft/mc-mods/straw-golem-rebaled-updated) 制作的 **Minecraft 1.21.1 NeoForge** 附属模组，使稻草傀儡能够通用支持其他模组的**作物收割/补种/拾取**与**存储容器投递/绑定**。

## 核心功能

### 1. 模组存储容器兼容（NeoForge `IItemHandler`）
- **通用能力支持**：接入 NeoForge `Capabilities.ItemHandler.BLOCK`，原生支持不实现原版 `Container` 接口的各类模组存储方块（如 Functional Storage 抽屉与控制器、Storage Drawers、Sophisticated Storage 精致存储、Create 机械动力物品保险库、AE2 接口/箱子、Iron Chests、Mekanism 储物箱、Farmer's Delight 篮子等），并完整支持原版大箱子全部 54 格。
- **投递前模拟检测**：自动模拟插入（`ItemHandlerHelper.insertItemStacked(..., true)`）：
  - 自动跳过已满的箱子/木桶，转投下一个可用容器；
  - 自动跳过锁定了其他物品或过滤不匹配的抽屉，精准投递到对应物品抽屉或空抽屉；
  - 支持部分堆叠放入（剩余物品保留在傀儡手中继续投递，不会覆盖或溢出堆栈）。
- **潜行右键优先绑定模组容器**：空手潜行右键稻草傀儡进入指定模式后，可直接潜行右键任意模组 `IItemHandler` 存储方块将其设为优先投递容器。
- **防误投原版非存储方块**：默认在自动检索时忽略堆肥桶、熔炉、高炉、烟熏炉、酿造台、唱片机、雕纹书架、合成器与饰纹陶罐（若玩家主动潜行右键绑定或加入白名单则依然允许投递）。
- 修复原版附属基座 `GolemDepositGoal` 在首次投递后 `done` 未重置的问题。

### 2. 模组作物通用收割与补种
- **全类型模组作物识别**：
  - 任意 `CropBlock` 子类（自动通过 `getAgeProperty()` 获取真实成熟属性，重种时保留 `WATERLOGGED`、`ROPELOGGED`、`FACING` 等附加方块状态）；
  - 双格高作物（如瓶子草、补充模组亚麻、玉米、大麻等 `DoubleBlockHalf` 作物，仅定位底部并安全重置，避免刷物品或悬浮半格）；
  - 浆果丛与发光浆果藤（`SweetBerryBushBlock` 及其子类如新生魔艺魔源浆果丛、`CaveVines` 发光浆果等，保留丛体并重置到正确结果阶段）；
  - 可可豆（`CocoaBlock`）与下界疣；
  - 带有常见成熟整数属性（`age`/`stage`/`growth`/`maturity`/`berries`/`ripe`）或布尔成熟属性（`berries`/`ripe`/`mature`/`has_berries`/`has_fruit`）的模组 `BushBlock`、`BonemealableBlock` 或标签作物（`#minecraft:crops`、`#c:crops`、`#strawgolem:crops`）；
  - 任意绑定到 `AttachedStemBlock` 的模组瓜果方块（修复原版仅硬编码南瓜/西瓜与配置优先级 Bug）；
  - 可选柱状作物（甘蔗、竹子、仙人掌等 `#strawgolem_compat:column_crops`，仅收割根部以上，默认关闭可在配置中开启）。
- **安全模拟右键收获**：对 `#strawgolem_compat:right_click_harvest_crops`（如浆果丛、发光浆果、农夫乐事番茄藤、新生魔艺魔源浆果等）及无直接战利品掉落的右键作物，通过 `FakePlayer` 安全模拟右键收获并捕获产出。
- **多产出掉落不丢失**：模组作物同时掉落多种产出时，主产出交由傀儡搬运，其余非种子产出自动掉落到地面供傀儡继续拾取，不再被静默丢弃。

### 3. 模组作物掉落物拾取修复与扩展
- 修复原版 `GolemGrabGoal` 仅静态读取 `#minecraft:crops` 且在客户端初始化后永久失效的 Bug。
- 支持拾取 `#c:crops`、`#c:foods/fruit`、`#c:foods/vegetable`、`#c:foods/berry`、`#c:grains`、`#c:seeds`、`#minecraft:villager_plantable_seeds`、全部已注册作物的战利品掉落，以及傀儡实际收割过的任意模组产出。

### 4. 原版 AI 呆住与单次仅拿取 1 个 Bug 修复
- **修复稻草傀儡呆住/卡死的全部核心原因**：
  - 修复 `GolemGrabGoal.pickupTicks` 永远不重置导致第二次捡掉落物时永久死循环发呆的 Bug（并修复目标空指针异常）。
  - 修复 `MoveToBlockGoal.getMoveToTarget()` 默认指向 `blockPos.above()` 导致傀儡反复尝试爬上箱子/作物上方并打断收割或卡死的 Bug。
  - 修复 `ReachHelper.canReach` 距离（1.5 格）过窄与 `moveTo(..., accuracy=0)` 冲突，导致傀儡停在箱子/抽屉/耕地前 1.55 格处无限发呆的 Bug，同时在已触达目标时避免重复 A* 寻路失败。
  - 修复 `GolemHarvestGoal` 预览为空时永久卡死、收获/投递/拾取缺少卡死超时退避与冷却跳过机制的 Bug。
  - 修复 `VisionHelper` 垂直扫描 `±12` 与 `canSee`（`±3`）不一致的浪费与错判，并扩大已绑定优先容器的返程可见半径（默认 48 格），以及在无可用容器时允许傀儡漫游脱困。
- **修复收获只能拿取 1 个的问题**：
  - 自动合并单次战利品表多掉落池及右键多次弹出（`popResource`）产生的相同物品堆叠，避免一次只拿到 1 个。
  - 默认支持单趟连续收割并堆叠搬运同类作物/地面掉落物（上限可在配置 `maxCarryCount` 中调整，默认 64，溢出部分安全掉落不吞物品），周围无同类可堆叠作物或拿满后一次性送回存储容器。

## 配置与数据包标签

- **配置文件**：`config/strawgolem_compat-common.toml`（支持客户端 Mods 界面直接配置）
- **数据包方块标签**（`data/strawgolem_compat/tags/block/`）：
  - `storage_whitelist` / `storage_blacklist`
  - `crop_whitelist` / `crop_blacklist`
  - `right_click_harvest_crops`
  - `column_crops`
  - `stem_fruits`
- **数据包物品标签**（`data/strawgolem_compat/tags/item/`）：
  - `grabbable_items` / `grab_blacklist`

### 许可证
本项目采用 [MIT License](LICENSE) 开源。

---

## English

A **Minecraft 1.21.1 (NeoForge)** addon for [Straw Golem Updated](https://www.curseforge.com/minecraft/mc-mods/straw-golem-rebaled-updated) that adds universal modded crop harvesting, crop item pickup, and NeoForge `IItemHandler` storage container compatibility.

### Key Features
- **Universal Storage Compatibility (`IItemHandler`)**: Supports modded storage blocks (Functional Storage, Storage Drawers, Sophisticated Storage, Create vaults, AE2 interfaces/chests, Iron Chests, Mekanism bins, Farmer's Delight baskets, etc.) and full 54-slot vanilla double chests, with simulated insertion checks, sneak-right-click priority binding, and non-storage block filtering.
- **Universal Modded Crop Harvesting & Replanting**: Supports `CropBlock` subclasses (preserving properties like `WATERLOGGED`/`ROPELOGGED`/`FACING`), double-block-tall crops, berry bushes & cave vines, cocoa & nether wart, tag/property-based crops, modded `AttachedStemBlock` fruits, optional column crops, and safe `FakePlayer` right-click harvesting.
- **Drop Pickup & AI Fixes**: Fixes static `#minecraft:crops` pickup bug, `GolemGrabGoal.pickupTicks` reset bug, `MoveToBlockGoal.getMoveToTarget()` targeting above blocks, `ReachHelper.canReach` stalls, and single-item pickup limits (stacks up to configurable `maxCarryCount`, default `64`).

### Config & Datapack Tags
- Config: `config/strawgolem_compat-common.toml`
- Block tags (`data/strawgolem_compat/tags/block/`): `storage_whitelist`, `storage_blacklist`, `crop_whitelist`, `crop_blacklist`, `right_click_harvest_crops`, `column_crops`, `stem_fruits`
- Item tags (`data/strawgolem_compat/tags/item/`): `grabbable_items`, `grab_blacklist`

### License
Licensed under the [MIT License](LICENSE).
