package com.example.fgoscanner.data

/** 分组键，label 直接用于界面与报告展示。 */
enum class GroupKey(val label: String) {
    SABER("剑"),
    ARCHER("弓"),
    LANCER("枪"),
    RIDER("骑"),
    CASTER("术"),
    ASSASSIN("杀"),
    BERSERKER("狂"),
    EXTRA("Extra")
}

data class Material(
    val id: String,
    val name: String,
    val group: GroupKey
)

/**
 * 材料主数据。id 同时作为 assets/icons/<id>.png 的文件名，
 * 以及 JSON 快照中的稳定键，创建后不要随意修改。
 * name 一律使用游戏内显示的素材名称，不使用社区简称。
 */
object Materials {
    val ALL: List<Material> = listOf(
        // 狂
        Material("bs_genesis_hair", "起源的胎毛", GroupKey.BERSERKER),
        Material("bs_spirit_root", "精灵根", GroupKey.BERSERKER),
        Material("bs_eternal_ice", "永远结冰", GroupKey.BERSERKER),
        Material("bs_homunculus", "人工生命体幼体", GroupKey.BERSERKER),
        Material("bs_shock_powder", "振荡火药", GroupKey.BERSERKER),
        Material("bs_evil_bone", "凶骨", GroupKey.BERSERKER),
        // 骑
        Material("rd_ghost_lantern", "鬼炎鬼灯", GroupKey.RIDER),
        Material("rd_colt_horn", "战马的幼角", GroupKey.RIDER),
        Material("rd_aurora_steel", "极光之钢", GroupKey.RIDER),
        Material("rd_giant_ring", "巨人的戒指", GroupKey.RIDER),
        Material("rd_lantern", "鬼魂提灯", GroupKey.RIDER),
        Material("rd_ceremonial_sword", "黄昏的仪式剑", GroupKey.RIDER),
        // 术
        Material("ca_dawn_furnace_core", "晓光炉心", GroupKey.CASTER),
        Material("ca_scarab", "智慧之圣甲虫像", GroupKey.CASTER),
        Material("ca_cosmic_cube", "宇宙立方形", GroupKey.CASTER),
        Material("ca_ancient_bell", "闲古铃", GroupKey.CASTER),
        Material("ca_pages", "禁断书页", GroupKey.CASTER),
        Material("ca_deadly_poison_needle", "万死的毒针", GroupKey.CASTER),
        // 杀
        Material("as_truth_egg", "真理之卵", GroupKey.ASSASSIN),
        Material("as_sealing_lamp", "封魔之灯", GroupKey.ASSASSIN),
        Material("as_sin_arrow", "祸罪之箭头", GroupKey.ASSASSIN),
        Material("as_serpent_jewel", "蛇之宝玉", GroupKey.ASSASSIN),
        Material("as_madness_remains", "疯狂的残渣", GroupKey.ASSASSIN),
        Material("as_never_forget_ash", "不忘之灰", GroupKey.ASSASSIN),
        // 弓
        Material("ar_eternal_fruit", "悠久果实", GroupKey.ARCHER),
        Material("ar_sparkling_shard", "煌星碎片", GroupKey.ARCHER),
        Material("ar_rainbow_thread", "虹之线球", GroupKey.ARCHER),
        Material("ar_divine_pulse", "神脉灵子", GroupKey.ARCHER),
        Material("ar_silver_crown", "光银之冠", GroupKey.ARCHER),
        Material("ar_magic_marrow", "魔术髓液", GroupKey.ARCHER),
        // 剑
        Material("sa_moonlight_core", "月光核", GroupKey.SABER),
        Material("sa_blood_tear_stone", "血之泪石", GroupKey.SABER),
        Material("sa_dream_scale", "梦幻的鳞粉", GroupKey.SABER),
        Material("sa_knight_medal", "大骑士勋章", GroupKey.SABER),
        Material("sa_meteor_hoof", "陨蹄铁", GroupKey.SABER),
        Material("sa_absolution_bell", "赦免的小钟", GroupKey.SABER),
        // 枪
        Material("ln_fate_water", "天命圣水", GroupKey.LANCER),
        Material("ln_black_beast_fat", "黑兽脂", GroupKey.LANCER),
        Material("ln_sun_skin", "太阳皮", GroupKey.LANCER),
        Material("ln_phoenix_feather", "凤凰羽毛", GroupKey.LANCER),
        Material("ln_world_tree_seed", "世界树之种", GroupKey.LANCER),
        Material("ln_obsidian_blade", "黑曜锐刃", GroupKey.LANCER),
        // Extra
        Material("ex_golden_cauldron", "黄金釜", GroupKey.EXTRA),
        Material("ex_chaos_claw", "混沌之爪", GroupKey.EXTRA),
        Material("ex_divine_lens", "神彩透镜", GroupKey.EXTRA),
        Material("ex_final_flower", "终之花", GroupKey.EXTRA),
        Material("ex_aether_light", "以太收光体", GroupKey.EXTRA),
        Material("ex_black_ash", "虚影之尘", GroupKey.EXTRA)
    )

    val BY_ID: Map<String, Material> = ALL.associateBy { it.id }

    /** OCR 读到的游戏内素材名称 → 素材。 */
    val BY_NAME: Map<String, Material> = ALL.associateBy { it.name }

    val BY_GROUP: Map<GroupKey, List<Material>> = ALL.groupBy { it.group }

    /** 所有素材共用一个期望值，默认 300。 */
    const val DEFAULT_TARGET = 300
}
