package com.agentlab.bex.layer02_ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.agentlab.bex.R
import java.util.Locale

@Immutable
data class ModelLogo(val key: String, val name: String, @param:DrawableRes val image: Int)

/** 预制图标与显示匹配集中管理；品牌识别只影响图片，不影响协议、名称或请求。 */
object ModelLogos {
    val presets = listOf(
        ModelLogo("openai", "OpenAI", R.drawable.provider_logo_openai),
        ModelLogo("anthropic", "Anthropic", R.drawable.provider_logo_anthropic),
        ModelLogo("claude", "Claude", R.drawable.model_logo_claude),
        ModelLogo("deepseek", "DeepSeek", R.drawable.provider_logo_deepseek),
        ModelLogo("qwen", "Qwen", R.drawable.model_logo_qwen),
        ModelLogo("bailian", "Bailian", R.drawable.provider_logo_bailian),
        ModelLogo("gemini", "Gemini", R.drawable.model_logo_gemini),
        ModelLogo("gemma", "Gemma", R.drawable.model_logo_gemma),
        ModelLogo("grok", "Grok", R.drawable.model_logo_grok),
        ModelLogo("kimi", "Kimi", R.drawable.provider_logo_kimi),
        ModelLogo("glm", "GLM", R.drawable.model_logo_chatglm),
        ModelLogo("zai", "Z.ai", R.drawable.model_logo_zai),
        ModelLogo("doubao", "Doubao", R.drawable.model_logo_doubao),
        ModelLogo("hunyuan", "Hunyuan", R.drawable.model_logo_hunyuan),
        ModelLogo("llama", "Meta / Llama", R.drawable.model_logo_meta),
        ModelLogo("mistral", "Mistral", R.drawable.model_logo_mistral),
        ModelLogo("minimax", "MiniMax", R.drawable.provider_logo_minimax),
        ModelLogo("mimo", "MiMo", R.drawable.provider_logo_mimo),
        ModelLogo("yi", "Yi", R.drawable.model_logo_yi),
        ModelLogo("stepfun", "StepFun", R.drawable.provider_logo_stepfun),
        ModelLogo("openrouter", "OpenRouter", R.drawable.provider_logo_openrouter),
        ModelLogo("siliconflow", "SiliconFlow", R.drawable.provider_logo_siliconflow),
    )
    private val byKey = presets.associateBy { it.key }
    private val openAiReasoning = Regex("^o\\d+($|[-.])")
    private val stepFamily = Regex("^step[-0-9]")
    private val providerAliases = mapOf("dashscope" to "bailian", "google" to "gemini", "xai" to "grok",
        "moonshot" to "kimi", "zhipu" to "glm", "zhipuai" to "glm", "z.ai" to "zai", "z-ai" to "zai",
        "meta" to "llama", "mistralai" to "mistral", "step" to "stepfun")

    fun validKey(key: String): Boolean = key.isEmpty() || key == "generic" || key in byKey

    @DrawableRes
    fun resolve(providerId: String, modelId: String = "", logoKey: String = ""): Int? {
        if (logoKey == "generic") return null
        byKey[logoKey]?.let { return it.image }
        // 模型名称优先于服务名称，例如 OpenRouter 上的 Claude 仍显示 Claude 图标。
        val model = modelId.trim().lowercase(Locale.ROOT).substringAfterLast('/')
        val family = when {
            model.startsWith("deepseek") -> "deepseek"
            model.startsWith("claude") -> "claude"
            model.startsWith("qwen") || model.startsWith("qwq") || model.startsWith("qvq") -> "qwen"
            model.startsWith("gemini") -> "gemini"
            model.startsWith("gemma") -> "gemma"
            model.startsWith("grok") -> "grok"
            model.startsWith("kimi") || model.startsWith("moonshot") -> "kimi"
            model.startsWith("glm-") || model.startsWith("glm4") || model.startsWith("glm5") || model.startsWith("chatglm") -> "glm"
            model.startsWith("doubao") -> "doubao"
            model.startsWith("hunyuan") -> "hunyuan"
            model.startsWith("llama") -> "llama"
            model.startsWith("mistral") || model.startsWith("mixtral") || model.startsWith("codestral") || model.startsWith("devstral") -> "mistral"
            model.startsWith("minimax") || model.startsWith("abab") -> "minimax"
            model.startsWith("mimo") -> "mimo"
            model.startsWith("yi-") -> "yi"
            stepFamily.containsMatchIn(model) || model.startsWith("stepfun") -> "stepfun"
            model.startsWith("gpt-") || model.startsWith("chatgpt-") || openAiReasoning.containsMatchIn(model) -> "openai"
            else -> null
        }
        family?.let { return byKey[it]?.image }
        val provider = providerId.trim().lowercase(Locale.ROOT)
        return byKey[providerAliases[provider] ?: provider]?.image
    }
}

/** Logo 保留原色并铺满圆形裁剪区域；按钮填满容器，列表沿用图标尺寸。 */
@Composable
fun BexLogoImage(@DrawableRes resource: Int, modifier: Modifier = Modifier, fillContainer: Boolean = false) {
    if (resource == R.drawable.ic_model) BexIcon(resource, null, modifier)
    else Image(painterResource(resource), contentDescription = null,
        modifier = modifier.then(if (fillContainer) Modifier.fillMaxSize() else Modifier.size(BexStyle.icon))
            .clip(BexShapes.circle), contentScale = ContentScale.Crop, alignment = Alignment.Center)
}

@Composable
fun BexModelLogo(providerId: String, modelId: String = "", logoKey: String = "", modifier: Modifier = Modifier,
    fillContainer: Boolean = false) {
    BexLogoImage(ModelLogos.resolve(providerId, modelId, logoKey) ?: R.drawable.ic_model, modifier, fillContainer)
}
