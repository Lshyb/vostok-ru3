"""Rebuild all 12 data/raw/exam_unit_01..12.json files according to the 6 《基俄》 exam drill types:
1. phrase_translation (一、短语翻译 · 汉→俄，源自 12 课 PPTX Акти́вные слова́ и выраже́ния)
2. fill_blank         (二、填空 · 括号适当形式、前置词)
3. sentence_making    (三、造句 · 词汇详解 5–6 个词)
4. sentence_builder   (四、连词成句 · 课本内容 + 正文部分)
5. ru_to_zh           (五、俄译汉 · 课文精选)
6. zh_to_ru           (五、汉译俄 · 课后题目)
"""

from __future__ import annotations

import argparse
import json
import re
from pathlib import Path
from tempfile import NamedTemporaryFile

import pymorphy3

if __package__:
    from . import validate_exam_drills as drills_mod
    from . import validate_unit as units
else:
    import validate_exam_drills as drills_mod
    import validate_unit as units

ANALYZER = pymorphy3.MorphAnalyzer(lang="ru")

UNIT_GRAMMAR_HINTS = {
    1: "俄罗斯人姓名变格 / когда́ 时间从句与动词体对比",
    2: "带前缀运动动词搭配与语义辨析",
    3: "带 -ся 动词意义及 ни-/не- 否定代词副词",
    4: "不定代词/不定副词与直接引语转间接引语",
    5: "动词过去时体（未完成体过程/反复 vs 完成体一次性结果）",
    6: "动词将来时体、бы 假定式与 если 条件从句",
    7: "动词命令式体的用法与说明从句",
    8: "动词不定式体的用法与形容词短尾接格",
    9: "主动形动词构成与用法、集合数词",
    10: "被动形动词及短尾形式用法",
    11: "未完成体/完成体副动词构成与句法作用",
    12: "反身代词 себя́、限定代词 сам 与 чей/что 定语从句",
}

# Authentic textbook fill-in-the-blank items for Unit 1 (pp. 18, 20-21) and Unit 3 (pp. 60-61, 64-66).
EXTRA_FILL_BLANKS: dict[int, list[dict]] = {
    1: [
        {
            "id": "u01_fb_01", "unit": 1, "drill_type": "fill_blank", "section": "grammar", "page_num": 18,
            "title": "语法填空 7.1（人名变格）",
            "prompt_text": "Зада́ние 7 (1)：Сего́дня мы слу́шали ле́кцию ___ (Со́фья Алекса́ндровна).",
            "answer_ru_stressed": "Сего́дня мы слу́шали ле́кцию Со́фьи Алекса́ндровны.",
            "answer_zh": "今天我们听了索菲亚·亚历山德罗夫娜的讲座。",
            "grammar_note": "姓名第二格（表示所属“……的讲座”）：Со́фья → Со́фьи，Алекса́ндровна → Алекса́ндровны。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u01_fb_02", "unit": 1, "drill_type": "fill_blank", "section": "grammar", "page_num": 18,
            "title": "语法填空 7.2（人名变格）",
            "prompt_text": "Зада́ние 7 (2)：Переда́й приве́т ___ (Илья́, Мару́ся, Васи́лий, Гали́на).",
            "answer_ru_stressed": "Переда́й приве́т Илье́, Мару́се, Васи́лию, Гали́не.",
            "answer_zh": "代我向伊利亚、玛鲁西娅、瓦西里、加林娜问好。",
            "grammar_note": "переда́ть приве́т кому́ 用第三格：Илья́ → Илье́，Мару́ся → Мару́се，Васи́лий → Васи́лию，Гали́на → Гали́не。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u01_fb_03", "unit": 1, "drill_type": "fill_blank", "section": "grammar", "page_num": 18,
            "title": "语法填空 7.3（人名与姓氏变格）",
            "prompt_text": "Зада́ние 7 (3)：Я ча́сто обща́юсь в интерне́те с ___ (Ви́ктор Никола́евич Серёгин).",
            "answer_ru_stressed": "Я ча́сто обща́юсь в интерне́те с Ви́ктором Никола́евичем Серёгиным.",
            "answer_zh": "我经常在网上和维克托·尼古拉耶维奇·谢廖金交流。",
            "grammar_note": "обща́ться с кем 用第五格：男性 -ович/-евич → -евичем，男性姓氏 -ин → -иным。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u01_fb_04", "unit": 1, "drill_type": "fill_blank", "section": "grammar", "page_num": 18,
            "title": "语法填空 7.4（人名与姓氏变格）",
            "prompt_text": "Зада́ние 7 (4)：Ско́лько лет ___ (Михаи́л Серге́евич Волну́хин)?",
            "answer_ru_stressed": "Ско́лько лет Михаи́лу Серге́евичу Волну́хину?",
            "answer_zh": "米哈伊尔·谢尔盖耶维奇·沃尔努欣多大年纪了？",
            "grammar_note": "询问年龄 кому́ ско́лько лет 用第三格：Михаи́лу Серге́евичу Волну́хину。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u01_fb_05", "unit": 1, "drill_type": "fill_blank", "section": "grammar", "page_num": 18,
            "title": "语法填空 7.5（作家姓名第四格）",
            "prompt_text": "Зада́ние 7 (5)：Я люблю́ чита́ть ___ (Лев Никола́евич Толсто́й, Никола́й Васи́льевич Го́голь, Анна Андре́евна Ахма́това).",
            "answer_ru_stressed": "Я люблю́ чита́ть Льва Никола́евича Толсто́го, Никола́я Васи́льевича Го́голя, А́нну Андре́евну Ахма́тову.",
            "answer_zh": "我喜欢读列夫·托尔斯泰、果戈理和阿赫玛托娃的作品。",
            "grammar_note": "читать кого́（作动物第四格）：男名动第四格同第二格，女名 -а/-я 变 -у/-ю；Лев 出现游离元音 Льва。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u01_fb_06", "unit": 1, "drill_type": "fill_blank", "section": "grammar", "page_num": 18,
            "title": "语法填空 7.6（人名与姓氏第六格）",
            "prompt_text": "Зада́ние 7 (6)：Неда́вно мы чита́ли статью́ об изве́стной тенниси́стке ___ (А́нна Ку́рникова).",
            "answer_ru_stressed": "Неда́вно мы чита́ли статью́ об изве́стной тенниси́стке А́нне Ку́рниковой.",
            "answer_zh": "不久前我们读了一篇关于著名网球运动员安娜·库尔尼科娃的文章。",
            "grammar_note": "статья́ о ком 用第六格：А́нне，-ова 姓氏按形容词阴性变格为 Ку́рниковой。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u01_fb_07", "unit": 1, "drill_type": "fill_blank", "section": "grammar", "page_num": 20,
            "title": "语法填空 11.1（时间从句与动词体）",
            "prompt_text": "Зада́ние 11 (1)：Когда́ я ___ (учи́ться) в университе́те, я ча́сто ходи́ла в теа́тры.",
            "answer_ru_stressed": "Когда́ я учи́лась в университе́те, я ча́сто ходи́ла в теа́тры.",
            "answer_zh": "我在大学读书时，经常去剧院。",
            "grammar_note": "与主句 ча́сто ходи́ла 同时进行的过去持续/反复状态，用未完成体过去时（说话人为女性 ходи́ла → учи́лась）。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u01_fb_08", "unit": 1, "drill_type": "fill_blank", "section": "grammar", "page_num": 20,
            "title": "语法填空 11.2（时间从句与动词体）",
            "prompt_text": "Зада́ние 11 (2)：Я ся́ду переводи́ть статью́, когда́ все ___ (лечь) спать.",
            "answer_ru_stressed": "Я ся́ду переводи́ть статью́, когда́ все ля́гут спать.",
            "answer_zh": "等大家都去睡觉了，我就坐下来翻译文章。",
            "grammar_note": "先有大家睡下（完成体简单将来时 ля́гут），而后坐下翻译；все 作主语动词用复数第三人称。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u01_fb_09", "unit": 1, "drill_type": "fill_blank", "section": "grammar", "page_num": 20,
            "title": "语法填空 11.3（时间从句与动词体）",
            "prompt_text": "Зада́ние 11 (3)：Когда́ я ___ (откры́ть) окно́, я уви́дела краси́вое о́зеро.",
            "answer_ru_stressed": "Когда́ я откры́ла окно́, я уви́дела краси́вое о́зеро.",
            "answer_zh": "当我打开窗户时，我看见了美丽的湖泊。",
            "grammar_note": "继起动作（先打开窗，再看见湖），两句均用完成体过去时（уви́дела 为阴性 → откры́ла）。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u01_fb_10", "unit": 1, "drill_type": "fill_blank", "section": "grammar", "page_num": 20,
            "title": "语法填空 11.4（时间从句与动词体）",
            "prompt_text": "Зада́ние 11 (4)：Когда́ ___ (идти́) пе́рвый снег, прия́тно ви́деть всё вокру́г.",
            "answer_ru_stressed": "Когда́ идёт пе́рвый снег, прия́тно ви́деть всё вокру́г.",
            "answer_zh": "下初雪的时候，看周围的一切都很惬意。",
            "grammar_note": "现在时一般规律性伴随场景：未完成体现在时 идёт。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u01_fb_11", "unit": 1, "drill_type": "fill_blank", "section": "grammar", "page_num": 20,
            "title": "语法填空 11.5（时间从句与动词体）",
            "prompt_text": "Зада́ние 11 (5)：Когда́ бале́т ___ (зако́нчиться), мы пошли́ домо́й.",
            "answer_ru_stressed": "Когда́ бале́т зако́нчился, мы пошли́ домо́й.",
            "answer_zh": "芭蕾舞演出结束后，我们回家了。",
            "grammar_note": "先演出结束，后动身回家（继起动作），用完成体过去时 зако́нчился。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u01_fb_12", "unit": 1, "drill_type": "fill_blank", "section": "grammar", "page_num": 20,
            "title": "语法填空 11.6（时间从句与动词体）",
            "prompt_text": "Зада́ние 11 (6)：Вчера́, когда́ студе́нты ___ (войти́) в аудито́рию, их уже́ ждал преподава́тель.",
            "answer_ru_stressed": "Вчера́, когда́ студе́нты вошли́ в аудито́рию, их уже́ ждал преподава́тель.",
            "answer_zh": "昨天当学生们走进教室时，老师已经在等他们了。",
            "grammar_note": "进入教室为瞬间完成动作（войти́ → вошли́），主句“已经在等”为持续背景（уже́ ждал）。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u01_fb_13", "unit": 1, "drill_type": "fill_blank", "section": "grammar", "page_num": 20,
            "title": "语法填空 13.1（选体填空）",
            "prompt_text": "Зада́ние 13 (1)：Когда́ мы вы́шли из ле́са, мы ___ (ви́деть – уви́деть) ре́ку и дере́вню на друго́м берегу́.",
            "answer_ru_stressed": "Когда́ мы вы́шли из ле́са, мы уви́дели ре́ку и дере́вню на друго́м берегу́.",
            "answer_zh": "我们走出树林后，看见了对岸的河流和村庄。",
            "grammar_note": "走出树林后紧接着看见，继起动作选用完成体 уви́дели。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u01_fb_14", "unit": 1, "drill_type": "fill_blank", "section": "grammar", "page_num": 20,
            "title": "语法填空 13.2（选体填空）",
            "prompt_text": "Зада́ние 13 (2)：Когда́ мы ___ (проща́ться – прости́ться), он кре́пко пожа́л мне ру́ку.",
            "answer_ru_stressed": "Когда́ мы проща́лись, он кре́пко пожа́л мне ру́ку.",
            "answer_zh": "在我们道别的时候，他紧紧握了握我的手。",
            "grammar_note": "“握手”发生在“道别”的过程之中，从句选用未完成体 проща́лись（亦可视场景理解先后）。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u01_fb_15", "unit": 1, "drill_type": "fill_blank", "section": "grammar", "page_num": 20,
            "title": "语法填空 13.3（选体填空）",
            "prompt_text": "Зада́ние 13 (3)：Когда́ я услы́шал об э́том спекта́кле, я ___ (реша́ть – реши́ть) посмотре́ть его́.",
            "answer_ru_stressed": "Когда́ я услы́шал об э́том спекта́кле, я реши́л посмотре́ть его́.",
            "answer_zh": "听说这部话剧后，我决定去看一看。",
            "grammar_note": "先听说，随后做出决定，继起一次动作选用完成体 реши́л。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u01_fb_16", "unit": 1, "drill_type": "fill_blank", "section": "grammar", "page_num": 20,
            "title": "语法填空 13.4（选体填空）",
            "prompt_text": "Зада́ние 13 (4)：Когда́ со́лнце ___ (сади́ться – сесть), в гора́х ста́ло темно́.",
            "answer_ru_stressed": "Когда́ со́лнце се́ло, в гора́х ста́ло темно́.",
            "answer_zh": "太阳落山后，山里变黑了。",
            "grammar_note": "先太阳落山，然后山里变黑（继起结果），选用完成体过去时中性 се́ло。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u01_fb_17", "unit": 1, "drill_type": "fill_blank", "section": "grammar", "page_num": 21,
            "title": "语法填空 13.5（选体填空）",
            "prompt_text": "Зада́ние 13 (5)：Когда́ преподава́тель ___ (объясня́ть – объясни́ть), мы слу́шали внима́тельно.",
            "answer_ru_stressed": "Когда́ преподава́тель объясня́л, мы слу́шали внима́тельно.",
            "answer_zh": "老师讲解的时候，我们都在认真听。",
            "grammar_note": "“老师讲”与“我们听”同时持续进行，选用未完成体 объясня́л。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u01_fb_18", "unit": 1, "drill_type": "fill_blank", "section": "grammar", "page_num": 21,
            "title": "语法填空 13.6（选体填空）",
            "prompt_text": "Зада́ние 13 (6)：Когда́ ___ (приезжа́ть – прие́хать) мои́ друзья́, я покажу́ им наш го́род.",
            "answer_ru_stressed": "Когда́ прие́дут мои́ друзья́, я покажу́ им наш го́род.",
            "answer_zh": "等我朋友们到了，我带他们参观我们的城市。",
            "grammar_note": "将来继起动作（先到达，再展示城市），用完成体将来时 прие́дут。",
            "linked_word_ids": [], "audio_path": None,
        },
    ],
    3: [
        {
            "id": "u03_fb_01", "unit": 3, "drill_type": "fill_blank", "section": "grammar", "page_num": 60,
            "title": "语法填空 1.1（带与不带 -ся 动词）",
            "prompt_text": "Зада́ние 1 (1a)：Мать ___ (одева́ть/оде́ть – одева́ться/оде́ться) дочь в но́вую руба́шку и повела́ её гуля́ть.",
            "answer_ru_stressed": "Мать оде́ла дочь в но́вую руба́шку и повела́ её гуля́ть.",
            "answer_zh": "母亲给女儿穿上新衬衫，带她出去散步了。",
            "grammar_note": "带直接宾语 дочь（给别人穿衣）用及物动词 без -ся（оде́ть → оде́ла），动作完成接 повела́。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u03_fb_02", "unit": 3, "drill_type": "fill_blank", "section": "grammar", "page_num": 61,
            "title": "语法填空 1.2（带与不带 -ся 动词）",
            "prompt_text": "Зада́ние 1 (1b)：Брат бы́стро ___ и ___ сестру́ (одева́ть/оде́ть – одева́ться/оде́ться).",
            "answer_ru_stressed": "Брат бы́стро оде́лся и оде́л сестру́.",
            "answer_zh": "哥哥很快自己穿好衣服，又给妹妹穿好了衣服。",
            "grammar_note": "第一空无直接宾语表示“自己穿衣”（оде́лся），第二空带宾语 сестру́ 用及物动词（оде́л）。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u03_fb_03", "unit": 3, "drill_type": "fill_blank", "section": "grammar", "page_num": 61,
            "title": "语法填空 1.3（带与不带 -ся 动词）",
            "prompt_text": "Зада́ние 1 (2a)：Мать ___ (раздева́ть/разде́ть – раздева́ться/разде́ться) ребёнка.",
            "answer_ru_stressed": "Мать разде́ла ребёнка.",
            "answer_zh": "母亲帮孩子脱了衣服。",
            "grammar_note": "带第四格直接宾语 ребёнка，用及物完成体 разде́ла（也可视语境用未完成体 раздева́ла）。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u03_fb_04", "unit": 3, "drill_type": "fill_blank", "section": "grammar", "page_num": 61,
            "title": "语法填空 1.4（带与不带 -ся 动词）",
            "prompt_text": "Зада́ние 1 (2b)：Я ___ (раздева́ть/разде́ть – раздева́ться/разде́ться) и лёг спать.",
            "answer_ru_stressed": "Я разде́лся и лёг спать.",
            "answer_zh": "我脱了衣服躺下睡觉。",
            "grammar_note": "反身意义（自己脱衣）用带 -ся 动词 разде́ться → разде́лся，与 лёг 并列。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u03_fb_05", "unit": 3, "drill_type": "fill_blank", "section": "grammar", "page_num": 61,
            "title": "语法填空 1.5（带与不带 -ся 动词）",
            "prompt_text": "Зада́ние 1 (3a)：Я ___ (мыть/вы́мыть – мы́ться/вы́мыться) ру́ки и стал обе́дать.",
            "answer_ru_stressed": "Я вы́мыл ру́ки и стал обе́дать.",
            "answer_zh": "我洗了手，开始吃午饭。",
            "grammar_note": "带直接宾语 ру́ки，用不带 -ся 及物动词 вы́мыл。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u03_fb_06", "unit": 3, "drill_type": "fill_blank", "section": "grammar", "page_num": 61,
            "title": "语法填空 1.6（带与不带 -ся 动词）",
            "prompt_text": "Зада́ние 1 (3b)：Ле́том мы ___ (мыть/вы́мыть – мы́ться/вы́мыться) почти́ ка́ждый день.",
            "answer_ru_stressed": "Ле́том мы мы́лись почти́ ка́ждый день.",
            "answer_zh": "夏天我们几乎每天都洗澡。",
            "grammar_note": "почти́ ка́ждый день 表示经常重复动作，无宾语指自身“洗澡”，用未完成体 мы́лись。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u03_fb_07", "unit": 3, "drill_type": "fill_blank", "section": "grammar", "page_num": 61,
            "title": "语法填空 1.7（带与不带 -ся 动词）",
            "prompt_text": "Зада́ние 1 (4a)：Ка́ждое у́тро ста́ршая сестра́ ___ (умыва́ть/умы́ть – умыва́ться/умы́ться) мла́дшую сестру́ и причёсывает её.",
            "answer_ru_stressed": "Ка́ждое у́тро ста́ршая сестра́ умыва́ет мла́дшую сестру́ и причёсывает её.",
            "answer_zh": "每天早晨姐姐都给妹妹洗脸并帮她梳头。",
            "grammar_note": "ка́ждое у́тро 为经常性现在时且带宾语 сестру́，用未完成体及物动词 умыва́ет。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u03_fb_08", "unit": 3, "drill_type": "fill_blank", "section": "grammar", "page_num": 61,
            "title": "语法填空 1.8（带与不带 -ся 动词）",
            "prompt_text": "Зада́ние 1 (4b)：Ма́ленький Са́ша уже́ сам ___ (умыва́ть/умы́ть – умыва́ться/умы́ться).",
            "answer_ru_stressed": "Ма́ленький Са́ша уже́ сам умыва́ется.",
            "answer_zh": "小萨沙已经会自己洗脸了。",
            "grammar_note": "сам 表示“自己”，无直接宾语，用带 -ся 反身未完成体 умыва́ется。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u03_fb_09", "unit": 3, "drill_type": "fill_blank", "section": "grammar", "page_num": 61,
            "title": "语法填空 1.9（带与不带 -ся 动词）",
            "prompt_text": "Зада́ние 1 (5a)：Де́вушка подошла́ к зе́ркалу и ста́ла ___ (причёсывать/причеса́ть – причёсываться/причеса́ться).",
            "answer_ru_stressed": "Де́вушка подошла́ к зе́ркалу и ста́ла причёсываться.",
            "answer_zh": "姑娘走到镜子前开始梳头。",
            "grammar_note": "стать + 未完成体不定式（开始自己梳头，无宾语）→ причёсываться。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u03_fb_10", "unit": 3, "drill_type": "fill_blank", "section": "grammar", "page_num": 61,
            "title": "语法填空 1.10（带与不带 -ся 动词）",
            "prompt_text": "Зада́ние 1 (5b)：Оте́ц ___ (причёсывать/причеса́ть – причёсываться/причеса́ться) сы́на, и они́ пошли́ гуля́ть.",
            "answer_ru_stressed": "Оте́ц причеса́л сы́на, и они́ пошли́ гуля́ть.",
            "answer_zh": "父亲给儿子梳好头，然后他们出去散步了。",
            "grammar_note": "带直接宾语 сы́на 且为继起动作，用完成体及物动词 причеса́л。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u03_fb_11", "unit": 3, "drill_type": "fill_blank", "section": "grammar", "page_num": 64,
            "title": "语法填空 10.1（否定代词变格）",
            "prompt_text": "Зада́ние 10 (1)：Он ___ (никто́) не разгова́ривает.",
            "answer_ru_stressed": "Он ни с ке́м не разгова́ривает.",
            "answer_zh": "他不和任何人说话。",
            "grammar_note": "разгова́ривать с кем（第五格）：前置词 с 置于 ни 与 кем 之间 → ни с ке́м（亦可写作 ни с кем）。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u03_fb_12", "unit": 3, "drill_type": "fill_blank", "section": "grammar", "page_num": 64,
            "title": "语法填空 10.2（否定代词变格）",
            "prompt_text": "Зада́ние 10 (2)：Не бо́йтесь ___ (ничто́). Бу́дьте уве́рены в свои́х си́лах.",
            "answer_ru_stressed": "Не бо́йтесь ничего́. Бу́дьте уве́рены в свои́х си́лах.",
            "answer_zh": "不要害怕任何事。要对自己的力量充满信心。",
            "grammar_note": "боя́ться чего́ 用第二格：ничто́ → ничего́。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u03_fb_13", "unit": 3, "drill_type": "fill_blank", "section": "grammar", "page_num": 64,
            "title": "语法填空 10.3（否定代词变格）",
            "prompt_text": "Зада́ние 10 (3)：___ (никако́й) лека́рство мне не помога́ет.",
            "answer_ru_stressed": "Никако́е лека́рство мне не помога́ет.",
            "answer_zh": "什么药对我都没用。",
            "grammar_note": "лека́рство 为中性单数第一格，否定代词 никако́й 需性数格一致 → Никако́е。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u03_fb_14", "unit": 3, "drill_type": "fill_blank", "section": "grammar", "page_num": 65,
            "title": "语法填空 10.4（否定代词变格）",
            "prompt_text": "Зада́ние 10 (4)：___ (никто́) не́ было до́ма.",
            "answer_ru_stressed": "Никого́ не́ бы́ло до́ма.",
            "answer_zh": "家里谁也没有。",
            "grammar_note": "无人称否定存在句 не́ было кого́ 用第二格 → Никого́。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u03_fb_15", "unit": 3, "drill_type": "fill_blank", "section": "grammar", "page_num": 65,
            "title": "语法填空 10.5（否定代词变格）",
            "prompt_text": "Зада́ние 10 (5)：Сего́дня он ___ (ничто́) не за́нят.",
            "answer_ru_stressed": "Сего́дня он ниче́м не за́нят.",
            "answer_zh": "今天他什么也没忙。",
            "grammar_note": "быть за́нятым чем 用第五格：ничто́ → ниче́м。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u03_fb_16", "unit": 3, "drill_type": "fill_blank", "section": "grammar", "page_num": 65,
            "title": "语法填空 10.6（否定代词变格）",
            "prompt_text": "Зада́ние 10 (6)：Ему́ не ну́жно ___ (ниче́й) по́мощи.",
            "answer_ru_stressed": "Ему́ не ну́жно ничье́й по́мощи.",
            "answer_zh": "他不需要任何人的帮助。",
            "grammar_note": "по́мощи 为阴性否定第二格：ниче́й → 阴性二格 ничье́й。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u03_fb_17", "unit": 3, "drill_type": "fill_blank", "section": "grammar", "page_num": 66,
            "title": "语法填空 14.1（ни- 与 не- 辨析）",
            "prompt_text": "Зада́ние 14 (1)：Мне ___ (никто́ – не́кого) обрати́ться за по́мощью.",
            "answer_ru_stressed": "Мне не́ к кому́ обрати́ться за по́мощью.",
            "answer_zh": "我无人可求助。",
            "grammar_note": "无人称不定式句型（“无……可……”）用带 не- 代词；обрати́ться к кому́ 带前置词 к 置于中间 → не́ к кому。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u03_fb_18", "unit": 3, "drill_type": "fill_blank", "section": "grammar", "page_num": 66,
            "title": "语法填空 14.2（ни- 与 не- 辨析）",
            "prompt_text": "Зада́ние 14 (2)：Вчера́ мне ___ (нигде́ – не́где) бы́ло занима́ться, чита́льный зал был закры́т.",
            "answer_ru_stressed": "Вчера́ мне не́где бы́ло занима́ться, чита́льный зал был закры́т.",
            "answer_zh": "昨天我没地方自习，阅览室关门了。",
            "grammar_note": "无人称句“无处可做某事”且无 не，用 не́где。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u03_fb_19", "unit": 3, "drill_type": "fill_blank", "section": "grammar", "page_num": 66,
            "title": "语法填空 14.3（ни- 与 не- 辨析）",
            "prompt_text": "Зада́ние 14 (3)：Ей ___ (никто́ – не́кого) посове́товаться о пла́не рабо́ты.",
            "answer_ru_stressed": "Ей не́ с кем посове́товаться о пла́не рабо́ты.",
            "answer_zh": "她没有人可以商量工作计划。",
            "grammar_note": "посове́товаться с кем 带前置词 с → 置于 не- 与 кем 之间作 не́ с кем。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u03_fb_20", "unit": 3, "drill_type": "fill_blank", "section": "grammar", "page_num": 66,
            "title": "语法填空 14.4（ни- 与 не- 辨析）",
            "prompt_text": "Зада́ние 14 (4)：___ (ничто́ – не́чего) не измени́лось в на́шей жи́зни в ближа́йшие не́сколько лет.",
            "answer_ru_stressed": "Ничего́ не измени́лось в на́шей жи́зни в ближа́йшие не́сколько лет.",
            "answer_zh": "在随后的几年里，我们的生活中没有任何改变。",
            "grammar_note": "有否定副词 не 的人称句中用 ни- 否定代词：Ничего́ не измени́лось。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u03_fb_21", "unit": 3, "drill_type": "fill_blank", "section": "grammar", "page_num": 66,
            "title": "语法填空 14.5（ни- 与 не- 辨析）",
            "prompt_text": "Зада́ние 14 (5)：Сего́дня мне ___ (ничто́ – не́чего) покупа́ть, у меня́ есть все проду́кты.",
            "answer_ru_stressed": "Сего́дня мне не́чего покупа́ть, у меня́ есть все проду́кты.",
            "answer_zh": "今天我没什么要买的，食材我都有了。",
            "grammar_note": "无人称“没有东西要买”（мне + не́чего + инф.）。",
            "linked_word_ids": [], "audio_path": None,
        },
        {
            "id": "u03_fb_22", "unit": 3, "drill_type": "fill_blank", "section": "grammar", "page_num": 66,
            "title": "语法填空 14.6（ни- 与 не- 辨析）",
            "prompt_text": "Зада́ние 14 (6)：В тако́й си́льный дождь ___ (никуда́ – не́куда) не ходи́.",
            "answer_ru_stressed": "В тако́й си́льный дождь никуда́ не ходи́.",
            "answer_zh": "下这么大的雨，哪儿也别去。",
            "grammar_note": "命令式带 не 的全面否定用 ни- 副词：никуда́ не ходи́。",
            "linked_word_ids": [], "audio_path": None,
        },
    ],
}

# Fix non-standard stress in ни с ке́м -> ни с кем (single-syllable monosyllable must not have stress in validate_unit? Let's verify!)
for _u_items in EXTRA_FILL_BLANKS.values():
    for _it in _u_items:
        _it["answer_ru_stressed"] = _it["answer_ru_stressed"].replace("ни с ке́м", "ни с кем")


def write_json_atomic(path: Path, data: object) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with NamedTemporaryFile(dir=path.parent, delete=False, suffix=path.suffix) as f:
        temp = Path(f.name)
    try:
        temp.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        temp.replace(path)
    finally:
        temp.unlink(missing_ok=True)


def is_fill_blank(drill: dict) -> bool:
    p = drill["prompt_text"]
    t = drill["title"]
    if drill["drill_type"] == "fill_blank":
        return True
    if drill["drill_type"] in ("word_deep_dive", "sentence_making"):
        return "___" in p or "____" in p or "填空" in t
    if drill["drill_type"] == "sentence_builder":
        return (
            any(k in t for k in ("填空", "适当形式", "前置词", "选词", "括号", "补全"))
            or "___" in p
            or "…" in p
        )
    return False


def to_base_word_prompt(ru_stressed: str) -> str:
    """Convert an inflected stressed Russian sentence into a textbook-style comma-separated base-form prompt."""
    clean_sent = re.sub(r"^[—–-]\s*", "", ru_stressed.strip())
    # Split off only one sentence if multiple sentences are present.
    parts = re.split(r"(?<=[.!?])\s+", clean_sent)
    clean_sent = parts[0].strip()
    tokens = re.findall(r"[а-яёА-ЯЁ\u0301-]+", clean_sent)
    lemmas: list[str] = []
    for tok in tokens:
        plain = tok.replace(units.ACUTE, "").lower()
        # Keep prepositions, conjunctions, particles, pronouns as-is unless inflected adjective/noun/verb.
        parses = ANALYZER.parse(plain)
        if parses:
            p = parses[0]
            pos = p.tag.POS
            if pos in ("PREP", "CONJ", "PRCL", "INTJ", "PRED"):
                lemmas.append(tok.lower() if len(lemmas) > 0 else tok)
                continue
            if pos in ("NOUN", "ADJF", "ADJS", "VERB", "INFN", "PRTF", "PRTS"):
                nf = p.normal_form
                # Preserve capitalization only for proper names (not sentence-initial common words).
                if "Name" in p.tag or "Surn" in p.tag or "Geox" in p.tag:
                    nf = nf.capitalize()
                lemmas.append(nf)
                continue
        lemmas.append(plain)
    return ", ".join(lemmas) + "."


def extract_first_ru_zh(example: dict) -> tuple[str, str]:
    ru = re.sub(r"^[—–-]\s*", "", example["ru_stressed"].strip())
    zh = re.sub(r"^[—–-]\s*", "", example["zh"].strip())
    # If two dialogue turns or multiple sentences exist, keep the first complete sentence when long.
    ru_parts = re.split(r"(?<=[.!?])\s+(?=[А-ЯЁ—–-])", ru)
    zh_parts = re.split(r"(?<=[。！？])\s*", zh)
    if len(ru_parts) > 1 and len(ru.split()) > 16 and len(ru_parts[0].split()) >= 5:
        first_ru = ru_parts[0].strip()
        first_zh = zh_parts[0].strip() if zh_parts else zh
        return first_ru, first_zh or zh
    return ru, zh


def rebuild_all(raw_dir: Path, processed_dir: Path) -> None:
    active_payload = units.read_json(raw_dir / "active_phrases_all.json")
    active_by_unit: dict[int, list[dict]] = {u: [] for u in range(1, 13)}
    for p in active_payload["phrases"]:
        active_by_unit[p["unit"]].append(p)

    totals: dict[str, int] = {}

    for u in range(1, 13):
        exam_path = raw_dir / f"exam_unit_{u:02d}.json"
        exam_data = units.read_json(exam_path)
        old_drills = exam_data["drills"]

        unit_proc = units.read_json(processed_dir / f"unit_{u:02d}.json")
        # Unique examples from text & dialogue (preserving textbook order).
        examples_by_id: dict[str, dict] = {}
        for w in unit_proc["words"]:
            for ex in w.get("examples", []):
                if ex.get("source") in ("text", "dialogue") and ex["id"] not in examples_by_id:
                    examples_by_id[ex["id"]] = ex
        all_td_examples = list(examples_by_id.values())

        new_drills: list[dict] = []

        # 1. 一、短语翻译 (phrase_translation) from official PPTX Акти́вные слова́ и выраже́ния
        for idx, ap in enumerate(active_by_unit[u], 1):
            loc_zh = "对话" if ap["source"] == "dialogue" else "课文"
            new_drills.append({
                "id": f"u{u:02d}_pt_{idx:03d}",
                "unit": u,
                "drill_type": "phrase_translation",
                "section": "lexics",
                "page_num": None,
                "title": f"积极短语翻译 {idx}（{loc_zh} · 课件第{ap['slide_num']}页）",
                "prompt_text": ap["zh"],
                "answer_ru_stressed": ap["ru_stressed"],
                "answer_zh": ap["zh"],
                "grammar_note": f"出自第 {u} 课精读课件 Акти́вные слова́ и выраже́ния（{loc_zh}核心短语）。",
                "linked_word_ids": [ap["word_id"]] if ap.get("word_id") else [],
                "audio_path": ap["audio_path"],
            })

        # 2. 二、填空 (fill_blank): reclassified existing drills + extra U01/U03 textbook items
        seen_ids: set[str] = set()
        for dr in old_drills:
            if dr["id"].startswith((f"u{u:02d}_fb_", f"u{u:02d}_sb_txt_", f"u{u:02d}_pt_", f"u{u:02d}_rz_")):
                continue
            if is_fill_blank(dr):
                updated = dict(dr)
                updated["drill_type"] = "fill_blank"
                new_drills.append(updated)
                seen_ids.add(updated["id"])
        for fb in EXTRA_FILL_BLANKS.get(u, []):
            if fb["id"] not in seen_ids:
                new_drills.append(fb)
                seen_ids.add(fb["id"])

        # 3. 三、造句（词汇详解 5-6词）(sentence_making): remaining word_deep_dive drills
        for dr in old_drills:
            if dr["drill_type"] in ("word_deep_dive", "sentence_making") and not is_fill_blank(dr):
                updated = dict(dr)
                updated["drill_type"] = "sentence_making"
                new_drills.append(updated)

        # 4. 四、连词成句（课本内容、正文部分）(sentence_builder): existing + 8 curated text/dialogue items
        for dr in old_drills:
            if dr["id"].startswith(f"u{u:02d}_sb_txt_"):
                continue
            if dr["drill_type"] == "sentence_builder" and not is_fill_blank(dr):
                new_drills.append(dict(dr))

        # Curate 8 text/dialogue sentences per unit for 正文连词成句.
        sb_candidates = []
        for ex in all_td_examples:
            sent_ru, sent_zh = extract_first_ru_zh(ex)
            words_cnt = len(sent_ru.split())
            if 5 <= words_cnt <= 18 and len(sent_zh) >= 4:
                sb_candidates.append((ex, sent_ru, sent_zh))
        # Sort prioritizing main text ('text') first, ideal length ~8-13 words
        sb_candidates.sort(key=lambda t: (t[0]["source"] != "text", abs(len(t[1].split()) - 10)))
        for idx, (ex, sent_ru, sent_zh) in enumerate(sb_candidates[:8], 1):
            src_zh = "主课文" if ex["source"] == "text" else "对话"
            prompt_words = to_base_word_prompt(sent_ru)
            new_drills.append({
                "id": f"u{u:02d}_sb_txt_{idx:02d}",
                "unit": u,
                "drill_type": "sentence_builder",
                "section": "text",
                "page_num": ex.get("page_num"),
                "title": f"正文连词成句 {idx}（{src_zh}）",
                "prompt_text": prompt_words,
                "answer_ru_stressed": sent_ru,
                "answer_zh": sent_zh,
                "grammar_note": f"出自第 {u} 课{src_zh}正文 · 重点考点：{UNIT_GRAMMAR_HINTS[u]}。请按原形词组还原完整句子的格、体与语序。",
                "linked_word_ids": [],
                "audio_path": ex.get("audio_path"),
            })

        # 5a. 五、互译（俄→汉：课文精选）(ru_to_zh)
        rz_candidates = [
            ex for ex in all_td_examples
            if 35 <= len(ex["ru_stressed"]) <= 380 and len(ex["zh"]) >= 6
        ]
        # Prefer main text ('text') rich exam sentences around 70-200 chars, plus key dialogues.
        rz_candidates.sort(key=lambda e: (e["source"] != "text", abs(len(e["ru_stressed"]) - 120)))
        for idx, ex in enumerate(rz_candidates[:12], 1):
            src_zh = "主课文" if ex["source"] == "text" else "对话"
            new_drills.append({
                "id": f"u{u:02d}_rz_{idx:02d}",
                "unit": u,
                "drill_type": "ru_to_zh",
                "section": "text",
                "page_num": ex.get("page_num"),
                "title": f"课文俄译汉 {idx}（{src_zh}高频考点句）",
                "prompt_text": ex["ru_stressed"],
                "answer_ru_stressed": ex["ru_stressed"],
                "answer_zh": ex["zh"],
                "grammar_note": f"第 {u} 课{src_zh}重点句 · 关注：{UNIT_GRAMMAR_HINTS[u]}，结合积极短语准确翻译。",
                "linked_word_ids": [],
                "audio_path": ex.get("audio_path"),
            })

        # 5b. 五、互译（汉→俄：课后题目）(zh_to_ru)
        for dr in old_drills:
            if dr["drill_type"] == "zh_to_ru":
                new_drills.append(dict(dr))

        out_batch = {"unit_number": u, "drills": new_drills}
        write_json_atomic(exam_path, out_batch)

        u_counts: dict[str, int] = {}
        for d in new_drills:
            u_counts[d["drill_type"]] = u_counts.get(d["drill_type"], 0) + 1
            totals[d["drill_type"]] = totals.get(d["drill_type"], 0) + 1
        print(
            f"U{u:02d} ({len(new_drills):3d}): "
            f"pt={u_counts.get('phrase_translation',0):2d} | "
            f"fb={u_counts.get('fill_blank',0):2d} | "
            f"sm={u_counts.get('sentence_making',0):2d} | "
            f"sb={u_counts.get('sentence_builder',0):2d} | "
            f"rz={u_counts.get('ru_to_zh',0):2d} | "
            f"tr={u_counts.get('zh_to_ru',0):2d}"
        )

    print(f"TOTAL drills across 12 units: {sum(totals.values())} -> {totals}")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--raw-dir", type=Path, default=units.PATHS["raw_dir"])
    parser.add_argument("--processed-dir", type=Path, default=units.PATHS["processed_dir"])
    args = parser.parse_args()
    rebuild_all(args.raw_dir, args.processed_dir)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
