package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.media.BluetoothMusicCommand
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.ui.components.SettingsSectionBlock

@Composable
internal fun BluetoothControlTestBlock(
    settings: LauncherSettings,
    btConnected: Boolean,
    btControlAvailable: Boolean,
    btControlProbeComplete: Boolean,
    onSendCommand: (BluetoothMusicCommand) -> Unit
) {
    val lang = settings.language
    val title = when (lang) {
        AppLanguage.AR -> "التحكم بموسيقى البلوتوث"
        AppLanguage.EN -> "Bluetooth Music Controls"
        AppLanguage.FA -> "کنترل موسیقی بلوتوث"
    }
    val subtitle = when (lang) {
        AppLanguage.AR -> "اختبار أوامر وحدة البلوتوث مباشرة عبر واجهة التحكم المعتمدة"
        AppLanguage.EN -> "Send the supported Bluetooth music commands directly to the head unit"
        AppLanguage.FA -> "ارسال مستقیم فرمان‌های پشتیبانی‌شده موسیقی بلوتوث"
    }
    val status = when {
        !btControlProbeComplete -> when (lang) {
            AppLanguage.AR -> "جارٍ التحقق من واجهة التحكم..."
            AppLanguage.EN -> "Checking the control interface..."
            AppLanguage.FA -> "در حال بررسی رابط کنترل..."
        }
        !btControlAvailable -> when (lang) {
            AppLanguage.AR -> "التحكم المباشر غير متاح"
            AppLanguage.EN -> "Direct control unavailable"
            AppLanguage.FA -> "کنترل مستقیم در دسترس نیست"
        }
        !btConnected -> when (lang) {
            AppLanguage.AR -> "الهاتف غير متصل"
            AppLanguage.EN -> "Phone not connected"
            AppLanguage.FA -> "تلفن متصل نیست"
        }
        else -> when (lang) {
            AppLanguage.AR -> "التحكم المباشر متاح"
            AppLanguage.EN -> "Direct control available"
            AppLanguage.FA -> "کنترل مستقیم در دسترس است"
        }

    }

    fun label(command: BluetoothMusicCommand): String = when (lang) {
        AppLanguage.AR -> when (command) {
            BluetoothMusicCommand.TOGGLE_PLAY_PAUSE -> "تشغيل / إيقاف"
            BluetoothMusicCommand.PLAY -> "تشغيل"
            BluetoothMusicCommand.PAUSE -> "إيقاف مؤقت"
            BluetoothMusicCommand.STOP -> "إيقاف"
            BluetoothMusicCommand.NEXT -> "التالي"
            BluetoothMusicCommand.PREVIOUS -> "السابق"
            BluetoothMusicCommand.MUTE -> "كتم"
            BluetoothMusicCommand.UNMUTE -> "إلغاء الكتم"
        }
        AppLanguage.EN -> when (command) {
            BluetoothMusicCommand.TOGGLE_PLAY_PAUSE -> "Play / Pause"
            BluetoothMusicCommand.PLAY -> "Play"
            BluetoothMusicCommand.PAUSE -> "Pause"
            BluetoothMusicCommand.STOP -> "Stop"
            BluetoothMusicCommand.NEXT -> "Next"
            BluetoothMusicCommand.PREVIOUS -> "Previous"
            BluetoothMusicCommand.MUTE -> "Mute"
            BluetoothMusicCommand.UNMUTE -> "Unmute"
        }
        AppLanguage.FA -> when (command) {
            BluetoothMusicCommand.TOGGLE_PLAY_PAUSE -> "پخش / مکث"
            BluetoothMusicCommand.PLAY -> "پخش"
            BluetoothMusicCommand.PAUSE -> "مکث"
            BluetoothMusicCommand.STOP -> "توقف"
            BluetoothMusicCommand.NEXT -> "بعدی"
            BluetoothMusicCommand.PREVIOUS -> "قبلی"
            BluetoothMusicCommand.MUTE -> "بی‌صدا"
            BluetoothMusicCommand.UNMUTE -> "لغو بی‌صدا"
        }
    }

    val rows = listOf(
        listOf(
            BluetoothMusicCommand.PREVIOUS,
            BluetoothMusicCommand.TOGGLE_PLAY_PAUSE,
            BluetoothMusicCommand.NEXT
        ),
        listOf(
            BluetoothMusicCommand.PLAY,
            BluetoothMusicCommand.PAUSE,
            BluetoothMusicCommand.STOP
        ),
        listOf(
            BluetoothMusicCommand.MUTE,
            BluetoothMusicCommand.UNMUTE
        )
    )

    SettingsSectionBlock(
        title = title,
        subtitle = subtitle,
        badge = status,
        icon = Icons.Filled.BluetoothAudio
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { commands ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    commands.forEach { command ->
                        Button(
                            onClick = { onSendCommand(command) },
                            enabled = btControlAvailable && btConnected,
                            shape = RoundedCornerShape(11.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .testTag("bt_serial_test_${command.name.lowercase()}"),
                        ) {
                            Text(
                                text = label(command),
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                    if (commands.size < 3) {
                        repeat(3 - commands.size) {
                            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            if (!btControlAvailable || !btConnected) {
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}
