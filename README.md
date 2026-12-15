# Восток 东方3 (`v2.2.1`)

面向《大学俄语东方（新版第2版）3》的个人离线原生 Android 俄语学习应用（`com.vostok.ru3`）。

## 核心特性

- **全书 1–12 课完整词库与全形态变位表**：内置 **1,742 个词条**、**433 条官方精读课件积极短语**（`Акти́вные слова́ и выраже́ния`）、**752 条课文/对话/练习原句**及 **3,216 条跨课词际串联**（同义词、近义词、反义词、形近词、体配对、同根词与主题语法链，词卡详情支持点击直达与历史回溯）。
- **FSRS-6 记忆曲线与重来/困难同轮按节奏巩固**：支持“看词选义 / 听音选义”双模式、重来/困难按词距多次复现强化、今日学完后自主继续下一轮或强化复习，以及分掌握水平（重来/困难/良好/熟练）词表浏览与专项复习；支持应用私有进步数据随覆盖安装无缝保留及 JSON 导入导出备份。
- **《基俄》期末五大题型考题体系（1,499 题）**：
  1. **一、短语翻译（433 题）**：全 12 课官方 PPTX 积极短语（汉→俄）
  2. **二、填空（437 题）**：括号适当形式 / 前置词专项填空
  3. **三、造句（139 题）**：课后黄绿框重点词汇用法造句
  4. **四、连词成句（131 题）**：课后原版连词成句 + 课文/对话适中长度精选句
  5. **五、互译（俄译汉 144 题 + 汉译俄 215 题）**：主课文/对话高频句俄译汉 + 课后整句汉译俄
- **黄颖《新编俄语语法》12 课 24 专题精要**：配套零源码符号书卷风 Markdown 排版、核心规则卡片与例句对照。
- **高刷适配与双端排版**：全离线零联网（SQLite + FTS5 + Media3 MP3 播放），针对 **120Hz 手机**与 **144Hz 平板** 优化动效及自适应侧边导航栏。

## 仓库目录结构

- `android/`：Kotlin + Jetpack Compose + Material 3 原生客户端源码与单元测试
- `pipeline/`：Python 3.12 数据校验、OpenCorpora/`pymorphy3` 词形填充、重音校正、音频合成与 SQLite 打包脚本
- `schema/`：`unit_vocab.schema.json`、`exam_drills.schema.json`、`grammar_guides.schema.json`
- `data/raw/` & `data/processed/`：1–12 课校对词库、考题、语法专题与跨课关系 JSON（供 `build_sqlite.py` 重建数据库）
- `docs/`：架构契约 `SCHEMA.md`、教材页码映射 `TEXTBOOK_MAP.md` 与项目看板 `STATUS.md`

> **大文件与安装包说明**：原始教材 PDF 扫描页、合成 MP3 音频及预编译 SQLite 数据库 (`vostok_ru3.db`) 已通过 `.gitignore` 排除出 Git 仓库。即装版完整离线 APK 请直接在右侧 **Releases** 页面下载安装（同包名同签名可直接覆盖升级并保留本地学习记录）。

## 开发验证命令

```powershell
# 运行 Python 数据管线单元测试
& "pipeline\.venv\Scripts\python.exe" -m unittest discover -s pipeline/scripts/tests -v

# 重新编译打包 SQLite 词库至 Android assets
& "pipeline\.venv\Scripts\python.exe" pipeline\scripts\build_sqlite.py

# 运行 Android 单元测试并打 Debug APK
Set-Location android
.\gradlew.bat testDebugUnitTest compileDebugAndroidTestKotlin assembleDebug
```
