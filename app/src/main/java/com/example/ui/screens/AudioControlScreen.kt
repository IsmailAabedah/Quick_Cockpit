package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.AudioEqPreset
import com.example.model.LauncherSettings
import com.example.model.McuAudioSettings
import com.example.ui.components.CockpitContrastOutlinedButton
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CockpitModeTile
import com.example.ui.components.CockpitModernSlider
import com.example.ui.components.CockpitSwitchRow
import com.example.ui.components.SettingsItemDivider
import com.example.ui.theme.CockpitColors

@Composable
internal fun AudioControlScreen(
    settings: LauncherSettings,
    mcuAudio: McuAudioSettings,
    onSetMcuSoundKey: (String, Int) -> Unit,
    onApplyEqPreset: (AudioEqPreset) -> Unit,
    onRestoreMcuAudio: () -> Unit,
    onTriggerBeep: () -> Unit,
    onOpenFactorySound: () -> Unit,
    onOpenFactoryEq: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = settings.language
    val primary = MaterialTheme.colorScheme.primary
    val connected = mcuAudio.isMcuReachable
    val statusLabel = when (lang) {
        AppLanguage.AR -> if (connected) "متصل بوحدة الصوت" else "وحدة الصوت غير متاحة"
        AppLanguage.EN -> if (connected) "AUDIO UNIT CONNECTED" else "AUDIO UNIT UNAVAILABLE"
        AppLanguage.FA -> if (connected) "اتصال به واحد صدا" else "واحد صدا در دسترس نیست"
    }
    val unavailableHint = when (lang) {
        AppLanguage.AR -> "تعذر الاتصال بوحدة السيارة؛ عناصر الضبط معطّلة حتى يعود الاتصال."
        AppLanguage.EN -> "Audio controls are disabled until the vehicle audio unit reconnects."
        AppLanguage.FA -> "تا زمان برقراری دوباره ارتباط با واحد صوت خودرو، تنظیمات غیرفعال هستند."
    }
    val masterLabel = when (lang) {
        AppLanguage.AR -> "مستوى الصوت العام"
        AppLanguage.EN -> "MASTER VOLUME"
        AppLanguage.FA -> "بلندی صدای اصلی"
    }
    val eqTitle = when (lang) {
        AppLanguage.AR -> "النمط الصوتي"
        AppLanguage.EN -> "SOUND PROFILE"
        AppLanguage.FA -> "حالت صدا"
    }
    val eqSubtitle = when (lang) {
        AppLanguage.AR -> "اختر توازن الصوت المناسب"
        AppLanguage.EN -> "Choose the sound character you prefer"
        AppLanguage.FA -> "حالت صدای دلخواه را انتخاب کنید"
    }
    val eqSectionTitle = when (lang) {
        AppLanguage.AR -> "المعادل الصوتي"
        AppLanguage.EN -> "EQUALIZER"
        AppLanguage.FA -> "اکولایزر"
    }
    val balanceLabel = when (lang) {
        AppLanguage.AR -> "توزيع يمين / يسار"
        AppLanguage.EN -> "LEFT / RIGHT BALANCE"
        AppLanguage.FA -> "توازن چپ / راست"
    }
    val fadeLabel = when (lang) {
        AppLanguage.AR -> "توزيع أمام / خلف"
        AppLanguage.EN -> "FRONT / REAR FADE"
        AppLanguage.FA -> "توازن جلو / عقب"
    }
    val featuresTitle = when (lang) {
        AppLanguage.AR -> "تحسينات الصوت"
        AppLanguage.EN -> "SOUND ENHANCEMENTS"
        AppLanguage.FA -> "بهبودهای صدا"
    }
    val advancedTitle = when (lang) {
        AppLanguage.AR -> "إعدادات متقدمة وأدوات المصنع"
        AppLanguage.EN -> "ADVANCED & FACTORY TOOLS"
        AppLanguage.FA -> "تنظیمات پیشرفته و کارخانه"
    }

    var masterVolume by remember(mcuAudio.volume) {
        mutableFloatStateOf(AudioControlPolicy.clampMasterVolume(mcuAudio.volume).toFloat())
    }
    var bass by remember(mcuAudio.bass) {
        mutableFloatStateOf(mcuAudio.bass.coerceIn(0, 14).toFloat())
    }
    var mid by remember(mcuAudio.mid) {
        mutableFloatStateOf(mcuAudio.mid.coerceIn(0, 14).toFloat())
    }
    var treble by remember(mcuAudio.treble) {
        mutableFloatStateOf(mcuAudio.treble.coerceIn(0, 14).toFloat())
    }
    var balance by remember(mcuAudio.balance) {
        mutableFloatStateOf(mcuAudio.balance.coerceIn(0, 14).toFloat())
    }
    var fade by remember(mcuAudio.fade) {
        mutableFloatStateOf(mcuAudio.fade.coerceIn(0, 14).toFloat())
    }
    var advancedExpanded by remember { mutableStateOf(false) }

    val signedValue: (Float) -> String = { value ->
        val offset = AudioControlPolicy.centeredOffset(value.toInt())
        if (offset > 0) "+$offset" else offset.toString()
    }
    val presetLabel: (AudioEqPreset) -> String = { preset ->
        when (lang) {
            AppLanguage.AR -> when (preset) {
                AudioEqPreset.STANDARD -> "قياسي"
                AudioEqPreset.BASS_BOOST -> "جهير قوي"
                AudioEqPreset.VOCAL_CLEAR -> "صوت واضح"
                AudioEqPreset.CRYSTAL_HIFI -> "نقاء Hi-Fi"
                AudioEqPreset.DYNAMIC_DRIVE -> "ديناميكي"
                AudioEqPreset.CUSTOM -> "مخصص"
            }
            AppLanguage.EN -> when (preset) {
                AudioEqPreset.STANDARD -> "Standard"
                AudioEqPreset.BASS_BOOST -> "Bass Boost"
                AudioEqPreset.VOCAL_CLEAR -> "Vocal Clear"
                AudioEqPreset.CRYSTAL_HIFI -> "Crystal Hi-Fi"
                AudioEqPreset.DYNAMIC_DRIVE -> "Dynamic"
                AudioEqPreset.CUSTOM -> "Custom"
            }
            AppLanguage.FA -> when (preset) {
                AudioEqPreset.STANDARD -> "استاندارد"
                AudioEqPreset.BASS_BOOST -> "باس قوی"
                AudioEqPreset.VOCAL_CLEAR -> "صدای واضح"
                AudioEqPreset.CRYSTAL_HIFI -> "شفاف Hi-Fi"
                AudioEqPreset.DYNAMIC_DRIVE -> "پویا"
                AudioEqPreset.CUSTOM -> "سفارشی"
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("audio_control_screen")
            .verticalScroll(rememberScrollState())
            .padding(bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CockpitGlassCard(
            modifier = Modifier.fillMaxWidth().testTag("audio_master_volume_card"),
            accentColor = primary,
            highlighted = true,
            contentPadding = 11.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(primary.copy(alpha = 0.16f))
                        .border(1.dp, primary.copy(alpha = 0.38f), RoundedCornerShape(11.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (mcuAudio.isMuted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = masterLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (connected) CockpitColors.StatusGood else CockpitColors.StatusWarning,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${masterVolume.toInt()} / ${AudioControlPolicy.MASTER_VOLUME_MAX}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = primary,
                    modifier = Modifier.testTag("audio_master_volume_value")
                )
            }
            CockpitModernSlider(
                label = when (lang) {
                    AppLanguage.AR -> "تحكم دقيق بمستوى الصوت"
                    AppLanguage.EN -> "Precise volume control"
                    AppLanguage.FA -> "تنظیم دقیق بلندی صدا"
                },
                valueText = "${masterVolume.toInt()} / 30",
                value = masterVolume,
                onValueChange = { masterVolume = it },
                onValueChangeFinished = {
                    if (connected) onSetMcuSoundKey("SYS_VOL", AudioControlPolicy.clampMasterVolume(masterVolume.toInt()))
                },
                valueRange = AudioControlPolicy.MASTER_VOLUME_MIN.toFloat()..AudioControlPolicy.MASTER_VOLUME_MAX.toFloat(),
                steps = AudioControlPolicy.MASTER_VOLUME_MAX - 1,
                enabled = connected,
                sliderTestTag = "audio_master_volume_slider"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (lang == AppLanguage.AR) "صامت" else if (lang == AppLanguage.EN) "MIN" else "کم",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (lang == AppLanguage.AR) "أعلى مستوى: 30" else if (lang == AppLanguage.EN) "MAXIMUM: 30" else "حداکثر: ۳۰",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (!connected) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(CockpitColors.StatusWarning.copy(alpha = 0.10f))
                    .border(1.dp, CockpitColors.StatusWarning.copy(alpha = 0.35f), RoundedCornerShape(11.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = CockpitColors.StatusWarning, modifier = Modifier.size(17.dp))
                Text(
                    text = unavailableHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        CockpitGlassCard(
            modifier = Modifier.fillMaxWidth().testTag("audio_eq_presets_card"),
            contentPadding = 9.dp,
            accentColor = MaterialTheme.colorScheme.secondary
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Icon(Icons.Filled.Equalizer, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(19.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(eqTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(eqSubtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                AudioEqPreset.entries.forEach { preset ->
                    CockpitModeTile(
                        title = presetLabel(preset),
                        selected = settings.audioEqPreset == preset,
                        onClick = { onApplyEqPreset(preset) },
                        enabled = connected || preset == AudioEqPreset.CUSTOM,
                        icon = Icons.Filled.MusicNote,
                        modifier = Modifier.width(100.dp).testTag("audio_eq_preset_${preset.name}")
                    )
                }
            }
        }

        CockpitGlassCard(
            modifier = Modifier.fillMaxWidth().testTag("audio_equalizer_card"),
            accentColor = primary,
            contentPadding = 10.dp
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Icon(Icons.Filled.Tune, contentDescription = null, tint = primary, modifier = Modifier.size(19.dp))
                Text(eqSectionTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            CockpitModernSlider(
                label = when (lang) {
                    AppLanguage.AR -> "الجهير Bass"
                    AppLanguage.EN -> "BASS"
                    AppLanguage.FA -> "باس"
                },
                valueText = signedValue(bass),
                value = bass,
                onValueChange = { bass = it },
                onValueChangeFinished = { if (connected) onSetMcuSoundKey("bass", bass.toInt()) },
                valueRange = 0f..14f,
                steps = 13,
                enabled = connected,
                sliderTestTag = "audio_eq_bass_slider"
            )
            CockpitModernSlider(
                label = when (lang) {
                    AppLanguage.AR -> "الترددات المتوسطة Mid"
                    AppLanguage.EN -> "MIDRANGE"
                    AppLanguage.FA -> "محدوده میانی"
                },
                valueText = signedValue(mid),
                value = mid,
                onValueChange = { mid = it },
                onValueChangeFinished = { if (connected) onSetMcuSoundKey("SYS_MID", mid.toInt()) },
                valueRange = 0f..14f,
                steps = 13,
                enabled = connected,
                sliderTestTag = "audio_eq_mid_slider"
            )
            CockpitModernSlider(
                label = when (lang) {
                    AppLanguage.AR -> "الترددات الحادة Treble"
                    AppLanguage.EN -> "TREBLE"
                    AppLanguage.FA -> "زیر"
                },
                valueText = signedValue(treble),
                value = treble,
                onValueChange = { treble = it },
                onValueChangeFinished = { if (connected) onSetMcuSoundKey("treb", treble.toInt()) },
                valueRange = 0f..14f,
                steps = 13,
                enabled = connected,
                sliderTestTag = "audio_eq_treble_slider"
            )
        }

        CockpitGlassCard(
            modifier = Modifier.fillMaxWidth().testTag("audio_spatial_card"),
            contentPadding = 10.dp
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = primary, modifier = Modifier.size(19.dp))
                Text(
                    text = when (lang) {
                        AppLanguage.AR -> "توزيع الصوت داخل السيارة"
                        AppLanguage.EN -> "CABIN SOUND POSITION"
                        AppLanguage.FA -> "توزیع صدا در خودرو"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            CockpitModernSlider(
                label = balanceLabel,
                subtitle = when (lang) {
                    AppLanguage.AR -> "يسار  •  وسط  •  يمين"
                    AppLanguage.EN -> "LEFT  •  CENTER  •  RIGHT"
                    AppLanguage.FA -> "چپ  •  مرکز  •  راست"
                },
                valueText = signedValue(balance),
                value = balance,
                onValueChange = { balance = it },
                onValueChangeFinished = { if (connected) onSetMcuSoundKey("audiobal", balance.toInt()) },
                valueRange = 0f..14f,
                steps = 13,
                enabled = connected,
                sliderTestTag = "audio_balance_slider"
            )
            CockpitModernSlider(
                label = fadeLabel,
                subtitle = when (lang) {
                    AppLanguage.AR -> "خلف  •  وسط  •  أمام"
                    AppLanguage.EN -> "REAR  •  CENTER  •  FRONT"
                    AppLanguage.FA -> "عقب  •  مرکز  •  جلو"
                },
                valueText = signedValue(fade),
                value = fade,
                onValueChange = { fade = it },
                onValueChangeFinished = { if (connected) onSetMcuSoundKey("audiofade", fade.toInt()) },
                valueRange = 0f..14f,
                steps = 13,
                enabled = connected,
                sliderTestTag = "audio_fade_slider"
            )
        }

        CockpitGlassCard(
            modifier = Modifier.fillMaxWidth().testTag("audio_enhancements_card"),
            contentPadding = 9.dp,
            accentColor = MaterialTheme.colorScheme.tertiary
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Icon(Icons.Filled.VolumeUp, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(19.dp))
                Text(featuresTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "كتم الصوت"
                    AppLanguage.EN -> "Mute audio"
                    AppLanguage.FA -> "قطع صدا"
                },
                subtitle = when (lang) {
                    AppLanguage.AR -> "إيقاف خرج الصوت مؤقتًا"
                    AppLanguage.EN -> "Temporarily silence the audio output"
                    AppLanguage.FA -> "قطع موقت خروجی صدا"
                },
                checked = mcuAudio.isMuted,
                enabled = connected,
                switchTestTag = "audio_mute_switch",
                onCheckedChange = { onSetMcuSoundKey("SYS_MUTE", if (it) 1 else 0) }
            )
            SettingsItemDivider()
            CockpitSwitchRow(
                label = when (lang) {
                    AppLanguage.AR -> "تعزيز Loudness"
                    AppLanguage.EN -> "Loudness enhancement"
                    AppLanguage.FA -> "تقویت Loudness"
                },
                subtitle = when (lang) {
                    AppLanguage.AR -> "تعزيز الجهير والعمق عند مستويات الصوت المنخفضة"
                    AppLanguage.EN -> "Adds perceived bass and depth at lower levels"
                    AppLanguage.FA -> "افزایش حس بیس و عمق در صدای کمتر"
                },
                checked = mcuAudio.isLoudness,
                enabled = connected,
                switchTestTag = "audio_loudness_switch",
                onCheckedChange = { onSetMcuSoundKey("SYS_LOUD", if (it) 1 else 0) }
            )
        }

        CockpitGlassCard(
            modifier = Modifier.fillMaxWidth().testTag("audio_advanced_card"),
            contentPadding = 9.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { advancedExpanded = !advancedExpanded }
                    .padding(vertical = 2.dp)
                    .testTag("audio_advanced_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(31.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(17.dp))
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(advancedTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = if (lang == AppLanguage.AR) "نغمة الأزرار والاستعادة وأدوات المصنع" else if (lang == AppLanguage.EN) "System beep, restore and factory tools" else "صدای کلیدها، بازیابی و ابزار کارخانه",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (advancedExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (advancedExpanded) {
                SettingsItemDivider()
                CockpitSwitchRow(
                    label = when (lang) {
                        AppLanguage.AR -> "نغمة لمس الأزرار"
                        AppLanguage.EN -> "Touch button beep"
                        AppLanguage.FA -> "صدای لمس کلیدها"
                    },
                    checked = mcuAudio.isBeepEnabled,
                    enabled = connected,
                    switchTestTag = "audio_touch_beep_switch",
                    onCheckedChange = { onSetMcuSoundKey("SYS_BEEP", if (it) 1 else 0) }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    CockpitContrastOutlinedButton(
                        text = when (lang) {
                            AppLanguage.AR -> "نغمة اختبار"
                            AppLanguage.EN -> "Test beep"
                            AppLanguage.FA -> "تست صدا"
                        },
                        onClick = onTriggerBeep,
                        enabled = connected,
                        icon = Icons.Filled.VolumeUp,
                        modifier = Modifier.weight(1f)
                    )
                    CockpitContrastOutlinedButton(
                        text = when (lang) {
                            AppLanguage.AR -> "إعدادات الصوت"
                            AppLanguage.EN -> "Factory sound"
                            AppLanguage.FA -> "تنظیمات صدا"
                        },
                        onClick = onOpenFactorySound,
                        icon = Icons.Filled.Settings,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    CockpitContrastOutlinedButton(
                        text = when (lang) {
                            AppLanguage.AR -> "المعادل الأصلي"
                            AppLanguage.EN -> "Factory EQ"
                            AppLanguage.FA -> "اکولایزر کارخانه"
                        },
                        onClick = onOpenFactoryEq,
                        icon = Icons.Filled.Equalizer,
                        modifier = Modifier.weight(1f)
                    )
                    CockpitContrastOutlinedButton(
                        text = when (lang) {
                            AppLanguage.AR -> "استعادة الإعدادات السابقة"
                            AppLanguage.EN -> "Restore previous audio"
                            AppLanguage.FA -> "بازیابی تنظیمات قبلی"
                        },
                        onClick = onRestoreMcuAudio,
                        enabled = connected,
                        icon = Icons.Filled.Restore,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        Spacer(Modifier.height(2.dp))
    }
}
