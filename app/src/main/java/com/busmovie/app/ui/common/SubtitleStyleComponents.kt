package com.busmovie.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.busmovie.app.core.data.local.SubtitleEdgeStyle
import com.busmovie.app.core.data.local.SubtitleStylePreferences
import com.busmovie.app.core.data.local.SubtitleVerticalPosition
import com.busmovie.app.ui.theme.BusMovieColors

@Composable
fun SubtitlePreviewBox(
    style: SubtitleStylePreferences,
    modifier: Modifier = Modifier,
    height: Dp = 92.dp,
    sampleText: String = "Xin chào! Đây là phụ đề mẫu BusMovie."
) {
    val bottomPadding = when (style.verticalPosition) {
        SubtitleVerticalPosition.LOW -> 6.dp
        SubtitleVerticalPosition.MEDIUM -> 12.dp
        SubtitleVerticalPosition.HIGH -> 20.dp
        SubtitleVerticalPosition.VERY_HIGH -> 28.dp
    }
    val shadow = when (style.edgeStyle) {
        SubtitleEdgeStyle.DROP_SHADOW -> Shadow(
            color = Color.Black,
            offset = Offset(1.5f, 1.5f),
            blurRadius = 3f
        )
        SubtitleEdgeStyle.OUTLINE -> Shadow(
            color = Color.Black,
            offset = Offset(0f, 0f),
            blurRadius = 5f
        )
        SubtitleEdgeStyle.NONE -> null
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0E1726), Color(0xFF1E3250), Color(0xFF090E16))
                )
            )
            .border(1.dp, BusMovieColors.Outline, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            modifier = Modifier
                .padding(bottom = bottomPadding)
                .background(Color(style.backgroundOpacity.argb), RoundedCornerShape(4.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = sampleText,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    color = Color(style.textColor.argb),
                    fontSize = (14f * style.textSize.scale).sp,
                    fontWeight = if (style.edgeStyle == SubtitleEdgeStyle.OUTLINE) {
                        FontWeight.Bold
                    } else {
                        FontWeight.SemiBold
                    },
                    shadow = shadow
                )
            )
        }
    }
}
