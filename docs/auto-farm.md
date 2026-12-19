# AutoFarm

AutoFarm 位于 World 分类。它参考了 [Wurst7 AutoFarm](https://github.com/Wurst-Imperium/Wurst7/blob/master/src/main/java/net/wurstclient/hacks/AutoFarmHack.java) 的范围扫描、成熟作物收割和记忆收割位置后补种的行为，并按本仓库的事件、背包与方块工具实现。上游项目采用 GNU GPL v3。

当前支持小麦、胡萝卜、马铃薯、甜菜根、下界疣和甜浆果。范围为 1 至 6 格，默认 5 格。`plant-held-seeds` 默认开启，`plant` 可选择跟随手持物或固定播种一种作物。固定选择的种子会先用快捷栏物品，快捷栏没有时会从主背包交换到当前快捷栏槽，耗尽后继续取下一组同类种子。播种时会检查作物对应的种植方块，包括耕地、灵魂沙和泥土。`replant` 默认开启，会在模块启用期间记录过的收割位置补种。`speed` 控制播种、补种和收割操作的频率，范围每秒 1 至 20 次，默认每秒 4 次。实际频率受游戏 tick 速率和方块挖掘时间影响。

模块每次只处理一个最近的成熟作物或补种位置，并在操作之间等待 4 tick。甜浆果通过交互收获，其余支持类型通过原版破坏流程收获。
