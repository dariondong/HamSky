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
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(78.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF0B2237)),
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "欢迎使用 HamSky",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "业余无线电卫星过境与守听",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
        SoftCard(contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("隐私说明", style = MaterialTheme.typography.titleSmall)
                Text(
                    "位置、呼号、收藏、头像和 AI Key 只保存在这台手机上。无广告、无统计 SDK。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "位置只在本机用于计算过境；使用 GPS 也只在前台读取一次，不上传。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "AI 联网时才会把过境时间、公开听况等守听数据发给你配置的服务商，不发送呼号和经纬度；只有你主动点击才联网。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "只有你点提交收听报告时，呼号/网格才发送给 AMSAT；RSS 由手机直连发布源。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(18.dp))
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
                Text("可稍后在「我的」用经纬度或 GPS；未设置位置时不会计算过境。")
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
        Spacer(Modifier.height(16.dp))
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
                .height(50.dp),
        ) {
            Text("开始使用")
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "不填位置也能进入；位置和呼号之后都可以在「我的」修改。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
    }
}
