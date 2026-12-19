# xiaohansense

![xiaohansense 的白金 XH 标志与游戏内 Night Mode 极光设置页](.github/assets/xiaohansense.webp)

**xiaohansense** 是一款面向 Minecraft Java 版的 Fabric 客户端模组。你可以在游戏里搜索和配置模块，调整 HUD、第三人称镜头和世界光效。按一下 <kbd>Insert</kbd> 隐藏菜单，看看调整后的画面。再按一次，接着编辑刚才的设置。

[安装](#安装) · [菜单操作](#菜单操作) · [画面与界面](#画面与界面) · [从源码构建](#从源码构建)

## 安装

当前主分支仅维护 **Minecraft 26.4.1**。以下是本项目用于构建的版本组合。

| 组件 | 版本 |
| --- | --- |
| Minecraft Java 版 | 26.4.1 |
| [Fabric Loader](https://fabricmc.net/use/installer/) | 0.20.1 |
| [Fabric API](https://modrinth.com/mod/fabric-api/versions) | `0.170.0+26.4.1` |
| Java | 25 |

1. 在启动器里创建 Minecraft 26.4.1 的 Fabric 实例，确认它使用 Java 25。
2. 将 `xiaohansense-26.4.1.jar` 和对应版本的 Fabric API 放进该实例的 `mods` 文件夹。如果手头只有源码，先[构建 JAR](#从源码构建)。
3. 启动游戏，在标题画面或进入世界后按 <kbd>Insert</kbd> 打开菜单。键盘没有这个键时，可在游戏的按键绑定中找到 `Open GUI` 并改键。

模组元数据声明的加载范围是 `>=26.2`。当前二进制仅针对 Minecraft 26.4.1 构建和维护，其他游戏版本的兼容性需要单独验证。

## 菜单操作

| 想做什么 | 操作 |
| --- | --- |
| 查找模块 | 在主页直接输入英文字母，或按 <kbd>Ctrl</kbd> + <kbd>F</kbd> 聚焦搜索框。搜索会匹配所有分类的模块名称和说明。 |
| 浏览和切换 | 每页最多显示 4 × 4 张卡片。在卡片区用滚轮翻页，左键点击卡片启停模块，右键打开详细设置。 |
| 收藏常用模块 | 点击详情页右上角的星标，之后从左侧 `Favorites` 进入。 |
| 调整菜单外观 | 点击左下角头像，在 `Menu Scale` 选择 100% 或 125%。点击 `Style` 旁的日月图标切换深浅主题，点击色块调整强调色。 |
| 创建和管理档案 | 点击左下角头像中的 `Profile`。输入名称并点加号创建当前设置快照；点击其他档案切换，点击当前档案保存。每行右侧图标分别用于重命名和删除。详见[档案说明](docs/profiles.md)。 |
| 暂时收起菜单 | 按 <kbd>Insert</kbd> 隐藏整个菜单。再次打开时保留当前页面、搜索词、滚动位置和未完成的编辑。 |
| 逐层返回 | 按 <kbd>Esc</kbd> 关闭当前弹层或返回上一页。 |

## 画面与界面

**打开封面中的极光设置页**

1. 在主页输入 `night`，右键点击 **Night Mode** 卡片。
2. 在 `General` 中选择 `Aurora` 模式，点击右上角的开关启用模块。
3. 切到 `Aurora Sky`，点击色块选色，拖动滑杆调整亮度和移动速度。回到主世界，抬头查看效果。

| 菜单位置 | 功能 |
| --- | --- |
| Render → Motion Blur | `Classic` 提供多帧拖影，`Velocity` 沿运动方向采样。可单独选择手持物是否参与模糊，准星、文字和菜单保持清晰。 |
| Render → 3rd Person+ | 调整镜头高度、距离、视野和平滑程度。开启时切到背后第三人称，关闭时回到第一人称。 |
| Render → HUD | 在左上角查看已启用的模块。右下角的模块切换通知独立显示，关闭 HUD 模块后仍可收到反馈。 |
| Misc → Newer GUI | 自定义九格快捷栏的底色与描边。打开支持的箱子时，箱内物品和玩家背包以两张卡片并排显示在箱盖内侧。 |

**使用 Iris 光影包时**，Motion Blur 会暂停，Night Mode 仅保留调色。若要查看自定义天空、光照和手持物特效，请先关闭光影包。

## 从源码构建

安装 JDK 25，将 `JAVA_HOME` 指向该 JDK，在仓库根目录使用自带的 Gradle Wrapper。首次构建需要联网下载依赖。

| 平台 | 命令 |
| --- | --- |
| Windows PowerShell | `.\gradlew.bat build` |
| macOS / Linux | `sh ./gradlew build` |

构建完成后，模组文件位于 `build/libs/xiaohansense-26.4.1.jar`。版本配置见 [gradle/libs.versions.toml](gradle/libs.versions.toml)。

## 文档与反馈

[界面与渲染](docs/ui-render-engine.md) · [模块切换通知](docs/module-notifications.md) · [Night Mode](docs/night-mode.md)

遇到问题时，请在本仓库的 **Issues** 中提供游戏和模组版本、复现步骤及相关日志。画面问题请附截图，并注明使用 Vulkan 还是 OpenGL、是否开启光影包。发布前请隐去日志中的个人信息。

## 许可与致谢

项目采用 [GNU GPL v3.0](LICENSE)。感谢原项目贡献者、[Fabric](https://fabricmc.net/) 和 [Baritone](https://github.com/cabaletta/baritone) 社区。部分镜头和渲染算法改编自 NeoRaven，详见 [3rd Person+ 来源说明](src/main/resources/META-INF/licenses/NeoRaven-ThirdPersonPlus.md) 和 [Night Mode 来源说明](src/main/resources/META-INF/licenses/NeoRaven-NightMode.md)。
