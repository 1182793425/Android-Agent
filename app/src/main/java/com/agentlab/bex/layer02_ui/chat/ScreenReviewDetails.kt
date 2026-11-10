package com.agentlab.bex.layer02_ui.chat

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 只展示已提交请求的原图和模型实际返回，不把工具受理伪装成视觉识别成功。 */
@Composable
internal fun ScreenReviewDetails(operation: String?, callId: String?, message: ChatMessage?) {
    if (operation in setOf("observe_screen", "wait_for_screen", "set_screen_text"))
        BexText(stringResource(R.string.screen_review_tree), style = BexTheme.caption)
    val review = message?.visionReviews?.lastOrNull { it.callId == callId }
    if (operation != "capture_screen" && review == null) return
    BexText(stringResource(R.string.screen_review_image), style = BexTheme.caption)
    val images by VisionReviewCache.images.collectAsState()
    val frame = review?.let { images[it.imageKey] }
    val bitmap by produceState<android.graphics.Bitmap?>(null, frame) {
        value = frame?.let { withContext(Dispatchers.Default) {
            runCatching {
                val bytes = Base64.decode(it.base64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()
        } }
    }
    frame?.let { BexText(it.description, style = BexTheme.caption) }
    bitmap?.let { Image(it.asImageBitmap(), stringResource(R.string.screen_review_image),
        Modifier.fillMaxWidth().heightIn(max = BexStyle.contentMax), contentScale = ContentScale.Fit) }
    if (frame == null) BexText(stringResource(R.string.screen_review_image_unavailable), style = BexTheme.caption)
    if (review != null) {
        BexText(stringResource(R.string.screen_review_reply), style = BexTheme.caption)
        SelectionContainer { BexText(review.response.ifBlank { stringResource(R.string.screen_review_reply_pending) }, style = BexTheme.caption) }
        review.failure?.let { BexText(it, style = BexTheme.caption, color = BexTheme.colors.error) }
    }
}
