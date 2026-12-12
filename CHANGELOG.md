# 更新记录 / Changelog

## 1.1.6

- 适配新版阿秋模组核心（1.1.0）：游戏内输入 `/wiki 模组名称`，聊天栏会给出打开这个模组 WIKI 的选项，可以选在线 WIKI 或本地 WIKI；本地没有缓存时，本地 WIKI 显示「[本地Wiki未缓存]」。

---

- Updated to the new Arqiu Core (1.1.0): type `/wiki <mod name>` in game and the chat offers to open this mod's wiki, online or local; if the local copy isn't cached yet, the local option shows "[本地Wiki未缓存]".

## 1.1.5

- 优化通用模组逻辑，转而使用通用库（阿秋模组核心 Arqiu Core，已内嵌进 jar，无需另装）而非重复代码。

---

- Common features now come from a shared library (Arqiu Core, bundled inside the jar — no separate install needed) instead of duplicated code.

## 1.1.4

- 新增：长矛适配（仅 26.1.2 / 26.3）。
- 修复部分附魔 / 效果在特定情况下没有提供「基础攻击力加成」的问题。
- 烟花火箭的爆炸伤害改为根据弩的面板计算。
- 调整多重射击附魔的效果。
- 调整烟花箭相关效果。
- 修复部分 JEI 配方不显示的问题。
- 现在不同玩家、不同类型的伤害分别计算无敌帧。

---

- Added: spear support (26.1.2 / 26.3 only).
- Fixed some enchantments / effects not granting their "base attack damage bonus" in certain cases.
- Firework rocket explosion damage is now based on the crossbow's stats.
- Adjusted the Multishot enchantment.
- Adjusted firework-arrow effects.
- Fixed some JEI recipes not showing.
- Invulnerability frames are now tracked separately per player and per damage type.

## 1.1.3

- 新增：在 NeoForge 的模组列表里可以直接打开配置界面。
- 模组列表里的模组名称和简介随游戏语言切换，中文名、英文名都能搜索到。
- 修复：用炼药锅洗去镀金后，已损耗的耐久可能超过新的耐久上限，导致装备下一次使用就损坏；现在至少保留 1 点耐久。
- 修复（1.21.1）：染色的皮革盔甲显示为未染色。
- 修复若干可能导致存档保存出错或服务端崩溃的问题。
- 优化镀金物品的渲染性能。
- 许可证改为 LGPL-3.0（代码）与 CC BY-NC-SA 4.0（素材）。

---

- Added a config screen, available from the NeoForge mod list.
- The mod name and description in the mod list now follow the game language; both the Chinese and English names are searchable.
- Fixed: after washing off gilding in a cauldron, used durability could exceed the new maximum and break the item on its next use; at least 1 durability is now kept.
- Fixed (1.21.1): dyed leather armor showed as undyed.
- Fixed several issues that could cause save errors or server crashes.
- Improved rendering performance of gilded items.
- License changed to LGPL-3.0 (code) and CC BY-NC-SA 4.0 (assets).

## 1.1.2

- 重绘聚融金源铸模的贴图。
- 略微调整复合金源铸模、聚融金源镀板的贴图。

---

- Redrew the Polyfusive Origold Mold texture.
- Slightly adjusted the Compound Origold Mold and Polyfusive Origold Coatboard textures.

## 1.1.1

- 加入对附属模组《金源工艺：源金渴望》与《金源工艺：古金极锻》的 action bar 接口适配。

---

- Added action bar API support for the add-ons OriGolds: Gilding Avarice and OriGolds: Ancient Reforge.

## 1.1.0

- 更改附魔、药水效果，改为基础加成。
- 更改远程武器暴击机制。

---

- Enchantment and potion effects now count as base bonuses.
- Reworked critical hits for ranged weapons.

## 1.0.0

- 加入原版金装备重做。
- 加入镀金系统。

---

- Reworked vanilla golden gear.
- Added the gilding system.
