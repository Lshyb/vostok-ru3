# 项目进度与交接看板 (`STATUS.md`)

> 每次切换 Agent（Antigravity ↔ Codex）前，请先更新本文件并提交 Git。

---

## 1. 阶段总览

- [x] **Phase 0：工作区与架构脚手架初始化**（当前已完成）
- [x] **Phase 1：本机开发环境补齐**（JDK 17 + Android SDK/CLI + Python 管道依赖）
- [x] **Phase 2：第 1 课 MVP 闭环**（扫描页提取 → 词形填充 → TTS 音频 → SQLite 打包）
- [x] **Phase 3：Android 原生 App MVP**（FSRS 算法 + Room 双库 + 类百词斩卡片与变位速查 UI）
- [x] **Phase 4：全书第 1–12 课完整提取、总词表补漏、跨课串联、语法专题总汇、音频重切校对与全量 APK 打包**（全部完成）

---

## 2. 本机环境检查实况（2026-12-12）

| 组件 | 当前状态 | 说明 / 下一步 |
| :--- | :--- | :--- |
| **教材 PDF** | ✅ 就绪 | `C:\Users\Jinbao\Downloads\Documents\大学俄语东方（新版）学生用书3.pdf`（425.75 MB，298 页，600 DPI 纯扫描版，无文字层） |
| **Python 3.12** | ✅ 已安装 | `pipeline/.venv` 使用 Python 3.12.8，已安装 requirements.txt 和可选俄语重音词典 |
| **Git / Node.js / winget** | ✅ 已安装 | 可正常版本控制 |
| **JDK 17+ (`java`/`javac`)** | ✅ 已安装 | Microsoft OpenJDK `17.0.21.1`（`JAVA_HOME=C:\Program Files\Microsoft\jdk-17.0.21.103-hotspot\`） |
| **Android SDK / CLI / adb** | ✅ 已安装 | `android` CLI `1.1.17123800`；已装 `platforms/android-35`、`build-tools/35.0.0`、`platform-tools`（`adb 37.0.3`）、`cmdline-tools/latest`；已配置 `android/local.properties`（`sdk.dir=C:/Users/Jinbao/AppData/Local/Android/Sdk`），已生成 Gradle 8.9 Wrapper |
| **FFmpeg** | ❌ 未安装 | 可选（若需把 `edge-tts` 的 MP3 进一步压缩为低码率 MP3/Opus 时使用） |

---

## 3. 最近一次交接记录

### 2026-12-15 · Antigravity · `v2.2.1`：精准聚焦课后黄绿框造句、整句汉译俄与适中长度连词成句

- **完成方**：Antigravity (Pro)
- **完成内容**：
  1. **三类题型精确精筛与正文句子适中化**（[refine_exam_drills.py](../pipeline/scripts/refine_exam_drills.py)）：
     - **三、造句（`sentence_making`）**：仅保留 1–12 课教材“课后黄绿框”（`Определи́те значе́ние, управле́ние и сочета́емость... 并就各词的每个意义造句`）共 **139 题**（剔除无关语法注解及非黄绿框讲解）；
     - **四、连词成句（`sentence_builder`）**：保留 **47 道**课后原版逗号单词连词成句 + 每课精选 **6–8 句**长度适中（**6–13 词**，主课文与对话均衡搭配）的正文句连词成句（共 **131 题**，剔除 ~330 道改写/替换题）；
     - **五、汉译俄（`zh_to_ru`）**：严格仅保留教材明确标注“将句子(笔)译成俄语”的整句翻译题共 **215 题**（剔除括号补全与词组汉译俄）；
     - 全库考题由 `2,076` 题精简为 **1,499 题**（`phrase_translation=433`、`fill_blank=437`、`sentence_making=139`、`sentence_builder=131`、`ru_to_zh=144`、`zh_to_ru=215`），同步清理 `1,130` 份废弃考题音频并重新编译 [vostok_ru3.db](../android/app/src/main/assets/vostok_ru3.db)（`0` 音频缺失）。
  2. **UI 说明与验证（`v2.2.1` / `versionCode = 5`）**：
     - 更新 [VostokUiState.kt](../android/app/src/main/java/com/vostok/ru3/ui/VostokUiState.kt) 题型副标题说明、在 [build.gradle.kts](../android/app/build.gradle.kts) 升至 `versionCode = 5` / `versionName = "2.2.1"`，更新 [VocabularyReaderTest.kt](../android/app/src/test/java/com/vostok/ru3/core/db/VocabularyReaderTest.kt) 全库校验；
     - Python `unittest` **29 项全过**；Android `.\gradlew.bat testDebugUnitTest compileDebugAndroidTestKotlin assembleDebug` **29 项全过**（`0` 失败 `0` 跳过），`aapt2 dump badging` 确认 `versionCode='5'` / `versionName='2.2.1'`，输出 [app-debug.apk](../android/app/build/outputs/apk/debug/app-debug.apk)（**129.19 MB**，直接覆盖安装保留全部学习进度）。

### 2026-12-15 · Antigravity · `v2.2.0`：12 课官方 PPTX 积极短语全替换 + 《基俄》期末 5 大题型考题体系重构

- **完成方**：Antigravity (Pro)
- **完成内容**：
  1. **12 课精读课件 `Акти́вные слова́ и выраже́ния` 积极词汇短语全量替换**：
     - 新增 [extract_pptx_phrases.py](../pipeline/scripts/extract_pptx_phrases.py)，从 `C:\Users\Jinbao\Downloads\Compressed` 全部 12 份官方教学课件提取 **46 页** `Акти́вные слова́ и выраже́ния`，处理 7 处跨行折行、同形拉丁字母与重音校验，提取并写入 [active_phrases_all.json](../data/raw/active_phrases_all.json)（共 **433 条**官方积极短语，覆盖 U01–U12：`29/33/27/31/39/36/33/37/38/39/46/45`）；
     - 完全替换 `data/raw/unit_01..12.json` 中的旧 `phrases`（保留全部现有 `word_id` 与词性以确保 `user_progress.db` 学习进度无缝继承），并通过 `enrich_morphology.py` 与 `validate_unit.py` 校验（12 课 **1,742 词 / 433 条积极短语**零报错）。
     - 清除 2,240 条（data+assets 共 4,480 份）废弃旧短语音频，仅重新合成 433 条新积极短语与 40 条新增填空题共 **473 份 MP3**，复用 3,857 份已有缓存/官方原声切片。
  2. **按《基俄》期末蓝图重构 6 大考题分类（共 2,076 道题，全 12 课每课均 6 类题型齐备）**：
     - 扩展 [exam_drills.schema.json](../schema/exam_drills.schema.json)、[validate_exam_drills.py](../pipeline/scripts/validate_exam_drills.py)、[SCHEMA.md](SCHEMA.md)、[build_sqlite.py](../pipeline/scripts/build_sqlite.py) 与 [generate_audio.py](../pipeline/scripts/generate_audio.py)，新增 [rebuild_exam_drills.py](../pipeline/scripts/rebuild_exam_drills.py) 并从扫描页补提第 1 课（18 道）与第 3 课（22 道）括号填空原题：
       - **一、短语翻译（`phrase_translation`，汉→俄 · 10×2 共20分）**：433 题（100% 对应 PPTX 积极词汇，中文提示、俄语带重音答案 + 音频）；
       - **二、填空（`fill_blank`，括号适当形式/前置词 · 5×3 共15分）**：437 题（原题归类 + 第 1、3 课课本括号填空补全）；
       - **三、造句（`sentence_making`，词汇详解 5–6词 · 3×5 共15分）**：342 题（各课核心精讲词用法与示范句）；
       - **四、连词成句（`sentence_builder`，课本内容/正文部分 · 5×5 共25分）**：473 题（含每课 8 道精选课文/对话正文词根连词成句）；
       - **五、互译 · 俄译汉（`ru_to_zh`，课文精选 · 5×2.5 共12.5分）**：144 题（每课 12 句高考试概率主课文/对话句，直接复用官方录音）；
       - **五、互译 · 汉译俄（`zh_to_ru`，课后题目 · 5×2.5 共12.5分）**：247 题（保留全书课后汉译俄练习）。
  3. **Android UI 与词库升级（`v2.2.0` / `versionCode = 4`）**：
     - [UnitVocabScreen.kt](../android/app/src/main/java/com/vostok/ru3/ui/vocab/UnitVocabScreen.kt)、[VostokMainViewModel.kt](../android/app/src/main/java/com/vostok/ru3/core/VostokMainViewModel.kt) 与 [MorphologySheet.kt](../android/app/src/main/java/com/vostok/ru3/ui/components/MorphologySheet.kt)：“短语”筛选项升级为 **“积极短语”**（展示当前单元/全书全部 433 条 PPTX 积极短语，可搜词、播音、直达关联词形表）；
     - [GrammarQuizScreen.kt](../android/app/src/main/java/com/vostok/ru3/ui/quiz/GrammarQuizScreen.kt) 与 [VostokUiState.kt](../android/app/src/main/java/com/vostok/ru3/ui/VostokUiState.kt)：顶部精简为 **“基俄考题 / 词形测验 / 语法精要”** 3 栏，内置 6 大考题分类横滑药丸（标注题号与分值），针对“短语翻译”防提前剧透、“俄译汉”突出中文参考译文与考点、“正文/课文”来源标记专项优化。
  4. **全量验证结果**：
     - Python `unittest` **29 项全过**；SQLite 核查 `words=1742`、`phrases=433`、`exam_drills=2076`、`grammar_guides=24`、`word_relations=3216`，数据库引用 MP3 缺失 `0` 个；
     - Android `.\gradlew.bat testDebugUnitTest compileDebugAndroidTestKotlin assembleDebug` 通过（**29 项**单元测试 `0` 失败 `0` 跳过），`aapt2 dump badging` 确认 `com.vostok.ru3` `versionCode='4'` / `versionName='2.2.0'`，输出安装包 [app-debug.apk](../android/app/build/outputs/apk/debug/app-debug.apk)（**147.96 MB**，直接覆盖安装保留本地学习记录）。

### 2026-12-12 · Antigravity · `v2.1.0`：无限续学下一轮、同反形近词直达释义、升级数据继承与本地进度备份恢复

- **完成方**：Antigravity (Pro)
- **完成内容**：
  1. **同义词 / 近义词 / 反义词 / 形近词挖掘与可点击跳转**：
     - 升级 [link_units.py](../pipeline/scripts/link_units.py) 与 [build_sqlite.py](../pipeline/scripts/build_sqlite.py)（同步更新 [SCHEMA.md](SCHEMA.md) 注释）：扩充全 12 课词际关系至 **3,230 条**（含 `synonym=16`、`near_synonym=613`、`antonym=46`、`lookalike=486`、`aspect_pair=536`、`same_root=1505`、`topic_link=22`、`grammar_chain=6`），覆盖 **1,113 / 1,742** 个词条；
     - 在 [MorphologySheet.kt](../android/app/src/main/java/com/vostok/ru3/ui/components/MorphologySheet.kt) 新增 `LexicalRelationsSection`，同时嵌入 [StudyScreen.kt](../android/app/src/main/java/com/vostok/ru3/ui/study/StudyScreen.kt) 的揭晓释义区与 `WordDetailBottomSheet` 释义下方；在 [VostokMainViewModel.kt](../android/app/src/main/java/com/vostok/ru3/core/VostokMainViewModel.kt) 新增词卡详情历史栈（`detailHistory` + `← 返回上一词`），点击任意同反形近词可跳转查看其完整释义与变位并原路返回。
  2. **今日学习自主继续下一轮**（[UiMapping.kt](../android/app/src/main/java/com/vostok/ru3/core/UiMapping.kt)、[StudyScreen.kt](../android/app/src/main/java/com/vostok/ru3/ui/study/StudyScreen.kt)）：
     - 本轮完成后不再强制停在静态完成提示，改为展示 **“本轮学习已完成”** 面板（含今日已学数与当前范围已学总数），支持 **“继续下一轮新词（+20 词）”**（突破每日 30 词默认上限自主无限续学，学完后自动转入巩固模式）及 **“强化复习已学词汇”**（`reviewStudiedRoundDeck` 按 `重来 → 困难 → 最低稳定度` 优先拉取强化）。
  3. **覆盖升级继承 + 本地 JSON 导入/导出备份**（[ProgressBackup.kt](../android/app/src/main/java/com/vostok/ru3/core/db/ProgressBackup.kt)、[ProgressDatabase.kt](../android/app/src/main/java/com/vostok/ru3/core/db/ProgressDatabase.kt)、[ProgressScreen.kt](../android/app/src/main/java/com/vostok/ru3/ui/progress/ProgressScreen.kt)、[MainActivity.kt](../android/app/src/main/java/com/vostok/ru3/MainActivity.kt)）：
     - 保持 `applicationId = com.vostok.ru3` 与同签名密钥，升级版本号为 `versionCode = 3` / `versionName = "2.1.0"`（直接覆盖安装无缝保留 `user_progress.db`）；`VocabularyReader.open` 仅在 `noBackupFilesDir` 更新只读词库资产，绝不触碰用户进度库；
     - 在 **学习进度** 页新增 **“数据继承与备份”**（系统 SAF 文件选择器“导出学习进度” / “导入恢复进度”），采用无损冲突合并策略（保留更高复习次数/更新时间戳的词卡，去重合并日志与收藏）。
  4. **测试与 APK 验证**：Python 单元测试 **29 项全过**；新增 [ProgressBackupTest.kt](../android/app/src/test/java/com/vostok/ru3/core/db/ProgressBackupTest.kt) 并扩展 `StudySessionQueueTest`，Android `.\gradlew.bat testDebugUnitTest compileDebugAndroidTestKotlin assembleDebug` 通过（**29 项** Android Debug 单元测试全部通过，0 失败 0 跳过），输出 [app-debug.apk](../android/app/build/outputs/apk/debug/app-debug.apk)（**174.28 MB**，`Восток 东方3` `v2.1.0`）。

### 2026-12-12 · Antigravity · FSRS 记忆调度闭环：重来/困难同轮按频次复现 + 学习进度分水平词表浏览与专项复习

- **完成方**：Antigravity (Pro)
- **完成内容**：
  1. **“重来 / 困难”同轮按节奏再现与动态 FSRS 间隔提示**（[StudySessionQueue.kt](../android/app/src/main/java/com/vostok/ru3/core/review/StudySessionQueue.kt)、[UiMapping.kt](../android/app/src/main/java/com/vostok/ru3/core/UiMapping.kt)、[VostokMainViewModel.kt](../android/app/src/main/java/com/vostok/ru3/core/VostokMainViewModel.kt)）：
     - **重来（AGAIN）**：单轮内最多复现 **4 次**（仅剩最后 1 词时封顶 2 次）；首次点重来插入后续 **第 3 词后**，再次点重来间隔 **2 词**再现，并刷新打乱四个选项，卡片左上角显示 `重来巩固 · 第N次` 标签；
     - **困难（HARD）**：单轮内最多复现 **2 次**（仅剩最后 1 词时封顶 1 次）；首次点困难间隔 **7 词**、第二次间隔 **5 词**再现，标记 `困难复习`；
     - **良好 / 简单**：立刻毕业移出本轮后续复现；同时 `studyDeck` 启动时支持 20 分钟短时学习回望窗口（`LEARNING_LOOKAHEAD_MS`），把未巩固完成的 `LEARNING/RELEARNING` 词以 **每 3 个新词穿插 1 个旧词** 的节奏自然穿插进今日学习；
     - **按钮动态间隔提示**（[StudyScreen.kt](../android/app/src/main/java/com/vostok/ru3/ui/study/StudyScreen.kt)）：评分按钮实时通过 `computeRatingHints` 展示下次再现词距/天数（如 `3词后再现`、`7词后再现`、`10分钟后`、`1天后`、`8天后`）。
  2. **学习进度分掌握水平查看与一键复习**（[ProgressScreen.kt](../android/app/src/main/java/com/vostok/ru3/ui/progress/ProgressScreen.kt)、[MainActivity.kt](../android/app/src/main/java/com/vostok/ru3/MainActivity.kt)）：
     - `progressSnapshot` 按最新评分与 FSRS 稳定度将所有学过词条划入 **重来 / 困难 / 良好 / 熟练**（`WordMasteryLevel`）四档清单并按紧迫度排序；
     - 在 **学习进度** 页新增“各掌握水平词表”4 栏切换列表（显示单元、词性、下次复习时间与已学次数，点击可弹出词形详情或听发音），支持一键点击 **“到今日学习复习「…」”** 直接跳转到今日学习开展专项巩固。
  3. **测试与 APK 验证**：新增 [StudySessionQueueTest.kt](../android/app/src/test/java/com/vostok/ru3/core/review/StudySessionQueueTest.kt) 4 项单测；`.\gradlew.bat testDebugUnitTest compileDebugAndroidTestKotlin assembleDebug` 通过（`BUILD SUCCESSFUL in 7s`，**27 项** Android Debug 单元测试全部通过，0 失败 0 跳过），输出 [app-debug.apk](../android/app/build/outputs/apk/debug/app-debug.apk)（**174.42 MB**）。

### 2026-12-12 · Antigravity · 高刷新率适配（一加 13T 120Hz / 小米 7S Pro 144Hz）、冷启动及全界面动效与平板布局

- **完成方**：Antigravity (Pro)
- **完成内容**：
  1. **高刷新率引擎与异形屏全屏适配**（[RefreshRateHelper.kt](../android/app/src/main/java/com/vostok/ru3/core/display/RefreshRateHelper.kt)）：
     - 自动读取设备 `Display.supportedModes`，在**不降原生分辨率**前提下优先锁定最高刷新率（覆盖 **一加 13T 120Hz LTPO** 与 **小米平板 7S Pro 144Hz**），同时设置 `preferredDisplayModeId` 与 `preferredRefreshRate`，并注册 `DisplayListener` 与异形屏刘海/挖孔全贴合模式（`LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS` / `SHORT_EDGES`）；
     - 新增 [RefreshRateHelperTest.kt](../android/app/src/test/java/com/vostok/ru3/core/display/RefreshRateHelperTest.kt) 校验 120Hz / 144Hz 与防降分辨率回退逻辑。
  2. **冷启动动效、Android 12+ 原生开屏过渡与高刷 GPU 动效系统**（[EditorialMotion.kt](../android/app/src/main/java/com/vostok/ru3/ui/components/EditorialMotion.kt)）：
     - 配置 [values/themes.xml](../android/app/src/main/res/values/themes.xml) 与 [values-v31/themes.xml](../android/app/src/main/res/values-v31/themes.xml)（氧化铁红 `#8C2F27` 系统启动底色与 `ic_launcher_foreground` 启动图标，消除冷启动白屏闪烁），并在 [AndroidManifest.xml](../android/app/src/main/AndroidManifest.xml) 开启 `hardwareAccelerated` 与 `resizeableActivity`；
     - 在 [MainActivity.kt](../android/app/src/main/java/com/vostok/ru3/MainActivity.kt) 首帧同步挂载 `VostokLaunchOverlay`（氧化铁红衬底 + 衬线 **Восток** + 暖金 **`✦`** 旋转缩放入场与细线拉开，后台并行加载 SQLite 后丝滑淡出进入书纸主页）；
     - 为 120Hz/144Hz 定制 `EditorialMotion` 弹簧与指数减速曲线（`graphicsLayer` 纯 GPU 变换）：实现方向性主导航 `AnimatedContent` 切换、卡片切换与揭晓过渡、`AnswerRow` 色彩平滑渐变、平头进度条弹簧追踪、FSRS 评分微缩放触控反馈（`editorialPressScale`），以及考题/语法/词形折叠块弹簧展开与箭头旋转动效。
  3. **手机 / 平板双形态自适应排版**（一加 13T 手机端 + 小米 7S Pro 平板端）：
     - `maxWidth >= 600dp` 自动切换为左侧 `EditorialNavigationRail`（含星标与动态垂直指示条）+ 全屏内容区；
     - [UnitVocabScreen.kt](../android/app/src/main/java/com/vostok/ru3/ui/vocab/UnitVocabScreen.kt)、[GrammarQuizScreen.kt](../android/app/src/main/java/com/vostok/ru3/ui/quiz/GrammarQuizScreen.kt)、[ProgressScreen.kt](../android/app/src/main/java/com/vostok/ru3/ui/progress/ProgressScreen.kt)（平板端 4 列横排 KPI + 页尾实时显示 `Восток 东方3 · v2.0.0 · XXHz`）与 [MorphologySheet.kt](../android/app/src/main/java/com/vostok/ru3/ui/components/MorphologySheet.kt)（`sheetMaxWidth = 680.dp`）全面适配大屏版心阅读宽度。
  4. **构建与验证**：`.\gradlew.bat testDebugUnitTest compileDebugAndroidTestKotlin assembleDebug` 编译通过（`BUILD SUCCESSFUL in 8s`），**23 项** Android Debug 单元测试全部通过（0 失败 0 跳过），输出 [app-debug.apk](../android/app/build/outputs/apk/debug/app-debug.apk)（**174.42 MB**，`Восток 东方3` `v2.0.0`）。

### 2026-12-12 · Antigravity · 语法精要零符号排版、简约书卷徽章图标与 `Восток 东方3` v2.0.0 发布

- **完成方**：Antigravity (Pro)
- **完成内容**：
  1. **语法精要 Markdown 去符号渲染**（[EditorialMarkdown.kt](../android/app/src/main/java/com/vostok/ru3/ui/components/EditorialMarkdown.kt)）：
     - 新增纯 Kotlin Markdown 块级/行内解析渲染组件（`parseEditorialMarkdown` + `buildEditorialAnnotatedString`），彻底消除全 12 课 24 个语法专题中的原始 `###`、`**`、`*`、`` ` ``、`<br>`、`---`、`| :--- |`、`> ` 等源码符号；
     - 在 [GrammarQuizScreen.kt](../android/app/src/main/java/com/vostok/ru3/ui/quiz/GrammarQuizScreen.kt) 的“语法精要”中用细线排版表格、左侧 3dp 铁锈红引文框、Serif 俄语重音高亮与衬线数字规则列表呈现全部讲解与例句注释；
     - 新增 [EditorialMarkdownTest.kt](../android/app/src/test/java/com/vostok/ru3/ui/components/EditorialMarkdownTest.kt) 对全 24 份 `grammar_unit_*.json` 逐条校验零残留 Markdown 符号。
  2. **简约大气应用图标、新应用名称与 `v2.0.0` 版本信息**：
     - 依据“Восток ✦”书卷美学设计自适应图标（`ic_launcher_background.xml` 深氧化铁红 `#8C2F27` 径向质感底、`ic_launcher_foreground.xml` 象牙白 `#FAF6EE` 经典 Georgia 衬线 **`В`** + 暖金 `#EBD4AC` 四芒星 **`✦`**、`ic_launcher_monochrome.xml` 单色主题图标及全套 `mipmap-mdpi..xxxhdpi` 常规/圆形图标）；
     - 在 [strings.xml](../android/app/src/main/res/values/strings.xml) 更新应用名为 **`Восток 东方3`**，在 [build.gradle.kts](../android/app/build.gradle.kts) 升级至 `versionCode = 2` / `versionName = "2.0.0"` 并开启 `buildConfig`，在 [ProgressScreen.kt](../android/app/src/main/java/com/vostok/ru3/ui/progress/ProgressScreen.kt) 页尾展示 `Восток 东方3 · v2.0.0`。
  3. **构建与 `aapt2` 验证**：`.\gradlew.bat testDebugUnitTest compileDebugAndroidTestKotlin assembleDebug` 通过（**20 项** Android Debug 单元测试全部通过，0 失败 0 跳过），`aapt2 dump badging` 确认包信息为 `Восток 东方3` / `versionCode='2'` / `versionName='2.0.0'`，输出安装包 [app-debug.apk](../android/app/build/outputs/apk/debug/app-debug.apk)（**173.98 MB**）。

### 2026-12-12 · Antigravity · 接手并完成 Codex “Восток ✦” 俄语书卷风（Editorial）全量 UI 重构 + 核心合入

- **完成方**：Antigravity (Pro)（合并 Codex `feat/pipeline-core` 并接手 Codex 工作树未提交的 Editorial UI 方案完成全页面重设计）
- **完成内容**：
  1. **合入 Codex `feat/pipeline-core` 核心修复**：
     - 整合 `OfflineAudioPlayer.kt`（放行 `audio/drills/*.mp3` 本地播放）、`QuizEngine.kt` / `CourseQuizTest.kt` / `QuizEngineTest.kt`（防歧义测验与错位重音过滤）、`course_forms.py` / `enrich_morphology.py` / `test_morphology.py` 与全 12 课 699 处形态/重音修订；
     - 重新运行 `build_sqlite.py` 编译全 12 课数据库 `vostok_ru3.db`（`4.44 MB`），Python **29 项**测试全过，6,097 个唯一音频路径零缺失。
  2. **移植并补全“Восток ✦” Editorial 新 UI 视觉体系**：
     - 采用 Codex 确立的纸墨审美方案：`#F9F6F0` 米白书纸底、`#23211F` 深墨正文、`#93382F` 铁锈红重音与主色、`#33604D` 鼠尾草绿正确反馈、`Serif` 俄语/标题排版、2–4dp 微圆角与细线分隔（无冗余阴影与卡片包裹）；
     - 移植 Codex 已完成的 [Theme.kt](../android/app/src/main/java/com/vostok/ru3/ui/theme/Theme.kt)、[StudyScreen.kt](../android/app/src/main/java/com/vostok/ru3/ui/study/StudyScreen.kt)（矢量精准绘制重音撇号 `Headword`、`EditorialNavigation`、`AnswerRow`、`UnitPicker`）与 [StudyUiTest.kt](../android/app/src/androidTest/java/com/vostok/ru3/StudyUiTest.kt)；
     - 扩展 [Editorial.kt](../android/app/src/main/java/com/vostok/ru3/ui/components/Editorial.kt)（`SectionTabs` 单行 5–6 标签适配、`EditorialPill`、`EditorialSectionHeader`、`EditorialProgressBar`）；
     - 完成 [MainActivity.kt](../android/app/src/main/java/com/vostok/ru3/MainActivity.kt) 与全部其余页面的 Editorial 化彻底改造：
       - [UnitVocabScreen.kt](../android/app/src/main/java/com/vostok/ru3/ui/vocab/UnitVocabScreen.kt)：支持清空搜索、全书串联/分课计数、收藏标记与细线词条清单；
       - [GrammarQuizScreen.kt](../android/app/src/main/java/com/vostok/ru3/ui/quiz/GrammarQuizScreen.kt)：以单行 5 栏 `SectionTabs`（单词精讲 / 连词成句 / 汉译俄 / 词形测验 / **语法精要**）替换多重筹码框，采用左线提示框（`LeftRuledBlock`）与 `EditorialPill` 查词/跨课跳转；
       - [ProgressScreen.kt](../android/app/src/main/java/com/vostok/ru3/ui/progress/ProgressScreen.kt)：无边框书卷 KPI 指标、各单元平头进度条与生词本清单；
       - [MorphologySheet.kt](../android/app/src/main/java/com/vostok/ru3/ui/components/MorphologySheet.kt)：将全部筹码和嵌套卡片替换为平铺细线变格/变位表格与 `SectionTabs` 形容词性数切换。
  3. **构建与验证**：`.\gradlew.bat testDebugUnitTest compileDebugAndroidTestKotlin assembleDebug` 编译通过（`BUILD SUCCESSFUL in 17s`），**18 项** Android Debug 单元测试全部通过（含 `CourseQuizTest` 全 12 课 4 类题型校验、`0` 失败、`0` 跳过），Instrumentation UI 测试 `StudyUiTest` 编译通过；输出安装包 [app-debug.apk](../android/app/build/outputs/apk/debug/app-debug.apk)（**174.13 MB**，含 `assets/vostok_ru3.db` 与全部 **6,097 个 MP3**）。

### 2026-12-12 · Antigravity · 1–12 课全书贯通、录音偏移修复与黄颖语法总汇最终打包

- **完成方**：Antigravity (Pro)
- **完成内容**：
  1. **修复官方单词录音错位偏移 Bug**：
     - 定位 `pipeline/scripts/slice_official_audio.py` 旧逻辑对 `"Новые слова!"` 标题提示段自匹配导致全书第 1–8 课所有单词录音顺延错位 1 位的根因；
     - 引入 `is_header_announcement()` 标题段过滤、连续词合并切分与 `pymorphy3` 原形归一化匹配，并在 `test_pipeline.py` 增加回归测试；
     - 清除旧 783 个偏移切片并全量重切 1–12 课官方录音：**1,027 个官方单词切片 + 355 条官方课文/对话切片**，全库核查 **0 条**标题提示词错位（见 [audio_audit.md](../data/processed/audio_audit.md)）；其余词汇、短语及考题训练经 `generate_audio.py` 补齐至 **6,097 份**非空 MP3 并 100% 同步至 Android `assets/audio/`。
  2. **第 9–12 课扩展与《СЛОВАРЬ》总生词表全量核对补全**：
     - 提取第 9–12 课词汇、短语、对话/课文例句及单词精讲/连词成句/汉译俄考题，再按全书总生词表（PDF pp. 281–297，共 1,034 条）逐条核对并补录第 4 课漏词专有名词 12 条；
     - 全书总计 **12 课、1,742 词、2,240 条短语、752 条例句（3,028 条词句关联）、1,363 道考题训练**，通过 `validate_unit.py` 与 `validate_exam_drills.py` 零报错校验。
  3. **12 课全书知识网串联与语法专题总汇**：
     - 通过 `link_units.py` 生成 **2,069 条跨课词汇关联**（体配对、同根词、语法链、主题串）与 **890 条跨课例句复现**；
     - 结合《大学俄语东方（新版）3》与黄颖《新编俄语语法》全部对应章节生成全 12 课 **24 个核心语法专题**（`data/raw/grammar_unit_01..12.json`），入库 SQLite `grammar_guides` 表并导出离线复习手册 [GRAMMAR_SUMMARY_U01_U12.md](GRAMMAR_SUMMARY_U01_U12.md)。
  4. **Android 端扩展与最终 APK 构建验证**：
     - 升级 `VocabModels.kt`、`VocabularyReader.kt`、`VostokMainViewModel.kt`、`GrammarQuizScreen.kt`、`MainActivity.kt` 与 `VocabularyReaderTest.kt`，“考题语法”新增第 5 个模式标签 **“语法精要”**（支持查看教材页码、黄颖参考章节、核心规则、重音例句及跨课跳转按钮）；
     - 编译打包 `vostok_ru3.db`（`4.45 MB`，`PRAGMA integrity_check = ok`，外键检查为空，6,097 个唯一音频路径零缺失）；
     - Python 管道测试 **20 项全过**；`.\gradlew.bat testDebugUnitTest assembleDebug` 编译通过（`BUILD SUCCESSFUL in 14s`）；输出最终安装包 [app-debug.apk](../android/app/build/outputs/apk/debug/app-debug.apk)（**174.05 MB**，内含 `assets/vostok_ru3.db` 及全部 **6,097 个 MP3**）。

### 2026-12-12 · Codex · 全书词形与出题质量检查（feat/pipeline-core，基于 e61d0e5）

- 同一批 1,742 词对比本轮前后的生成器，223 词涉及 699 处调整。包括补重音或替换缺重音变体 146 处、纠正重音 155 处、专名大小写 91 处、副动词选形 8 处、依课文义停用 299 个不宜教学的自动候选。保留原始注记、词条 ID 和待核标志。没有改 UI、MainActivity、原始教材或主工作树。
- 重音依据包括教材、pymorphy3、[俄语维基词典](https://ru.wiktionary.org/)逐词范式和[重音词典附录](https://rus-yaz.niv.ru/doc/dictionary-of-accents/articles/2/prilozhenie-ii.htm)。用 [OpenRussian 导出表](https://github.com/Badestrand/russian-dictionary)做抽查，词典分歧不自动覆盖教材。仍有 83 词的 87 个词形缺重音（60 个最高级、23 个比较级、4 个形动词短尾），这些词形不参与出题。另有 25 词的 78 个标重音格位与对照表读法不同，可能含变体和同形异义，仍需按教材逐项复核。
- 题库过滤不变格名词、错误或缺失的重音，选项按忽略重音后的拼写去重。全书实际数据库逐课检查四类测验的可出题性和选项。12 课共 2,240 短语、752 例句、1,363 道专项练习、24 个语法专题和 2,069 条词汇关联。79 题尚无关联词条，未自动强配。
- 验证使用项目 venv 和离线重音表。以下 `$work` 是本轮临时输出目录，`$dict` 为包含 ru-stress-dict.gz 与 ru-class-a.tsv 的目录。Python 29 项通过，SQLite 完整性、外键和中俄 FTS5 查询通过。临时将 qc12.db 放到独立工作树的 assets/vostok_ru3.db，Android Debug / Release 各 18 项通过、无跳过，测后恢复原资产。

```powershell
python -m unittest discover -s pipeline/scripts/tests -q
python pipeline/scripts/enrich_morphology.py --stress-dir "$dict" --output-dir "$work\qc12"
python pipeline/scripts/validate_unit.py --input-dir "$work\qc12"
python pipeline/scripts/validate_exam_drills.py
python pipeline/scripts/validate_grammar_guides.py
python pipeline/scripts/link_units.py --processed-dir "$work\qc12" --output "$work\qc-links.json"
python pipeline/scripts/build_sqlite.py --input-dir "$work\qc12" --links-file "$work\qc-links.json" --output "$work\qc12.db"
# android/
.\gradlew.bat :app:testDebugUnitTest --rerun :app:testReleaseUnitTest --rerun --offline
```

- **交接** 主线完成当前写入后，先整合本分支的播放器修复、词形规则和测验测试。若主线数据已有新版本，保留最新 raw，在主线重新运行 enrich_morphology、validate_unit、link_units、build_sqlite 生成派生文件。核对音频同步、重打 APK，真机检查三类练习音频。

### 2026-12-12 · Codex · 第 1–8 课词形补全与重音消歧（feat/pipeline-core）

- 形容词兼形动词限定同一时态与语态，数词复合词仅继承长尾，区分可变格缩写和不变格缩写。4 个形容词和 вуз 增加 116 个格位或短尾值。按词条和语法位置区分 узкий、селить 的 8 处重音。未改原始数据和词条 ID，仍保留待核标记。
- 在仓库根目录用项目 venv 执行 `python -m unittest discover -s pipeline/scripts/tests -q`（24 项通过）、`python pipeline/scripts/enrich_morphology.py --stress-dir <venv> --output-dir <临时目录>`（逐条比对，仅 7 词变化）、`python pipeline/scripts/validate_unit.py` 和 `python pipeline/scripts/build_sqlite.py --output <临时库>`（8 课 1,142 词，879 题，外键、完整性及 FTS5 通过）。在 android/ 使用临时库执行 `.\gradlew.bat :app:testDebugUnitTest --rerun :app:testReleaseUnitTest --rerun --offline`，各 15 项通过。
- 当前 APK 的 3,973 个 MP3 均有对应引用，ZIP 校验通过。第 1–8 课仍有 118 词的 178 个词形缺重音，20 词有空格位（含只用复数等正常情况）。合入后重新运行全量管道，再做真机验收。第 9–12 课仅在临时目录试跑，未提交草稿或覆盖主工作树。

### 2026-12-12 · Codex · 练习音频回归（feat/pipeline-core，基于 e02368e）

- 修复播放器拒绝 `audio/drills/*.mp3` 的问题。仍只允许四类本地 MP3 路径，新增数据库映射、合法路径和非法输入测试。
- 使用已构建 debug APK 内的 8 课词库临时替换独立工作树测试资产，在 android/ 执行 `.\gradlew.bat testDebugUnitTest test --offline`，Debug / Release 各 15 项通过，测试后还原资产。879 条练习路径均通过，未在设备上试听。
- 待主线当前任务完成后合入、重打 APK，在三种专项练习各试听一条。现有 APK 未包含此修复。

### 2026-12-12 · Antigravity · 第 1–8 课全量扩展 + 考题中心 + 官方原版录音 APK 打包

- **完成方**：Antigravity (Pro)（接管 Codex 额度耗尽后的全部工作）
- **完成内容**：
  1. **第 1–8 课全量结构化提取与形态补全**：完成第 1–8 课 **1,142 词**、**1,432 条短语**、**520 条例句** 及 **879 道考试重点题型**（单词精讲 + 连词成句 + 汉译俄），全部通过 `validate_unit.py` 与 `validate_exam_drills.py` 校验。
  2. **1–8 课跨课知识网串联**：通过 `link_units.py` 生成 **1,110 条跨课词汇关联**（体配对、同根词、语法链、主题串）与 **442 条跨课例句复现**（`word_examples` 总计 1,838 条）。
  3. **官方原版录音切分 + 修复 TTS 发音**：
     - 修复 `generate_audio.py` 传入 `U+0301` 导致 `edge-tts` 断词发音错误的 Bug，并增加 `.official.json` 保护标记；
     - 使用 `slice_official_audio.py`（`faster-whisper small` + `lameenc`）从官方完整 WAV 录音切出 **1,016 条原版真人录音**（783 个单词 + 233 条对话/主课文原句，见 [audio_audit.md](../data/processed/audio_audit.md)），其余搭配、练习与考题由修复后的 `edge-tts` 补齐，总计 **3,973 个离线 MP3** 同步至 `assets/audio/`。
  4. **Android 端跨课串联与考题中心升级**：支持 `全书串联 (1–8课)` 模式（`unit = 0`）、详情页跨课关联词跳转、“考题语法”标签页集成 **单词精讲 / 连词成句 / 汉译俄 / 词形测验**。
  5. **构建与校验**：`.\gradlew.bat testDebugUnitTest assembleDebug` 编译通过，**14 项 Debug 单元测试全部通过**（0 失败 0 跳过）；打包输出 [app-debug.apk](../android/app/build/outputs/apk/debug/app-debug.apk)（**121.28 MB**），内含完整 `vostok_ru3.db` 与全部 **3,973 个 MP3**。
- **暂缓说明**：第 9–12 课已按用户要求暂缓提取，待后续恢复时再接续 Wave 3 与总生词表全面核对。

### 2026-12-12 · Antigravity · UI 联调与第 1 课 Debug APK 打包

- **完成方**：Antigravity (Pro)
- **完成内容**：
  1. 完成 `ui/` 全部 Jetpack Compose 界面（重音高亮 `StressedRussianText`、名词/形容词/副词/动词完整词形与接格/形动/副动词速查弹窗 `MorphologySheet`、今日学习/单元词库/语法测验/学习进度 4 个页面）。
  2. 按 Codex 联调建议完成 3 处收口：`MainActivity.kt` 全面绑定 `VostokMainViewModel` 四个 `StateFlow` 与 `vm.callbacks`（含 `errorMessage` Snackbar 提示）；`UnitVocabScreen.kt` 透传 `core/` FTS5 与 `е/ё` 检索结果；`VostokUiState.kt` 去除静态天数字面量；`StudyScreen.kt` 替换为 `Icons.AutoMirrored.Filled.MenuBook`。
  3. 验证构建（在 `android/` 设置 `$env:JAVA_HOME = 'C:\Program Files\Microsoft\jdk-17.0.21.103-hotspot'`）：`.\gradlew.bat testDebugUnitTest assembleDebug` 编译通过（43 tasks, `BUILD SUCCESSFUL`），14 项 Debug 单元测试 0 失败 0 跳过。
  4. 生成安装包 `android/app/build/outputs/apk/debug/app-debug.apk`（`31.64 MB`），ZIP 内核校验确认已完整打包 `assets/vostok_ru3.db` 与全部 **293 个 MP3 音频**。
- **状态备注**：APK 已编译通过，待真机/模拟器安装验收（当前 `adb devices` 无已连接设备）。

### 2026-12-12 · Codex · Android 核心与 UI 交接

**接入入口**为 `com.vostok.ru3.core.VostokMainViewModel`。在 Activity 或 Compose 作用域创建同一个实例。四个只读 StateFlow 分别为 `studyUiState`、`vocabUiState`、`grammarQuizUiState`、`progressUiState`。可直接传 `vm.callbacks`，也可调用全部 13 个同名方法。错误信息通过 `errorMessage` 与 `clearError()` 处理。

```kotlin
val vm: VostokMainViewModel = viewModel()
val study by vm.studyUiState.collectAsState()
val vocab by vm.vocabUiState.collectAsState()
val grammar by vm.grammarQuizUiState.collectAsState()
val progress by vm.progressUiState.collectAsState()
val callbacks = vm.callbacks
```

- 词库使用 AndroidX Bundled SQLite 只读打开独立副本。支持 FTS5、中文子串、去重音、е/ё 检索，批量加载短语和例句。Room 2.7.2 将卡片、日志和收藏保存在 `user_progress.db`，评分与日志在同一事务内写入。Media3 只接受规范的本地音频路径，随 ViewModel 释放。
- 使用 [FSRS-6 默认参数与记忆公式](https://github.com/open-spaced-repetition/py-fsrs/blob/main/fsrs/scheduler.py)，默认目标保持率 90%，不加随机浮动。初次 Again / Hard / Good 分别在 1 / 6 / 10 分钟后复习，Easy 直接进入复习。逾期优先，默认每日目标 30 个不同词。掌握统计为复习态且稳定性至少 21 天。语法选择正确按 Good 记录，错误按 Again 记录。缺重音的多音节候选不出题，自动词形在解析里标为待核。
- 修复原 Kotlin Android 插件 ID，生成带 SHA-256 校验的 [Gradle 8.9 Wrapper](https://docs.gradle.org/current/userguide/gradle_wrapper.html)。在原工作区 `android/`，设置 `$env:JAVA_HOME = 'C:\Program Files\Microsoft\jdk-17.0.21.103-hotspot'`，运行 `./gradlew testDebugUnitTest`、`./gradlew test`，最后复跑 `./gradlew testDebugUnitTest test` 均成功。Debug 和 Release 各 14 项，0 失败、0 跳过，含 FSRS 5 项、出题 4 项、SQLite 2 项、界面状态映射 3 项。实际词库的 103 词均可出听音题，四类语法题均有四个不同选项。核对 Room KSP 生成的三表列、默认值与索引。未作设备播放、持久化重启或 APK 验收。编译提示 SDK XML 版本及现有 UI 的 MenuBook 弃用警告。
- 原工作区的 `VostokUiState.kt` 与其他 UI 文件由 Antigravity 维护，本次使用其现有接口编译，未修改或代为提交。独立检出也需要这份接口文件。请 Antigravity 提交原稿和界面，替换 MainActivity 示例数据，绑定上述状态和回调，避免 UI 再做一遍字面检索或使用静态间隔提示，然后在真机验证离线音频、复习、收藏与升级保留进度。

### 2026-12-12 · Codex · 第 1 课正式数据

在原工作区根目录运行，`$py = 'pipeline/.venv/Scripts/python.exe'`，`$report` 为复核清单的保存路径。

```powershell
& $py pipeline/scripts/enrich_morphology.py --unit 1
& $py pipeline/scripts/validate_unit.py --unit 1 --report $report
& $py pipeline/scripts/generate_audio.py --unit 1 --jobs 5
& $py pipeline/scripts/build_sqlite.py
& $py -m unittest discover -s pipeline/scripts/tests -v
```

- 103 词、133 短语、57 例句通过 JSON Schema、ID、重音格式检查。保留原始 ID、接格、体配对。原稿由 Antigravity 维护，未在本次提交中改动。
- [逐词复核清单](../data/processed/unit_01_review.md) 列出 103 个 `morphology_verified=false` 的词。98 个有词形表，5 个按契约无需填表。运行 `& $py pipeline/scripts/validate_unit.py --unit 1 --strict-stress` 会报告 20 个形容词的 24 处未标重音候选项，需先核对是否适用于教材义项。原稿未标性别的 8 句对话使用默认女声，明确为男声的 23 句旁白和练习使用 Dmitry。
- 服务偶发中断，使用 `--jobs 3`、`--jobs 4`、`--jobs 2` 和 `--jobs 1` 断点续跑。293 个不同路径均已同步，270 份 Svetlana、23 份 Dmitry。逐对字节比较一致，37,769 个 MPEG 帧完整，约 906.5 秒，未逐条听审。18 项离线测试通过。
- 只读打开生成库，`PRAGMA integrity_check` 返回 ok，`PRAGMA foreign_key_check` 返回空。按 units / words / phrases / examples / word_examples / fts_words 顺序，`SELECT COUNT(*)` 分别为 1 / 103 / 133 / 57 / 149 / 103。逐词比对 JSON 一致。FTS5 的 `внешность`、`внеш*`、`外表` 均命中 `u01_vneshnost_noun`。
- 音频和数据库只在本机，Git 不跟踪。新检出可直接从 processed 运行上面的音频和建库命令。

### 2026-12-12 · Codex · Python 管道

- 在仓库根目录执行 `py -3.12 -m venv pipeline/.venv`，设置 `$py = 'pipeline/.venv/Scripts/python.exe'`。执行 `& $py -m pip install -r pipeline/requirements.txt` 和 `& $py -m pip check`，安装成功，无依赖冲突。
- `& $py -m unittest discover -s pipeline/scripts/tests -v` 通过 17 项，覆盖词形、重音、接格与体配对、跨词条例句去重、音频缓存和失败保护、DDL 一致性与 FTS5。
- 以临时目录 `$tmp` 隔离样本，依次运行以下命令。四词样本通过严格重音检查，两个指定声线合成 7 份 MP3，同步副本 SHA-256 一致，重复执行命中 7 份缓存。样本库包含 4 词、1 短语、2 例句和 3 条词句关联。

```powershell
& $py pipeline/scripts/enrich_morphology.py pipeline/scripts/tests/fixtures/unit_01.json --output-dir "$tmp/processed"
& $py pipeline/scripts/validate_unit.py --input-dir "$tmp/processed" --strict-stress
& $py pipeline/scripts/generate_audio.py --input-dir "$tmp/processed" --audio-dir "$tmp/audio" --assets-dir "$tmp/assets" --jobs 2
& $py pipeline/scripts/build_sqlite.py --input-dir "$tmp/processed" --output "$tmp/assets/vostok_ru3.db"
```

- 重建环境时将 [Wiktionary 重音表](https://github.com/eugenysilin/russian-ukrainian-stress-data/tree/main/data) 的 `ru-stress-dict.gz` 和 `ru-class-a.tsv` 放在 `pipeline/.venv/`，或用 `--stress-dir` 指定目录。来源为 Wiktionary contributors 与 eugenysilin，许可 [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)。由位置表转换得到的重音标注沿用该许可。缺表时保留词形待核，不猜重音。
- 形容词阳性及复数第四格默认用非动物形式。教材已有词形和接格优先。复数词头保留教材的 `pl`，有单数的同时列出单数。副词最高级采用 [Gramota 规则](https://gramota.ru/biblioteka/spravochniki/russkij-yazyk-kratkij-teoreticheskij-kurs-dlya-shkolnikov/stepeni-sravneniya-prilagatelnykh)，无词典依据的简单式留空。
- 下一步请 Antigravity 核对复核清单中的教材义项、缺重音词形及 8 条未标性别对话。

### 早期脚手架

- **完成方**：Antigravity (Pro)
- **完成内容**：
  1. 初始化 `vostok-ru3` 仓库骨架、`.gitignore` 与 `AGENTS.md`。
  2. 编写 `pipeline/scripts/render_pages.py` 与 `pipeline/config.json`，并验证渲染了封面/目录与生词表探针页（PDF 第 1–12、260、270、280–285、290、295–298 页）。
  3. 确认书本印刷页码与 PDF 页码精确偏移为 `PDF = Book + 9`，完成全书 12 课与 `СЛОВАРЬ 生词表`（Book pp. 272–288 / PDF pp. 281–297）的映射表 `docs/TEXTBOOK_MAP.md`。
  4. 编写 `schema/unit_vocab.schema.json`、`docs/SCHEMA.md`（双数据库分离设计）、`docs/CODEX_PLAYBOOK.md` 和 Android Compose 基础工程骨架 `android/`。

---

## 4. 下一步并行任务（可直接交接）

### 真机验收
1. 将 `android/app/build/outputs/apk/debug/app-debug.apk`（**174.05 MB**）安装到 Android 手机或模拟器（`adb install -r android\app\build\outputs\apk\debug\app-debug.apk`），直接体验全书第 1–12 课背词、全书串联检索、跨课关联跳转、单词精讲/连词成句/汉译俄、语法精要复习及无错位官方原版+TTS 离线配音。
2. 如需单独复习语法，可直接阅读 [GRAMMAR_SUMMARY_U01_U12.md](GRAMMAR_SUMMARY_U01_U12.md)。
