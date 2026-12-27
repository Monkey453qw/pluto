package com.nuvio.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.returnToYouTubeApp
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.sk_pupok
import org.jetbrains.compose.resources.Font

@Composable
internal fun MuvBrandSwitcher(modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color(0x73000000))
                .clickable { open = true }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "muv.io",
                color = Color.White,
                fontFamily = FontFamily(Font(Res.font.sk_pupok)),
                fontSize = 21.sp,
                lineHeight = 26.sp,
                maxLines = 1,
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = "▾",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 13.sp,
                lineHeight = 16.sp,
            )
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
        ) {
            DropdownMenuItem(
                text = { Text("YouTube") },
                onClick = {
                    open = false
                    returnToYouTubeApp()
                },
            )
            DropdownMenuItem(
                text = { Text("Movies") },
                onClick = { open = false },
            )
        }
    }
}
