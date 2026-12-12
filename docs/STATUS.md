# 项目进度与交接看板 (`STATUS.md`)

> 每次切换 Agent（Antigravity ↔ Codex）前，请先更新本文件并提交 Git。

---

## 1. 阶段总览

- [x] **Phase 0：工作区与架构脚手架初始化**（当前已完成）
- [x] **Phase 1：本机开发环境补齐**（JDK 17 + Android SDK/CLI + Python 管道依赖）
- [x] **Phase 2：第 1 课 MVP 闭环**（扫描页提取 → 词形填充 → TTS 音频 → SQLite 打包）
- [ ] **Phase 3：Android 原生 App MVP**（FSRS 算法 + Room 双库 + 类百词斩卡片与变位速查 UI）
- [ ] **Phase 4：批量扩展第 2–12 课与总生词表**

---

## 2. 本机环境检查实况（2026-12-12）

| 组件 | 当前状态 | 说明 / 下一步 |
| :--- | :--- | :--- |
| **教材 PDF** | ✅ 就绪 | `C:\Users\Jinbao\Downloads\Documents\大学俄语东方（新版）学生用书3.pdf`（425.75 MB，298 页，600 DPI 纯扫描版，无文字层） |
| **Python 3.12** | ✅ 已安装 | `pipeline/.venv` 使用 Python 3.12.8，已安装 requirements.txt 和可选俄语重音词典 |
| **Git / Node.js / winget** | ✅ 已安装 | 可正常版本控制 |
| **JDK 17+ (`java`/`javac`)** | ✅ 已安装 | Microsoft OpenJDK `17.0.21.1`（`JAVA_HOME=C:\Program Files\Microsoft\jdk-17.0.21.103-hotspot\`） |
| **Android SDK / CLI / adb** | ✅ 已安装 | `android` CLI `1.1.17123800`；已装 `platforms/android-35`、`build-tools/35.0.0`、`platform-tools`（`adb 37.0.3`）、`cmdline-tools/latest`；已配置 `android/local.properties`（`sdk.dir=C:/Users/Jinbao/AppData/Local/Android/Sdk`），后续首次构建时可生成 Gradle Wrapper |
| **FFmpeg** | ❌ 未安装 | 可选（若需把 `edge-tts` 的 MP3 进一步压缩为低码率 MP3/Opus 时使用） |

---

## 3. 最近一次交接记录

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

### 给 Codex (Plus) 的下一项任务（`pipeline/scripts/` + `android/.../core/`）
1. 在 `android/app/src/main/java/com/vostok/ru3/core/` 实现 FSRS 复习调度器、Room `user_progress.db` DAO、只读 `vostok_ru3.db` 读取器与变格/变位出题引擎，并编写 JVM 单元测试。

### 给 Antigravity (Pro) 的下一项任务（`data/raw/` + `android/.../ui/`）
1. 复核第 1 课原稿、待核词形和音频。
2. 在 `android/app/src/main/java/com/vostok/ru3/ui/` 实现百词斩风格学习卡片、重音高亮组件、可折叠词形变化表和单元词汇列表。
