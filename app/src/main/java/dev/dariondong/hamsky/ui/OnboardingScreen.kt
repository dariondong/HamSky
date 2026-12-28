package dev.dariondong.hamsky.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import dev.dariondong.hamsky.R
import dev.dariondong.hamsky.data.UserSettings
import dev.dariondong.hamsky.ui.components.SoftCard
import dev.dariondong.hamsky.util.latLonToMaidenhead
import dev.dariondong.hamsky.util.maidenheadToLatLon

@Composable
fun OnboardingScreen(
    settings: UserSettings,
    onComplete: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var callsign by remember { mutableStateOf(settings.callsign) }
    var grid by remember(settings.locationSource, settings.observerLat, settings.observerLon) {
        mutableStateOf(
            if (settings.locationSource == "unset") {
                ""
            } else {
                latLonToMaidenhead(settings.observerLat, settings.observerLon)
            },
        )
    }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF0B2237)),
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "欢迎使用 HamSky",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "业余无线电卫星过境与守听",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        SoftCard(contentPadding = PaddingValues(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("隐私说明", style = MaterialTheme.typography.titleSmall)
                Text(
                    "位置、呼号、收藏、头像和 AI Key 只保存在本机；无广告、无统计 SDK。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "位置只用于本地过境计算；AI 联网不发送呼号和经纬度。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "只有你主动点击 AI/RSS/提交报告时才会联网；提交报告会把呼号/网格发给 AMSAT。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = callsign,
            onValueChange = { callsign = it.uppercase() },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("呼号（可稍后填写）") },
            placeholder = { Text("N0CALL") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = grid,
            onValueChange = { grid = it.uppercase() },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Maidenhead 网格") },
            placeholder = { Text("例如 FN31") },
            isError = error != null,
            supportingText = {
                Text("可稍后在「我的」用 GPS；未设置位置时不会计算过境。")
            },
        )
        if (error != null) {
            Text(
                text = error.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                val cleanGrid = grid.trim().uppercase()
                if (cleanGrid.isNotEmpty() && maidenheadToLatLon(cleanGrid) == null) {
                    error = "网格格式不对，例如 FN31 或 JO01aa"
                    return@Button
                }
                error = null
                onComplete(callsign, cleanGrid)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp),
        ) {
            Text("开始使用")
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "不填位置也能进入；之后都能在「我的」修改。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
    }
}
