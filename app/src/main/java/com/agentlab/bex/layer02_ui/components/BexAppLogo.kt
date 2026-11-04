package com.agentlab.bex.layer02_ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import com.agentlab.bex.R

/** 软件 Logo 使用启动图同源素材，背景保持品牌原色，在深浅主题下均可辨识。 */
@Composable
fun BexAppLogo(modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null,
        modifier = modifier.size(BexStyle.brandLogo).clip(BexShapes.circle)
            .background(colorResource(R.color.ic_launcher_background)))
}
