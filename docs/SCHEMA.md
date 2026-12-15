# 数据契约与双数据库规范 (`SCHEMA.md`)

> 本文档是 **Antigravity Pro（PDF 提取 / Android UI）** 与 **Codex Plus（Python 数据管道 / Android Core）** 之间的唯一数据契约。未经过双方确认并提交 Git，不要单方面修改字段名或表结构。

---

## 1. 俄语重音与编码规范（必读）

1. **重音符号**：统一使用 Unicode 组合重音符 **`U+0301`**（Combining Acute Accent，紧跟在重读元音之后，如 `чита́ть` = `ч-и-т-а-\u0301-т-ь`）。
   - **禁止**使用英文撇号 `'`、重音符 `` ` `` 或大写字母代替重音。
   - 字母 **`ё` 默认本身即为重读音节**，无需再叠加 `U+0301`（例如 `зелёный`，不要写成 `зелё́ный`）。
2. **`lemma` vs `lemma_stressed`**：
   - `lemma` 必须是**去除了所有 `U+0301`** 的纯西里尔词形，用于搜索索引、字典匹配和文件名生成。
   - `lemma_stressed`（以及词形表、短语、例句中的 `ru_stressed`）必须保留正确的 `U+0301` 重音。
3. **稳定 `word_id` 命名规则**：
   - 正则：`^u[0-9]{2}_[a-z0-9_]+$`
   - 格式：`u<两位单元号>_<转写拉丁词干>_<词性>`，例如：`u01_chitat_verb`、`u01_vneshnost_noun`。
   - 若同课出现同词根同词性冲突，可追加 `_2` 后缀。
   - **严禁**随意修改已生成词条的 `id`，因为用户进度库 `user_progress.db` 通过 `word_id` 关联学习与复习状态。

---

## 2. 单元 JSON 格式（`schema/unit_vocab.schema.json`）

- 原始提取稿存放：`data/raw/unit_XX.json`（由 Antigravity 从课本页面提取，允许 `morphology` 暂为 `null` 或仅保留课本注记）。
- 完整形态词库存放：`data/processed/unit_XX.json`（由 Codex 管道补全 `morphology` 与 `audio_path` 并通过 JSON Schema 校验）。

### 各词性 `morphology` 字段说明

| `pos` | `morphology` 键 | 核心内容 |
| :--- | :--- | :--- |
| `noun` | `morphology.noun` | `gender` (`m`/`f`/`n`/`pl`), `animacy` (`animate`/`inanimate`), `indeclinable`, `singular` (`nom/gen/dat/acc/ins/pre`), `plural` (`nom/gen/dat/acc/ins/pre`) |
| `adj` | `morphology.adj` | `declension` (`m`/`f`/`n`/`pl` × 6 格), `short_forms` (`m`/`f`/`n`/`pl`), `comparative` (`simple`, `compound`), `superlative` (`simple`, `compound`) |
| `adv` | `morphology.adv` | `comparative` (`simple`, `compound`), `superlative` (`simple`, `compound`) |
| `verb` | `morphology.verb` | `aspect` (`impf`/`pf`/`biaspectual`), `aspect_pair`, `government` (`[{pattern, case, note_zh}]`), `conjugation_type`, `present_or_future` (`sg1..pl3`), `past` (`m/f/n/pl`), `imperative` (`sg/pl`), `participles` (`active_present`, `active_past`, `passive_present`, `passive_past`, `passive_past_short`), `gerunds` (`impf`, `pf`) |
| 其他 | `null` | 介词、连词、代词、数词、固定短语等设为 `null`（或后续扩展） |

---

## 3. 双 SQLite 数据库架构（读写完全分离）

为保证升级词库/修正重音时**永不丢失用户的背词进度**，Android 端严格拆分为两个独立数据库：

### 3.1 只读词库：`vostok_ru3.db`
- 构建脚本：`pipeline/scripts/build_sqlite.py`
- 打包位置：`android/app/src/main/assets/vostok_ru3.db`
- Android 端以只读预置库加载（或仅当版本号递增时整体替换只读副本）。

```sql
PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS units (
    unit_number     INTEGER PRIMARY KEY,
    title_ru        TEXT NOT NULL,
    title_zh        TEXT NOT NULL,
    book_page_start INTEGER,
    book_page_end   INTEGER,
    word_count      INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS words (
    id                  TEXT PRIMARY KEY,
    unit                INTEGER NOT NULL REFERENCES units(unit_number),
    lemma               TEXT NOT NULL,
    lemma_stressed      TEXT NOT NULL,
    pos                 TEXT NOT NULL,
    meaning_zh          TEXT NOT NULL,
    textbook_note       TEXT,
    audio_path          TEXT,
    morphology_verified INTEGER NOT NULL DEFAULT 0,
    morphology_json     TEXT -- JSON string matching schema/unit_vocab.schema.json word.morphology
);

CREATE INDEX IF NOT EXISTS idx_words_unit ON words(unit);
CREATE INDEX IF NOT EXISTS idx_words_lemma ON words(lemma);
CREATE INDEX IF NOT EXISTS idx_words_pos ON words(pos);

CREATE TABLE IF NOT EXISTS phrases (
    id          TEXT PRIMARY KEY,
    word_id     TEXT NOT NULL REFERENCES words(id) ON DELETE CASCADE,
    ru_stressed TEXT NOT NULL,
    zh          TEXT NOT NULL,
    audio_path  TEXT,
    source      TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_phrases_word_id ON phrases(word_id);

CREATE TABLE IF NOT EXISTS examples (
    id             TEXT PRIMARY KEY,
    unit           INTEGER NOT NULL REFERENCES units(unit_number),
    ru_stressed    TEXT NOT NULL,
    zh             TEXT NOT NULL,
    source         TEXT NOT NULL, -- 'dialogue' | 'text' | 'exercise' | 'wordlist'
    speaker_gender TEXT,          -- 'f' | 'm' | NULL
    page_num       INTEGER,
    audio_path     TEXT
);

CREATE TABLE IF NOT EXISTS word_examples (
    word_id    TEXT NOT NULL REFERENCES words(id) ON DELETE CASCADE,
    example_id TEXT NOT NULL REFERENCES examples(id) ON DELETE CASCADE,
    PRIMARY KEY (word_id, example_id)
);

CREATE VIRTUAL TABLE IF NOT EXISTS fts_words USING fts5(
    word_id UNINDEXED,
    lemma,
    meaning_zh,
    tokenize = 'unicode61'
);

CREATE TABLE IF NOT EXISTS exam_drills (
    id                   TEXT PRIMARY KEY,
    unit                 INTEGER NOT NULL REFERENCES units(unit_number),
    drill_type           TEXT NOT NULL, -- 'phrase_translation' | 'fill_blank' | 'sentence_making' | 'sentence_builder' | 'ru_to_zh' | 'zh_to_ru'
    section              TEXT NOT NULL, -- 'lexics' | 'grammar' | 'text'
    page_num             INTEGER,
    title                TEXT NOT NULL,
    prompt_text          TEXT NOT NULL,
    answer_ru_stressed   TEXT NOT NULL,
    answer_zh            TEXT NOT NULL,
    grammar_note         TEXT,
    linked_word_ids_json TEXT NOT NULL DEFAULT '[]',
    audio_path           TEXT
);

CREATE INDEX IF NOT EXISTS idx_exam_drills_unit_type ON exam_drills(unit, drill_type);

CREATE TABLE IF NOT EXISTS word_relations (
    source_word_id TEXT NOT NULL REFERENCES words(id) ON DELETE CASCADE,
    target_word_id TEXT NOT NULL REFERENCES words(id) ON DELETE CASCADE,
    relation_type  TEXT NOT NULL, -- 'aspect_pair' | 'same_root' | 'topic_link' | 'grammar_chain' | 'synonym' | 'near_synonym' | 'antonym' | 'lookalike'
    note_zh        TEXT NOT NULL,
    PRIMARY KEY (source_word_id, target_word_id, relation_type)
);

CREATE INDEX IF NOT EXISTS idx_word_relations_source ON word_relations(source_word_id);

CREATE TABLE IF NOT EXISTS grammar_guides (
    id                 TEXT PRIMARY KEY,
    unit               INTEGER NOT NULL REFERENCES units(unit_number),
    title              TEXT NOT NULL,
    textbook_pages     TEXT NOT NULL,
    huang_ying_ref     TEXT NOT NULL,
    summary_md         TEXT NOT NULL,
    key_rules_json     TEXT NOT NULL DEFAULT '[]',
    examples_json      TEXT NOT NULL DEFAULT '[]',
    related_units_json TEXT NOT NULL DEFAULT '[]'
);

CREATE INDEX IF NOT EXISTS idx_grammar_guides_unit ON grammar_guides(unit);
```

### 3.2 可写用户进度库：`user_progress.db`
- 管理方式：Android Room Database（应用私有存储，不随词库覆盖重置）。

```sql
CREATE TABLE IF NOT EXISTS review_cards (
    word_id         TEXT PRIMARY KEY,
    stability       REAL NOT NULL DEFAULT 0.0,
    difficulty      REAL NOT NULL DEFAULT 5.0,
    elapsed_days    INTEGER NOT NULL DEFAULT 0,
    scheduled_days  INTEGER NOT NULL DEFAULT 0,
    reps            INTEGER NOT NULL DEFAULT 0,
    lapses          INTEGER NOT NULL DEFAULT 0,
    state           INTEGER NOT NULL DEFAULT 0, -- 0=New, 1=Learning, 2=Review, 3=Relearning
    due_at          INTEGER NOT NULL,           -- Epoch millis
    last_review_at  INTEGER                     -- Epoch millis, nullable
);

CREATE INDEX IF NOT EXISTS idx_review_cards_due ON review_cards(state, due_at);

CREATE TABLE IF NOT EXISTS review_logs (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    word_id         TEXT NOT NULL,
    rating          INTEGER NOT NULL,           -- 1=Again, 2=Hard, 3=Good, 4=Easy
    quiz_mode       TEXT NOT NULL,              -- 'card' | 'audio_choice' | 'inflection_cloze'
    reviewed_at     INTEGER NOT NULL,           -- Epoch millis
    elapsed_ms      INTEGER NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_review_logs_time ON review_logs(reviewed_at);

CREATE TABLE IF NOT EXISTS bookmarks (
    word_id         TEXT PRIMARY KEY,
    note            TEXT,
    created_at      INTEGER NOT NULL
);
```

---

## 4. 音频资源路径规范

- 所有打包进 APK 的音频相对路径统一相对于 `android/app/src/main/assets/`：
  - 单词音频：`audio/words/<word_id>.mp3`
  - 短语音频：`audio/phrases/<phrase_id>.mp3`
  - 例句/对话音频：`audio/examples/<example_id>.mp3`
  - 考题精讲/连词成句/汉译俄音频：`audio/drills/<drill_id>.mp3`
- Android 端使用 Media3 ExoPlayer 直接通过 `asset:///<audio_path>` 播放离线文件。
