package com.example.fgoscanner.data

/**
 * 一个可刷取的关卡。dropRates 里的数值是"相对掉率权重"：
 * 没有真实掉率数据时按 1.0 处理；用户可按实际掉率手工修正。
 */
data class FarmNode(
    val id: String,
    val name: String,
    val group: GroupKey?,
    val materialIds: List<String>,
    val apCost: Int = 40,
    val dropRates: Map<String, Double> = emptyMap(),
    /** 首次安装时的默认勾选状态；用户改动后会写入偏好并长期跟随其选择。 */
    val defaultEnabled: Boolean = true
) {
    fun rateOf(materialId: String): Double = dropRates[materialId] ?: 1.0
}

object FarmNodes {
    private val NODE_NAMES = mapOf(
        GroupKey.SABER to "剑本",
        GroupKey.ARCHER to "弓本",
        GroupKey.LANCER to "枪本",
        GroupKey.RIDER to "骑本",
        GroupKey.CASTER to "术本",
        GroupKey.ASSASSIN to "杀本",
        GroupKey.BERSERKER to "狂本",
        GroupKey.EXTRA to "Extra 本"
    )

    /** 每个分组默认生成一个节点；设置里的勾选框只影响这里。 */
    val ALL: List<FarmNode> = GroupKey.values().map { key ->
        FarmNode(
            id = "daily_${key.name.lowercase()}",
            name = NODE_NAMES[key] ?: key.label,
            group = key,
            materialIds = Materials.BY_GROUP[key].orEmpty().map { it.id },
            // Extra 本默认关闭；其余本默认开启。
            defaultEnabled = key != GroupKey.EXTRA
        )
    }

    val BY_ID: Map<String, FarmNode> = ALL.associateBy { it.id }
}
