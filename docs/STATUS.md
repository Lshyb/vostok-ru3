# 项目进度与交接看板 (`STATUS.md`)

> 每次切换 Agent（Antigravity ↔ Codex）前，请先更新本文件并提交 Git。

---

## 1. 阶段总览

- [x] **Phase 0：工作区与架构脚手架初始化**（当前已完成）
- [ ] **Phase 1：本机开发环境补齐**（JDK 17 + Android SDK/CLI + Python 管道依赖）
- [ ] **Phase 2：第 1 课 MVP 闭环**（扫描页提取 → 词形填充 → TTS 音频 → SQLite 打包）
- [ ] **Phase 3：Android 原生 App MVP**（FSRS 算法 + Room 双库 + 类百词斩卡片与变位速查 UI）
- [ ] **Phase 4：批量扩展第 2–12 课与总生词表**

---

## 2. 本机环境检查实况（2026-12-12）

| 组件 | 当前状态 | 说明 / 下一步 |
| :--- | :--- | :--- |
| **教材 PDF** | ✅ 就绪 | `C:\Users\Jinbao\Downloads\Documents\大学俄语东方（新版）学生用书3.pdf`（425.75 MB，298 页，600 DPI 纯扫描版，无文字层） |
| **Python 3.12** | ✅ 已安装 | 已带 `pymupdf`、`pypdf`、`PIL`、`sqlite3`；需在 `pipeline/.venv` 安装 `edge-tts`、`pymorphy3`、`pymorphy3-dicts-ru`、`jsonschema` |
| **Git / Node.js / winget** | ✅ 已安装 | 可正常版本控制 |
| **JDK 17+ (`java`/`javac`)** | ✅ 已安装 | Microsoft OpenJDK `17.0.21.1`（`JAVA_HOME=C:\Program Files\Microsoft\jdk-17.0.21.103-hotspot\`） |
| **Android SDK / CLI / adb** | ✅ 已安装 | `android` CLI `1.1.17123800`；已装 `platforms/android-35`、`build-tools/35.0.0`、`platform-tools`（`adb 37.0.3`）、`cmdline-tools/latest`；已配置 `android/local.properties`（`sdk.dir=C:/Users/Jinbao/AppData/Local/Android/Sdk`），后续首次构建时可生成 Gradle Wrapper |
| **FFmpeg** | ❌ 未安装 | 可选（若需把 `edge-tts` 的 MP3 进一步压缩为低码率 MP3/Opus 时使用） |

---

## 3. 最近一次交接记录

- **完成方**：Antigravity (Pro)
- **完成内容**：
  1. 初始化 `vostok-ru3` 仓库骨架、`.gitignore` 与 `AGENTS.md`。
  2. 编写 `pipeline/scripts/render_pages.py` 与 `pipeline/config.json`，并验证渲染了封面/目录与生词表探针页（PDF 第 1–12、260、270、280–285、290、295–298 页）。
  3. 确认书本印刷页码与 PDF 页码精确偏移为 `PDF = Book + 9`，完成全书 12 课与 `СЛОВАРЬ 生词表`（Book pp. 272–288 / PDF pp. 281–297）的映射表 `docs/TEXTBOOK_MAP.md`。
  4. 编写 `schema/unit_vocab.schema.json`、`docs/SCHEMA.md`（双数据库分离设计）、`docs/CODEX_PLAYBOOK.md` 和 Android Compose 基础工程骨架 `android/`。

---

## 4. 下一步并行任务（可直接交接）

### 给 Codex (Plus) 的下一项任务（`pipeline/scripts/` + `android/.../core/`）
1. 在 `pipeline/` 编写以下脚本并附带单元测试（可用第 1 课样例 fixture 测试）：
   - `pipeline/scripts/enrich_morphology.py`：读取 `data/raw/unit_XX.json`，用 `pymorphy3` 补全名词变格、形容词变格及比较级/最高级、副词比较级/最高级、动词变位/过去式/命令式/4 种形动词/2 种副动词。
   - `pipeline/scripts/validate_unit.py`：依据 `schema/unit_vocab.schema.json` 校验并检查 `U+0301` 重音规范及 `word_id` 唯一性。
   - `pipeline/scripts/generate_audio.py`：调用 `edge-tts` 生成单词、短语和对话分角色音频（女 `ru-RU-SvetlanaNeural` / 男 `ru-RU-DmitryNeural`）。
   - `pipeline/scripts/build_sqlite.py`：将 `data/processed/unit_*.json` 打包为只读 `android/app/src/main/assets/vostok_ru3.db`（含 `fts_words`）。
2. 在 `android/app/src/main/java/com/vostok/ru3/core/` 实现 FSRS 复习调度器、Room `user_progress.db` DAO、只读 `vostok_ru3.db` 读取器与变格/变位出题引擎，并编写 JVM 单元测试。

### 给 Antigravity (Pro) 的下一项任务（`data/raw/` + `android/.../ui/`）
1. 渲染第 1 课全部 22 页（`python pipeline/scripts/render_pages.py --start 10 --end 31 --dpi 180`），多模态提取对话、课文、生词表、课后练习为 `data/raw/unit_01.json`。
2. 结合 `docs/TEXTBOOK_MAP.md` 中总生词表标注 `(1)` 的条目补全核对第 1 课生词。
3. 在 `android/app/src/main/java/com/vostok/ru3/ui/` 实现百词斩风格学习卡片、重音高亮组件、可折叠词形变化表和单元词汇列表。
