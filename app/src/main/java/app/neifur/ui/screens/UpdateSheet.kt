@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.neifur.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.neifur.BuildConfig
import app.neifur.core.GITHUB_RELEASES_URL
import app.neifur.core.UpdateInfo
import app.neifur.core.UpdateSource
import app.neifur.core.openTelegramChannel
import app.neifur.ui.Nf
import app.neifur.ui.NfBottomSheet
import app.neifur.ui.Type
import app.neifur.ui.pressable

/** Compact dismissible banner shown on Home when a newer version is available. */
@Composable
fun UpdateBannerCard(
    info: UpdateInfo,
    padH: Dp,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = padH)
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.horizontalGradient(listOf(Nf.Mint.copy(alpha = 0.11f), Nf.Surface)))
            .border(1.dp, Nf.Mint.copy(alpha = 0.30f), RoundedCornerShape(20.dp))
            .pressable(0.98f, onClick = onOpen)
            .padding(start = 13.dp, top = 12.dp, bottom = 12.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(Nf.Mint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.SystemUpdate, null, tint = Nf.Mint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "Доступна версия ${info.version}",
                style = Type.Title.copy(fontSize = 15.sp),
                color = Nf.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "Нажмите, чтобы посмотреть изменения",
                style = Type.Caption,
                color = Nf.TextDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(Nf.Ink.copy(alpha = 0.55f))
                .pressable(0.88f, onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Close, "Скрыть", tint = Nf.TextMute, modifier = Modifier.size(16.dp))
        }
    }
}

/** Bottom sheet displaying release notes and links to download from Telegram or GitHub. */
@Composable
fun UpdateDetailsSheet(
    info: UpdateInfo,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    NfBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "v${info.version}",
                    style = Type.Label,
                    color = Nf.Ink,
                    modifier = Modifier.clip(CircleShape).background(Nf.Mint).padding(horizontal = 10.dp, vertical = 4.dp),
                )
                Text(
                    "Установлена v${BuildConfig.VERSION_NAME}",
                    style = Type.Caption,
                    color = Nf.TextMute,
                )
            }
            Text("Вышло обновление", style = Type.Display, color = Nf.Text, modifier = Modifier.padding(top = 12.dp))
            Text(
                if (info.source == UpdateSource.Telegram) "Опубликовано в Telegram-канале @neifur365"
                else "Опубликовано на GitHub Releases",
                style = Type.Caption,
                color = Nf.TextDim,
                modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(Modifier.height(14.dp))
            val bodyText = info.notes.ifBlank {
                "Откройте пост в Telegram-канале, чтобы скачать Neifur365-${info.version}.apk и посмотреть список изменений."
            }
            Box(
                Modifier.fillMaxWidth().heightIn(max = 320.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Nf.SurfaceHi)
                    .border(1.dp, Nf.Line, RoundedCornerShape(18.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
            ) {
                Text(bodyText, style = Type.Body, color = Nf.Text)
            }
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(16.dp))
                    .background(Nf.Violet)
                    .pressable(0.97f) { openTelegramChannel(ctx, info.telegramPostId) }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, null, tint = Nf.Ink, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Обновить в Telegram", style = Type.Title.copy(fontSize = 15.sp), color = Nf.Ink)
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp))
                    .background(Nf.SurfaceHi)
                    .border(1.dp, Nf.Line, RoundedCornerShape(14.dp))
                    .pressable(0.97f) {
                        val url = info.githubUrl ?: GITHUB_RELEASES_URL
                        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = Nf.TextDim, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(7.dp))
                Text("Открыть на GitHub", style = Type.Label, color = Nf.TextDim)
            }
        }
    }
}
