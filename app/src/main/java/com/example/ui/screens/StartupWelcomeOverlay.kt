package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.LauncherSettings
import com.example.model.VehicleState
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.DigitalSpeedFontFamily
import com.example.ui.theme.NumeralFormatter
import java.util.Locale

@Composable
fun StartupWelcomeOverlay(
    vehicleState: VehicleState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pulse = rememberInfiniteTransition(label = "welcome_pulse")
    val glow by pulse.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(2_600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "welcome_glow"
    )
    val gear = vehicleState.gear.value?.name ?: "—"
    val speed = NumeralFormatter.formatSpeed(vehicleState.speedKmh.value, settings.speedUnit, settings.numeralStyle)
    val unit = if (settings.speedUnit == com.example.model.SpeedUnit.MPH) strings.speedUnitMph else strings.speedUnitKmh
    val now = System.currentTimeMillis()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                        Color(0xFF08111F),
                        Color(0xFF03070D)
                    )
                )
            )
            .clickable(onClick = onDismiss)
            .testTag("startup_welcome_overlay")
            .padding(horizontal = 26.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        val compact = maxHeight < 360.dp
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            Column(
                modifier = Modifier.weight(1.2f),
                verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(if (compact) 36.dp else 44.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = glow * 0.20f))
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = glow), RoundedCornerShape(13.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.DirectionsCar, null, tint = MaterialTheme.colorScheme.primary)
                    }
                    Text(
                        "QUICK COCKPIT",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.72f),
                        letterSpacing = 2.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = when (settings.language) {
                        com.example.model.AppLanguage.AR -> "مرحباً بك"
                        com.example.model.AppLanguage.FA -> "خوش آمدید"
                        com.example.model.AppLanguage.EN -> "WELCOME BACK"
                    },
                    fontSize = if (compact) 30.sp else 40.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1
                )
                Text(
                    text = when (settings.language) {
                        com.example.model.AppLanguage.AR -> "نتمنى لك رحلة آمنة وممتعة"
                        com.example.model.AppLanguage.FA -> "سفری ایمن و دلپذیر برایتان آرزو می‌کنیم"
                        com.example.model.AppLanguage.EN -> "Have a safe and pleasant journey"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.68f),
                    maxLines = 1
                )
                Text(
                    NumeralFormatter.formatDate(now, settings.calendarType, settings.language, settings.numeralStyle),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.48f)
                )
            }
            Column(
                modifier = Modifier
                    .weight(0.8f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.White.copy(alpha = 0.055f))
                    .border(1.dp, Color.White.copy(alpha = 0.11f), RoundedCornerShape(22.dp))
                    .padding(if (compact) 12.dp else 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Speed, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                Text(
                    "$speed $unit",
                    fontFamily = DigitalSpeedFontFamily,
                    fontSize = if (compact) 30.sp else 38.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Icon(Icons.Filled.Navigation, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
                    Text(
                        text = when (settings.language) {
                            com.example.model.AppLanguage.AR -> "ناقل الحركة  $gear"
                            com.example.model.AppLanguage.FA -> "دنده  $gear"
                            com.example.model.AppLanguage.EN -> "GEAR  $gear"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White.copy(alpha = 0.82f),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        Text(
            text = when (settings.language) {
                com.example.model.AppLanguage.AR -> "المس الشاشة للمتابعة"
                com.example.model.AppLanguage.FA -> "برای ادامه صفحه را لمس کنید"
                com.example.model.AppLanguage.EN -> "TAP ANYWHERE TO CONTINUE"
            },
            modifier = Modifier.align(Alignment.BottomCenter),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.42f),
            letterSpacing = 1.sp
        )
    }
}
