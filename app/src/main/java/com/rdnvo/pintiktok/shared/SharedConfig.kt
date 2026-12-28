package com.rdnvo.pintiktok.shared

import org.json.JSONObject

data class ProductConfig(
    val selectionMode: String = "ordinal",
    val productIndex: Int = 1,
    val identityLock: Boolean = true,
    val identityFingerprint: String? = null
)

data class ScheduleConfig(
    val pinSeconds: Int = 20,
    val unpinWaitSeconds: Int = 2
)

data class SafetyConfig(
    val dryRun: Boolean = true,
    val verifyBeforeAction: Boolean = true,
    val verifyAfterAction: Boolean = true,
    val pauseOnCaptcha: Boolean = true,
    val stopOnUiChange: Boolean = true
)

data class SharedConfig(
    val profileName: String = "Pintiktok LIVE",
    val product: ProductConfig = ProductConfig(),
    val schedule: ScheduleConfig = ScheduleConfig(),
    val safety: SafetyConfig = SafetyConfig(),
    val revision: Int = 1
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("profileName", profileName)
        put("revision", revision)
        put("product", JSONObject().apply {
            put("selectionMode", product.selectionMode)
            put("productIndex", product.productIndex)
            put("identityLock", product.identityLock)
            put("identityFingerprint", product.identityFingerprint)
        })
        put("schedule", JSONObject().apply {
            put("pinSeconds", schedule.pinSeconds)
            put("unpinWaitSeconds", schedule.unpinWaitSeconds)
        })
        put("safety", JSONObject().apply {
            put("dryRun", safety.dryRun)
            put("verifyBeforeAction", safety.verifyBeforeAction)
            put("verifyAfterAction", safety.verifyAfterAction)
            put("pauseOnCaptcha", safety.pauseOnCaptcha)
            put("stopOnUiChange", safety.stopOnUiChange)
        })
    }

    companion object {
        fun fromJson(json: JSONObject): SharedConfig {
            val p = json.optJSONObject("product") ?: JSONObject()
            val t = json.optJSONObject("schedule") ?: JSONObject()
            val s = json.optJSONObject("safety") ?: JSONObject()
            return SharedConfig(
                profileName = json.optString("profileName", "Pintiktok LIVE"),
                revision = json.optInt("revision", 1),
                product = ProductConfig(
                    selectionMode = p.optString("selectionMode", "ordinal"),
                    productIndex = p.optInt("productIndex", 1).coerceIn(1, 50),
                    identityLock = p.optBoolean("identityLock", true),
                    identityFingerprint = p.optString("identityFingerprint").takeIf { it.isNotBlank() && it != "null" }
                ),
                schedule = ScheduleConfig(
                    pinSeconds = t.optInt("pinSeconds", 20).coerceIn(3, 3600),
                    unpinWaitSeconds = t.optInt("unpinWaitSeconds", 2).coerceIn(1, 300)
                ),
                safety = SafetyConfig(
                    dryRun = s.optBoolean("dryRun", true),
                    verifyBeforeAction = s.optBoolean("verifyBeforeAction", true),
                    verifyAfterAction = s.optBoolean("verifyAfterAction", true),
                    pauseOnCaptcha = s.optBoolean("pauseOnCaptcha", true),
                    stopOnUiChange = s.optBoolean("stopOnUiChange", true)
                )
            )
        }
    }
}
