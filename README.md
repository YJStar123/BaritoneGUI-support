# BaritoneGUI Support (Fabric)

为 [Baritone](https://github.com/cabaletta/baritone) 提供**现代化图形操作面板**与**下界鞘翅长途飞行甲板**的 Fabric 客户端模组。  
把 Baritone 的寻路 / 挖掘 / 跟随 / 建造 / 路点 / 设置等命令整合进带分类、参数输入、自动补全与收藏功能的动效界面；并内置鞘翅飞行预测、探索巡航、HUD 与飞行统计。

> Baritone 是**可选**运行时依赖：模组通过反射桥接 `baritone.api` 公共 API，未安装 Baritone 时界面仍可正常打开，只是动作与飞行不会执行。

---

## 功能

### 操作面板（默认按键 `B`）
- 侧边栏分类：收藏（置顶）/ 移动 / 寻路 / 控制 / 采集 / 建造 / 路点 / 工具信息 / Baritone 设置 / 鞘翅，窄栏自适应，选中高亮平滑滑动。
- 卡片式动作列表：悬停 / 按压动效、圆角玻璃质感、平滑滚动与滚动条；点击卡片右侧 ☆ 即可加入收藏，收藏分页实时同步。
- 设置面板动态生成：直接读取当前 Baritone 实例里的全部 `Setting`，开关控件为实时联动动画开关，状态与 Baritone 保持一致。
- 参数输入框支持自动补全（玩家、方块 ID、设置名、方向、路点标签、蓝图文件等），支持 `Tab / ↑ / ↓ / Enter` 与鼠标点选。
- 实时读取 Baritone 连接状态；`读取设置` 可手动刷新；点击动作后在顶部以 toast 提示执行结果。
- 收藏与配置持久化，动作执行后可自动关闭面板（可在模组设置中开启）。

### 自定义热键
- 在操作面板 →「快捷键」中增 / 删 / 改热键，支持修饰键与冲突检测（忽略自身与禁用项，修饰键不能作为主键）；默认按键 `B` 打开面板。
- 配置文件：`.minecraft/config/baritonegui/hotkeys.json`。

### 鞘翅飞行面板（默认按键 `F6`）
- **飞行**：输入目标 X / Z 与烟花消耗速度，一键开始或更新目标；实时显示预计用时、剩余距离、预计烟花、预计满耐久鞘翅损耗，以及本趟已用烟花 / 已飞距离。
- **暂停接管**：飞行中按暂停键（默认 `U`，面板提示会跟随按键设置显示当前键名）或点击「暂停接管」立即交还控制，再按一次恢复自动飞行。
- **探索**：随机探索（受最短 / 最长航段约束，优先选择未飞过方向）与方形螺旋扫图（四个起始方向、顺 / 逆时针），支持范围半径、候选点间距、目标数量上限、换点距离；两种探索模式在主世界、下界与末地等所有维度均可使用；已飞过的 32 × 32 格区域按世界与玩家保存，下次继续避开。
- **统计**：累计飞行距离、平均速度、完成航次、每万 / 每千格耗时与烟花、鞘翅预计寿命，以及本次飞行的实时数据。
- **设置**：烟花消耗速度、烟花 / 食物快捷栏槽位、背包自动补给，以及右侧的界面外观设置。
- **HUD**：可开关、九宫格锚点定位、X / Y 偏移、万格 / 千格单位，并带预览；游戏内以紧凑胶囊显示剩余时间、距离与探索进度，宽度随文字自适应但不会超出屏幕。
- 估算逻辑：模组在本地记录实际飞行距离、烟花消耗与鞘翅耐久损耗；完成一次 128 格以上的飞行后，用历史均值 × 剩余 XZ 直线距离预测消耗，数据不足时显示「飞行数据不足」；飞行中会逐步结合本趟实时速度修正预计用时。

### 界面外观
- 操作面板 →「设置」与鞘翅飞行面板 →「设置」中均可调整：界面大小、缩放比例（75%–140%）、透明度（35%–100%）、深色 / 浅色主题，并可一键恢复默认。
- 外观改动即时生效并随设置持久化；主面板、飞行面板、快捷键与设置界面共享同一套主题。

### 其他界面
- 快捷键管理、编辑、模组设置界面统一为同一套视觉与动效（对话框淡入滑动、圆角卡片、动画开关），并在高缩放 / 小窗口下自适应布局。
- 飞行 / 操作记录文件：`.minecraft/config/baritonegui_flight.properties`、`baritonegui_flight_stats.properties`、`config/baritonegui/survey_*.properties`。

---

## 支持的 Minecraft 版本

| 版本 | 源码树 | 构建方式 | JDK |
| --- | --- | --- | --- |
| 1.20.1 / 1.20.2 / 1.20.4 / 1.20.6 | `src` | 根项目（Yarn） | 25（字节码目标 21） |
| 1.21.1 / 1.21.3 / 1.21.4 / 1.21.5 / 1.21.8 | `src` | 根项目（Yarn） | 25（字节码目标 21） |
| 1.21.10 / 1.21.11 | `src-v2` | 根项目（Yarn） | 25（字节码目标 21） |
| **26.1 / 26.2 / 26.3** | `src-v3` | **`modern` 子项目**（Mojang 官方映射 / 无混淆、无需 remap） | **25** |

- `src`：旧输入 API（`mouseClicked(double, double, int)` / `keyPressed(int, int, int)` / `TextFieldWidget` 旧事件）。
- `src-v2`：新输入事件 API（`Click` / `KeyInput` 记录类、`KeyBinding.Category`、authlib 6/7 兼容的 `GameProfile` 反射）。
- `src-v3`：Minecraft 26.x 渲染与输入（`GuiGraphicsExtractor`、`MouseButtonEvent`、`KeyEvent`、`KeyMapping`、`EditBox`、`HudElementRegistry` 等）；26.1 / 26.2 / 26.3 间的屏幕与 HUD 访问差异由 `BaritoneGuiCompat` 反射适配。
- `src-common`：所有版本共享的纯 Java 逻辑（主题与缓动、绘制基元、飞行统计 / 预测、探索规划、Baritone 反射桥等）。

顺带说明：Minecraft 26.x 已不再发布 Yarn 映射，且游戏本身不再混淆，因此 26.x 使用 Loom 的 `net.fabricmc.fabric-loom` 无 remap 插件单独构建；这与根项目的传统 Yarn 构建互不冲突。

---

## 环境要求

- **JDK 25**（Gradle / Loom 1.20.2 的运行环境；旧版目标仍以 `--release 21` 编译为 Java 21 字节码，26.x 目标编译为 Java 25 字节码）。
- **Gradle 9.9.4**：仓库已内置 `gradlew` / `gradlew.bat`（Gradle Wrapper），无需单独安装 Gradle。
- **Baritone 26.x**：运行时安装对应版本的原版 Baritone（26.1 → 1.18.0，26.2 → 1.19.0，26.3 → 1.20.0，均为 Fabric 版）。Baritone 仅作为可选运行时依赖，通过反射调用，编译**不需要** `baritone-jars/` 目录。

---

## 构建

### 方式一：用 `gen_build.ps1`（推荐，Windows）

脚本会自动选择源码树与构建项目（1.20.x–1.21.11 走根项目并镜像源码，26.x 走 `modern` 子项目），完成后把产物复制到 `release/`。

```powershell
# 默认构建 1.21.1（需 JAVA_HOME 指向 JDK 25）
powershell -ExecutionPolicy Bypass -File gen_build.ps1

# 构建 1.21.11
powershell -ExecutionPolicy Bypass -File gen_build.ps1 -Target 1.21.11 -Jdk "C:\Program Files\Java\jdk-21"

# 构建 26.x（使用 JDK 25）
powershell -ExecutionPolicy Bypass -File gen_build.ps1 -Target 26.3 -Jdk "C:\Program Files\Java\jdk-25"
```

产物：`release/baritonegui-<目标版本>-<mod_version>.jar`，例如 `baritonegui-26.3-1.1.0.jar`。

### 方式二：直接用 Gradle Wrapper

```bash
# Linux / macOS（旧版 Yarn 目标）
ORG_GRADLE_PROJECT_target=1.21.11 ./gradlew clean build

# Linux / macOS（26.x 目标，需要 JAVA_HOME 指向 JDK 25）
ORG_GRADLE_PROJECT_target=26.3 ./gradlew -p modern clean build
```

```powershell
# Windows PowerShell
$env:ORG_GRADLE_PROJECT_target='1.21.11'; ./gradlew.bat clean build
$env:ORG_GRADLE_PROJECT_target='26.3';   ./gradlew.bat -p modern clean build
```

输出：
- 旧版：`build/libs/baritonegui-<目标版本>-<mod_version>.jar`
- 26.x：`modern/build/libs/baritonegui-<目标版本>-<mod_version>.jar`

> 注意：旧版构建时项目路径若包含中文，请使用 `gen_build.ps1`（默认把源码镜像到 `%TEMP%` 规避非 ASCII 路径问题）。

### 参数说明

| 参数 | 含义 |
| --- | --- |
| `-Ptarget` | 目标 MC 版本，如 `1.21.11`、`26.3`（必填） |
| `-PsrcTree` | `src` / `src-v2` / `src-v3`，不传则按版本自动推断 |
| `-PmirrorRoot` | 旧版源码镜像目录（ASCII），仅根项目生效 |
| `mod_version`（`gradle.properties`） | 模组版本唯一来源，同时用于产物名、`fabric.mod.json`、CI artifact 与 Release tag 校验 |

### 版本号与发布一致性

- **唯一版本来源**：根目录 `gradle.properties` 的 `mod_version`。
- Gradle 产物名、`fabric.mod.json` 的 `version`、GitHub Actions 上传的 artifact 名、Release tag 与 Release 附件名全部使用同一个版本号。
- 发布流程：修改 `mod_version`（例如 `1.1.0`）→ 提交推送 `main` → 打 tag `v1.1.0` 并推送。`release` job 会校验：
  1. tag 必须等于 `v<mod_version>`，否则失败；
  2. 14 个目标产物全部产出且文件名都以 `-<mod_version>.jar` 结尾，否则失败；
  3. 校验通过后才创建/更新 Release 并上传全部 jar。
- 普通 `main` 分支提交只运行构建与校验，不会创建 Release。

---

## 使用

1. 安装 [Fabric Loader](https://fabricmc.net/use/)、对应版本的 [Fabric API](https://modrinth.com/mod/fabric-api) 与 [Baritone API Fabric 版](https://github.com/cabaletta/baritone/releases)。
2. 把对应版本的 `baritonegui-<目标版本>-<版本>.jar` 放进 `.minecraft/mods/`。
3. 进游戏后：
   - 按 `B` 打开操作面板；
   - 按 `F6` 打开鞘翅飞行面板；
   - 飞到空中后按 `U` 暂停接管 / 恢复自动飞行（键位可在「控制 → 按键绑定 → BaritoneGUI」中修改）。

---

## 项目结构

```
├── build.gradle / settings.gradle / gradle.properties   # 旧版 Yarn 构建（1.20.x–1.21.11）
├── modern/                                              # 26.x 无 remap 构建（Loom 1.20.2 + JDK 25）
├── src/                  # 旧输入 API 源码树（1.20.x–1.21.8）
├── src-v2/               # 新输入事件 API 源码树（1.21.10–1.21.11）
├── src-v3/               # Minecraft 26.x 源码树（Mojang 映射）
├── src-common/           # 全版本共享：UI 主题/绘制基元、飞行与探索逻辑、反射桥
├── gen_build.ps1         # 一键构建脚本（自动选源码树 / 项目）
├── gradlew / gradlew.bat / gradle/wrapper/
├── .github/workflows/build.yml   # 14 目标矩阵构建 + 版本一致性校验 + Release
├── release/              # 预构建产物（本地生成，已被 .gitignore 忽略）
└── dev/                  # 开发期辅助脚本（非构建必需）
```

## 许可

[MIT](https://opensource.org/licenses/MIT)
