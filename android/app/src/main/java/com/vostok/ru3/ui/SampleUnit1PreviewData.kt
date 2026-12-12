package com.vostok.ru3.ui

import com.vostok.ru3.core.model.AdjDeclension
import com.vostok.ru3.core.model.AdjMorphology
import com.vostok.ru3.core.model.AdvMorphology
import com.vostok.ru3.core.model.CaseMap
import com.vostok.ru3.core.model.ConjugationForms
import com.vostok.ru3.core.model.DegreeForms
import com.vostok.ru3.core.model.ExampleSentence
import com.vostok.ru3.core.model.GerundForms
import com.vostok.ru3.core.model.ImperativeForms
import com.vostok.ru3.core.model.NounMorphology
import com.vostok.ru3.core.model.ParticipleForms
import com.vostok.ru3.core.model.Phrase
import com.vostok.ru3.core.model.ShortFormsMap
import com.vostok.ru3.core.model.VerbGovernment
import com.vostok.ru3.core.model.VerbMorphology
import com.vostok.ru3.core.model.Word
import com.vostok.ru3.core.model.WordMorphology

/**
 * Interactive preview data for Unit 1 before `core/` Repository + Room + SQLite wiring lands.
 * Swap out with `core/` ViewModel state once Codex finishes `android/.../core/`.
 */
object SampleUnit1PreviewData {
    val sampleWords: List<Word> = listOf(
        Word(
            id = "u01_vneshnost_noun",
            unit = 1,
            lemma = "внешность",
            lemmaStressed = "вне\u0301шность",
            pos = "noun",
            meaningZh = "外表，外貌",
            textbookNote = "[阴] 对话生词（Book p.3）",
            audioPath = "audio/words/u01_vneshnost_noun.mp3",
            morphologyVerified = true,
            morphology = WordMorphology(
                noun = NounMorphology(
                    gender = "f",
                    animacy = "inanimate",
                    indeclinable = false,
                    singular = CaseMap(
                        nom = "вне\u0301шность",
                        gen = "вне\u0301шности",
                        dat = "вне\u0301шности",
                        acc = "вне\u0301шность",
                        ins = "вне\u0301шностью",
                        pre = "о вне\u0301шности"
                    ),
                    plural = CaseMap(
                        nom = "вне\u0301шности",
                        gen = "вне\u0301шностей",
                        dat = "вне\u0301шностям",
                        acc = "вне\u0301шности",
                        ins = "вне\u0301шностями",
                        pre = "о вне\u0301шностях"
                    )
                )
            ),
            phrases = listOf(
                Phrase("u01_p001", "описа\u0301ние вне\u0301шности челове\u0301ка", "描写人的外貌", "audio/phrases/u01_p001.mp3", "exercise"),
                Phrase("u01_p002", "краси\u0301вая вне\u0301шность", "漂亮的外貌", "audio/phrases/u01_p002.mp3", "text")
            ),
            examples = listOf(
                ExampleSentence(
                    id = "u01_t1_19",
                    ruStressed = "Но э\u0301то не то\u0301лько потому\u0301, что мне нра\u0301вится его\u0301 вне\u0301шность. Я рад, что мне есть на кого\u0301 равня\u0301ться.",
                    zh = "但这不仅是因为我喜欢他的外貌。我很高兴自己有可以效仿看齐的榜样。",
                    source = "text",
                    speakerGender = "m",
                    pageNum = 7,
                    audioPath = "audio/examples/u01_t1_19.mp3"
                )
            )
        ),
        Word(
            id = "u01_perezhivat_verb",
            unit = 1,
            lemma = "переживать",
            lemmaStressed = "пережива\u0301ть",
            pos = "verb",
            meaningZh = "〈口〉激动，不安；经受，体验",
            textbookNote = "несов. // сов. пережи́ть (что и́ли без доп.) 对话生词（Book p.3）",
            audioPath = "audio/words/u01_perezhivat_verb.mp3",
            morphologyVerified = true,
            morphology = WordMorphology(
                verb = VerbMorphology(
                    aspect = "impf",
                    aspectPair = "пережи\u0301ть",
                    government = listOf(
                        VerbGovernment("что и́ли без доп.", "acc", "为……不安；经受……")
                    ),
                    conjugationType = "I",
                    presentOrFuture = ConjugationForms(
                        sg1 = "пережива\u0301ю",
                        sg2 = "пережива\u0301ешь",
                        sg3 = "пережива\u0301ет",
                        pl1 = "пережива\u0301ем",
                        pl2 = "пережива\u0301ете",
                        pl3 = "пережива\u0301ют"
                    ),
                    past = ShortFormsMap("пережива\u0301л", "пережива\u0301ла", "пережива\u0301ло", "пережива\u0301ли"),
                    imperative = ImperativeForms("пережива\u0301й", "пережива\u0301йте"),
                    participles = ParticipleForms(
                        activePresent = "пережива\u0301ющий",
                        activePast = "пережива\u0301вший",
                        passivePresent = "пережива\u0301емый",
                        passivePast = null,
                        passivePastShort = null
                    ),
                    gerunds = GerundForms(impf = "пережива\u0301я", pf = "пережи\u0301в")
                )
            ),
            phrases = listOf(
                Phrase("u01_p032", "не пережива\u0301й", "别紧张/别担心", "audio/phrases/u01_p032.mp3", "dialogue")
            ),
            examples = listOf(
                ExampleSentence(
                    id = "u01_d2_02",
                    ruStressed = "Не пережива\u0301й! Сейча\u0301с я тебе\u0301 про всех всё расскажу\u0301 и познако\u0301млю тебя\u0301 с мои\u0301ми друзья\u0301ми.",
                    zh = "别紧张！我这就把大家都给你介绍一下，并带你认识我的朋友们。",
                    source = "dialogue",
                    speakerGender = "f",
                    pageNum = 2,
                    audioPath = "audio/examples/u01_d2_02.mp3"
                )
            )
        ),
        Word(
            id = "u01_sledit_verb",
            unit = 1,
            lemma = "следить",
            lemmaStressed = "следи\u0301ть",
            pos = "verb",
            meaningZh = "关注；照料，照顾；跟踪，监视",
            textbookNote = "несов. (за кем-чем и́ли без доп.) 课文生词（Book p.8 & p.10）",
            audioPath = "audio/words/u01_sledit_verb.mp3",
            morphologyVerified = true,
            morphology = WordMorphology(
                verb = VerbMorphology(
                    aspect = "impf",
                    aspectPair = null,
                    government = listOf(
                        VerbGovernment("за кем-чем", "ins", "留意、关注、照顾（身体/外貌/孩子等）"),
                        VerbGovernment("за кем", "ins", "跟踪、监视某人")
                    ),
                    conjugationType = "II",
                    presentOrFuture = ConjugationForms("слежу\u0301", "следи\u0301шь", "следи\u0301т", "следи\u0301м", "следи\u0301те", "следя\u0301т"),
                    past = ShortFormsMap("следи\u0301л", "следи\u0301ла", "следи\u0301ло", "следи\u0301ли"),
                    imperative = ImperativeForms("следи\u0301", "следи\u0301те"),
                    participles = ParticipleForms(
                        activePresent = "следя\u0301щий",
                        activePast = "следи\u0301вший",
                        passivePresent = null,
                        passivePast = null,
                        passivePastShort = null
                    ),
                    gerunds = GerundForms(impf = "следя\u0301", pf = null)
                )
            ),
            phrases = listOf(
                Phrase("u01_p093", "следи\u0301ть за свои\u0301м пита\u0301нием", "注意自己的饮食", "audio/phrases/u01_p093.mp3", "text"),
                Phrase("u01_p094", "следи\u0301ть за вне\u0301шним ви\u0301дом", "注重仪表", "audio/phrases/u01_p094.mp3", "text")
            ),
            examples = listOf(
                ExampleSentence(
                    id = "u01_t1_13",
                    ruStressed = "Кро\u0301ме того\u0301, па\u0301па стара\u0301ется следи\u0301ть за свои\u0301м пита\u0301нием, он всегда\u0301 отка\u0301зывается от жи\u0301рной пи\u0301щи.",
                    zh = "此外，爸爸努力注意自己的饮食，他总是拒绝油腻的食物。",
                    source = "text",
                    speakerGender = "m",
                    pageNum = 7,
                    audioPath = "audio/examples/u01_t1_13.mp3"
                )
            )
        ),
        Word(
            id = "u01_khudoi_adj",
            unit = 1,
            lemma = "худой",
            lemmaStressed = "худо\u0301й",
            pos = "adj",
            meaningZh = "瘦的，消瘦的",
            textbookNote = "对话生词（Book p.3）",
            audioPath = "audio/words/u01_khudoi_adj.mp3",
            morphologyVerified = true,
            morphology = WordMorphology(
                adj = AdjMorphology(
                    declension = AdjDeclension(
                        m = CaseMap("худо\u0301й", "худо\u0301го", "худо\u0301му", "худо\u0301й", "худы\u0301м", "о худо\u0301м"),
                        f = CaseMap("худа\u0301я", "худо\u0301й", "худо\u0301й", "худу\u0301ю", "худо\u0301й", "о худо\u0301й"),
                        n = CaseMap("худо\u0301е", "худо\u0301го", "худо\u0301му", "худо\u0301е", "худы\u0301м", "о худо\u0301м"),
                        pl = CaseMap("худы\u0301е", "худы\u0301х", "худы\u0301м", "худы\u0301е", "худы\u0301ми", "о худы\u0301х")
                    ),
                    shortForms = ShortFormsMap("худ", "худа\u0301", "ху\u0301до", "ху\u0301ды"),
                    comparative = DegreeForms(simple = "худе\u0301е", compound = "бо\u0301лее худо\u0301й"),
                    superlative = DegreeForms(simple = "худе\u0301йший", compound = "са\u0301мый худо\u0301й")
                )
            ),
            phrases = listOf(
                Phrase("u01_p005", "худо\u0301е телосложе\u0301ние", "消瘦的身材", "audio/phrases/u01_p005.mp3", "exercise")
            ),
            examples = listOf(
                ExampleSentence(
                    id = "u01_d1_04",
                    ruStressed = "Худо\u0301й? По\u0301лный? — Скоре\u0301е, худо\u0301й.",
                    zh = "瘦吗？还是胖？——确切地说，偏瘦。",
                    source = "dialogue",
                    speakerGender = null,
                    pageNum = 2,
                    audioPath = "audio/examples/u01_d1_04.mp3"
                )
            )
        ),
        Word(
            id = "u01_skoree_adv",
            unit = 1,
            lemma = "скорее",
            lemmaStressed = "скоре\u0301е",
            pos = "adv",
            meaningZh = "确切地说；较快地",
            textbookNote = "对话生词（Book p.3）",
            audioPath = "audio/words/u01_skoree_adv.mp3",
            morphologyVerified = true,
            morphology = WordMorphology(
                adv = AdvMorphology(
                    comparative = DegreeForms(simple = "скоре\u0301е", compound = "бо\u0301лее ско\u0301ро"),
                    superlative = DegreeForms(simple = null, compound = "наибо\u0301лее ско\u0301ро")
                )
            ),
            phrases = listOf(
                Phrase("u01_p009", "скоре\u0301е се\u0301рого цве\u0301та", "更偏灰色", "audio/phrases/u01_p009.mp3", "text")
            ),
            examples = listOf(
                ExampleSentence(
                    id = "u01_t1_04",
                    ruStressed = "Ве\u0301чером и\u0301ли в па\u0301смурную пого\u0301ду его\u0301 глаза\u0301 скоре\u0301е се\u0301рого цве\u0301та.",
                    zh = "傍晚或阴天时，他的眼睛更偏灰色。",
                    source = "text",
                    speakerGender = "m",
                    pageNum = 6,
                    audioPath = "audio/examples/u01_t1_04.mp3"
                )
            )
        )
    )

    val studyCards: List<StudyCardItem> = listOf(
        StudyCardItem(
            word = sampleWords[0],
            options = listOf("外表，外貌", "身材，体格", "心情，情绪", "鞋跟"),
            correctOptionIndex = 0
        ),
        StudyCardItem(
            word = sampleWords[1],
            options = listOf("穿，戴；留（发式）", "〈口〉激动，不安", "向……看齐", "拒绝，推辞"),
            correctOptionIndex = 1
        ),
        StudyCardItem(
            word = sampleWords[2],
            options = listOf("理发，剪发", "关注；照料；监视", "看上去，显得", "努力，尽力"),
            correctOptionIndex = 1
        ),
        StudyCardItem(
            word = sampleWords[3],
            options = listOf("瘦的，消瘦的", "浓密的", "卷曲的", "翘鼻子的"),
            correctOptionIndex = 0
        ),
        StudyCardItem(
            word = sampleWords[4],
            options = listOf("足够地", "过于，太", "确切地说；较快地", "漂亮地"),
            correctOptionIndex = 2
        )
    )

    val grammarQuestions: List<GrammarQuestion> = listOf(
        GrammarQuestion(
            id = "gq_01",
            category = GrammarCategory.VERB_CONJUGATION,
            promptZh = "选择动词 следи́ть 的正确第一人称单数（я）现在时变位及接格：",
            stemRuStressed = "Я стара\u0301юсь ______ за свои\u0301м пита\u0301нием.",
            contextRuStressed = "Па\u0301па стара\u0301ется следи\u0301ть за свои\u0301м пита\u0301нием.",
            options = listOf("следи\u0301ть", "слежу\u0301", "следи\u0301шь", "следю\u0301"),
            correctIndex = 0,
            explanationZh = "在 стара́ться 后面直接跟动词不定式（следи́ть за кем-чем），注意 следи́ть 的 я 变位有 д→ж 音变（слежу́）。",
            audioPath = "audio/words/u01_sledit_verb.mp3"
        ),
        GrammarQuestion(
            id = "gq_02",
            category = GrammarCategory.NOUN_DECLENSION,
            promptZh = "请选择名词 вне́шность 的单数第五格（Т.п. 工具格）形式：",
            stemRuStressed = "Она\u0301 выделя\u0301ется я\u0301ркой ______.",
            options = listOf("вне\u0301шности", "вне\u0301шность", "вне\u0301шностью", "вне\u0301шностях"),
            correctIndex = 2,
            explanationZh = "以软音符号 -ь 结尾的阴性名词（第三变格法）单数第五格词尾为 -ью：вне́шностью。",
            audioPath = "audio/words/u01_vneshnost_noun.mp3"
        ),
        GrammarQuestion(
            id = "gq_03",
            category = GrammarCategory.PARTICIPLE_GERUND,
            promptZh = "请选择动词 пережива́ть（未完成体）的现在时副动词形式：",
            stemRuStressed = "______ за экза\u0301мен, он не мог спать.",
            options = listOf("пережива\u0301ющий", "пережива\u0301я", "пережи\u0301в", "пережива\u0301вший"),
            correctIndex = 1,
            explanationZh = "未完成体副动词由现在时复数第三人称词干（пережива́-ют）加 -я 构成：пережива́я（一边担心着……）。",
            audioPath = "audio/words/u01_perezhivat_verb.mp3"
        ),
        GrammarQuestion(
            id = "gq_04",
            category = GrammarCategory.ADJ_DEGREE,
            promptZh = "请选择形容词 худо́й（瘦的）的简单比较级：",
            stemRuStressed = "По\u0301сле ле\u0301та он стал ещё ______.",
            options = listOf("худе\u0301е", "худе\u0301йший", "худа\u0301я", "бо\u0301лее худе\u0301е"),
            correctIndex = 0,
            explanationZh = "形容词 худо́й 的简单比较级为 худе́е，最高级为 худе́йший（注意不要把 бо́лее 与简单比较级连用）。",
            audioPath = "audio/words/u01_khudoi_adj.mp3"
        )
    )

    val unitMasteries: List<UnitMastery> = listOf(
        UnitMastery(1, "人物肖像与外貌", 5, 103),
        UnitMastery(2, "人的性格", 0, 0),
        UnitMastery(3, "兴趣与爱好", 0, 0),
        UnitMastery(4, "旅行", 0, 0),
        UnitMastery(5, "阅读——有益的习惯", 0, 0),
        UnitMastery(6, "我们住在哪里？", 0, 0)
    )
}
