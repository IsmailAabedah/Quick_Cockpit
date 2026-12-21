package com.example.ui.screens

import com.example.ui.touch.touchFeedbackClickable

import com.example.ui.touch.rememberTouchFeedbackInteractionSource

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.AudioControlPolicy
import com.example.model.AudioEqPreset
import com.example.model.LauncherSettings
import com.example.model.McuAudioSettings
import com.example.ui.components.CockpitContrastOutlinedButton
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CockpitModeTile
import com.example.ui.components.CockpitModernSlider
import com.example.ui.components.CockpitSwitchRow
import com.example.ui.components.SettingsItemDivider
import com.example.ui.components.SettingsSectionBlock
import com.example.ui.theme.LocalCockpitSemanticColors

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
    modifier: Modifier = Modifier,
    onSetLoudnessBassReduction: (Int) -> Unit = {}
) {
    val semantic = LocalCockpitSemanticColors.current
    val lang = settings.language
    val primary = MaterialTheme.colorScheme.primary
    val connected = mcuAudio.isMcuReachable
    val unavailableHint = when (lang) {
        AppLanguage.AR -> "تعذر الاتصال بوحدة الصوت؛ الضبط معطّل."
        AppLanguage.EN -> "Audio controls are disabled until the unit reconnects."
        AppLanguage.FA -> "تنظیمات تا اتصال دوباره واحد صوت غیرفعال‌اند."
    }
    val masterLabel = when (lang) {
        AppLanguage.AR -> "مستوى الصوت"
        AppLanguage.EN -> "MASTER VOLUME"
        AppLanguage.FA -> "بلندی صدای اصلی"
    }
    val eqTitle = when (lang) {
        AppLanguage.AR -> "النمط الصوتي"
        AppLanguage.EN -> "SOUND PROFILE"
        AppLanguage.FA -> "حالت صدا"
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
        AppLanguage.AR -> "إعدادات متقدمة"
        AppLanguage.EN -> "Advanced settings"
        AppLanguage.FA -> "تنظیمات پیشرفته"
    }

    var masterVolume by remember(mcuAudio.volume, mcuAudio.stateRevision) {
        mutableFloatStateOf(AudioControlPolicy.clampMasterVolume(mcuAudio.volume).toFloat())
    }
    var bass by remember(settings.loudnessBassBase, mcuAudio.bass, mcuAudio.stateRevision) {
        val logicalBass = AudioControlPolicy.resolveLogicalBassTarget(
            storedBase = settings.loudnessBassBase,
            actualMcuBass = mcuAudio.bass,
            reduction = settings.loudnessBassReduction,
            loudnessEnabled = mcuAudio.isLoudness
        )
        mutableFloatStateOf(logicalBass.coerceIn(0, 14).toFloat())
    }
    // This is a persisted preference, not a live MCU read-back value. Keep the
    // drag state stable while a fresh Domain 2 read runs before the write transaction.
    var loudnessBassReduction by remember(settings.loudnessBassReduction) {
        mutableFloatStateOf(
            AudioControlPolicy.clampLoudnessBassReduction(settings.loudnessBassReduction).toFloat()
        )
    }
    var mid by remember(mcuAudio.mid, mcuAudio.stateRevision) {
        mutableFloatStateOf(mcuAudio.mid.coerceIn(0, 14).toFloat())
    }
    var treble by remember(mcuAudio.treble, mcuAudio.stateRevision) {
        mutableFloatStateOf(mcuAudio.treble.coerceIn(0, 14).toFloat())
    }
    var balance by remember(mcuAudio.balance, mcuAudio.stateRevision) {
        mutableFloatStateOf(mcuAudio.balance.coerceIn(0, 14).toFloat())
    }
    var fade by remember(mcuAudio.fade, mcuAudio.stateRevision) {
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
                AudioEqPreset.ROCK -> "روك"
                AudioEqPreset.JAZZ -> "جاز"
                AudioEqPreset.CLASSICAL -> "كلاسيكي"
                AudioEqPreset.SPOKEN_WORD -> "الكلام والبودكاست"
                AudioEqPreset.CUSTOM -> "مخصص"
            }
            AppLanguage.EN -> when (preset) {
                AudioEqPreset.STANDARD -> "Standard"
                AudioEqPreset.BASS_BOOST -> "Bass Boost"
                AudioEqPreset.VOCAL_CLEAR -> "Vocal Clear"
                AudioEqPreset.CRYSTAL_HIFI -> "Crystal Hi-Fi"
                AudioEqPreset.DYNAMIC_DRIVE -> "Dynamic"
                AudioEqPreset.ROCK -> "Rock"
                AudioEqPreset.JAZZ -> "Jazz"
                AudioEqPreset.CLASSICAL -> "Classical"
                AudioEqPreset.SPOKEN_WORD -> "Spoken word"
                AudioEqPreset.CUSTOM -> "Custom"
            }
            AppLanguage.FA -> when (preset) {
                AudioEqPreset.STANDARD -> "استاندارد"
                AudioEqPreset.BASS_BOOST -> "باس قوی"
                AudioEqPreset.VOCAL_CLEAR -> "صدای واضح"
                AudioEqPreset.CRYSTAL_HIFI -> "شفاف Hi-Fi"
                AudioEqPreset.DYNAMIC_DRIVE -> "پویا"
                AudioEqPreset.ROCK -> "راک"
                AudioEqPreset.JAZZ -> "جاز"
                AudioEqPreset.CLASSICAL -> "کلاسیک"
                AudioEqPreset.SPOKEN_WORD -> "گفتار و پادکست"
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
            contentPadding = 7.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
                    .testTag("audio_master_volume_control_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = masterLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("audio_master_volume_title")
                )
                IconButton(
                    onClick = {
                        val next = AudioControlPolicy.clampMasterVolume(masterVolume.toInt() - 1)
                        masterVolume = next.toFloat()
                        onSetMcuSoundKey("SYS_VOL", next)
                    },
                    enabled = connected && masterVolume.toInt() > AudioControlPolicy.MASTER_VOLUME_MIN,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .testTag("audio_master_volume_down"),
                    interactionSource = rememberTouchFeedbackInteractionSource()
                ) {
                    Icon(
                        Icons.Filled.Remove,
                        contentDescription = if (lang == AppLanguage.AR) "خفض الصوت" else "Volume down",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Slider(
                    value = masterVolume,
                    onValueChange = { masterVolume = it },
                    onValueChangeFinished = {
                        if (connected) {
                            onSetMcuSoundKey(
                                "SYS_VOL",
                                AudioControlPolicy.clampMasterVolume(masterVolume.toInt())
                            )
                        }
                    },
                    valueRange = AudioControlPolicy.MASTER_VOLUME_MIN.toFloat()..AudioControlPolicy.MASTER_VOLUME_MAX.toFloat(),
                    steps = AudioControlPolicy.MASTER_VOLUME_MAX - 1,
                    enabled = connected,
                    modifier = Modifier.weight(1f).testTag("audio_master_volume_slider")
                )
                IconButton(
                    onClick = {
                        val next = AudioControlPolicy.clampMasterVolume(masterVolume.toInt() + 1)
                        masterVolume = next.toFloat()
                        onSetMcuSoundKey("SYS_VOL", next)
                    },
                    enabled = connected && masterVolume.toInt() < AudioControlPolicy.MASTER_VOLUME_MAX,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .testTag("audio_master_volume_up"),
                    interactionSource = rememberTouchFeedbackInteractionSource()
                ) {
                    Icon(
                        Icons.Filled.Add,
                        contentDescription = if (lang == AppLanguage.AR) "رفع الصوت" else "Volume up",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "${masterVolume.toInt()} / ${AudioControlPolicy.MASTER_VOLUME_MAX}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = primary,
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(primary.copy(alpha = 0.12f))
                        .border(1.dp, primary.copy(alpha = 0.38f), MaterialTheme.shapes.extraSmall)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("audio_master_volume_value")
                )
                Spacer(Modifier.width(16.dp))
                IconButton(
                    onClick = { onSetMcuSoundKey("SYS_MUTE", if (mcuAudio.isMuted) 0 else 1) },
                    enabled = connected,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(primary.copy(alpha = if (mcuAudio.isMuted) 0.24f else 0.12f))
                        .border(1.dp, primary.copy(alpha = 0.42f), MaterialTheme.shapes.small)
                        .testTag("audio_master_mute_button"),
                    interactionSource = rememberTouchFeedbackInteractionSource()
                ) {
                    Icon(
                        imageVector = if (mcuAudio.isMuted) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                        contentDescription = when (lang) {
                            AppLanguage.AR -> "تبديل كتم الصوت"
                            AppLanguage.EN -> "Toggle mute"
                            AppLanguage.FA -> "تغییر قطع صدا"
                        },
                        tint = primary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        if (!connected) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .background(semantic.warning.copy(alpha = 0.10f))
                    .border(1.dp, semantic.warning.copy(alpha = 0.35f), MaterialTheme.shapes.small)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = semantic.warning, modifier = Modifier.size(17.dp))
                Text(
                    text = unavailableHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        CockpitGlassCard(
            modifier = Modifier.fillMaxWidth().testTag("audio_eq_presets_card"),
            contentPadding = 8.dp,
            accentColor = MaterialTheme.colorScheme.secondary
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(Icons.Filled.Equalizer, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(19.dp))
                    Text(
                        eqTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AudioEqPreset.entries.chunked(5).forEach { presetRow ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            presetRow.forEach { preset ->
                                CockpitModeTile(
                                    title = presetLabel(preset),
                                    selected = settings.audioEqPreset == preset,
                                    onClick = { onApplyEqPreset(preset) },
                                    enabled = connected || preset == AudioEqPreset.CUSTOM,
                                    icon = Icons.Filled.MusicNote,
                                    modifier = Modifier.weight(1f).testTag("audio_eq_preset_${preset.name}")
                                )
                            }
                        }
                    }
                }
            }
        }

        if (settings.audioEqPreset == AudioEqPreset.CUSTOM) {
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
    
        }

        SettingsSectionBlock(
            title = when (lang) {
                AppLanguage.AR -> "توزيع الصوت داخل السيارة"
                AppLanguage.EN -> "CABIN SOUND POSITION"
                AppLanguage.FA -> "توزیع صدا در خودرو"
            },
            subtitle = when (lang) {
                AppLanguage.AR -> "وازن مستوى الصوت بين المقاعد"
                AppLanguage.EN -> "Balance sound across the cabin"
                AppLanguage.FA -> "تنظیم توازن صدا میان صندلی‌ها"
            },
            icon = Icons.Filled.GraphicEq,
            modifier = Modifier.fillMaxWidth().testTag("audio_spatial_card"),
            accentColor = primary,
            sectionKey = "audio-spatial",
            initiallyExpanded = false
        ) {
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
            contentPadding = 6.dp,
            accentColor = MaterialTheme.colorScheme.tertiary
        ) {
            Row(
                modifier = Modifier.testTag("audio_enhancements_header"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(
                    Icons.Filled.VolumeUp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(19.dp)
                )
                Text(
                    text = featuresTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("audio_enhancements_title")
                )
            }
            CockpitSwitchRow(
                modifier = Modifier.testTag("audio_loudness_row"),
                label = "",
                textStartInset = 22.dp,
                subtitle = when (lang) {
                    AppLanguage.AR -> "يعوّض انخفاض الجهير تلقائياً عند خفض مستوى الصوت."
                    AppLanguage.EN -> "Automatically compensates for reduced bass at lower volume."
                    AppLanguage.FA -> "کاهش بیس را هنگام کم بودن صدا به‌طور خودکار جبران می‌کند."
                },
                checked = mcuAudio.isLoudness,
                enabled = connected,
                switchTestTag = "audio_loudness_switch",
                onCheckedChange = { onSetMcuSoundKey("SYS_LOUD", if (it) 1 else 0) }
            )
            if (mcuAudio.isLoudness) {
                CockpitModernSlider(
                    label = when (lang) {
                        AppLanguage.AR -> "مقدار تخفيف الجهير"
                        AppLanguage.EN -> "BASS REDUCTION"
                        AppLanguage.FA -> "میزان کاهش باس"
                    },
                    subtitle = when (lang) {
                        AppLanguage.AR -> "0 دون تخفيض إضافي، و7 أقصى تخفيض للجهير."
                        AppLanguage.EN -> "0 adds no reduction; 7 applies the maximum bass reduction."
                        AppLanguage.FA -> "۰ بدون کاهش اضافی؛ ۷ بیشترین کاهش باس را اعمال می‌کند."
                    },
                    valueText = "${loudnessBassReduction.toInt()} / ${AudioControlPolicy.LOUDNESS_BASS_REDUCTION_MAX}",
                    value = loudnessBassReduction,
                    onValueChange = { loudnessBassReduction = it },
                    onValueChangeFinished = {
                        onSetLoudnessBassReduction(
                            AudioControlPolicy.clampLoudnessBassReduction(loudnessBassReduction.toInt())
                        )
                    },
                    valueRange = AudioControlPolicy.LOUDNESS_BASS_REDUCTION_MIN.toFloat()..
                        AudioControlPolicy.LOUDNESS_BASS_REDUCTION_MAX.toFloat(),
                    steps = AudioControlPolicy.LOUDNESS_BASS_REDUCTION_MAX - 1,
                    enabled = connected,
                    sliderTestTag = "audio_loudness_bass_reduction_slider"
                )
            }
        }

        CockpitGlassCard(
            modifier = Modifier.fillMaxWidth().testTag("audio_advanced_card"),
            contentPadding = 9.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .touchFeedbackClickable { advancedExpanded = !advancedExpanded }
                    .padding(vertical = 2.dp)
                    .testTag("audio_advanced_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(31.dp)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(17.dp))
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(advancedTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = if (lang == AppLanguage.AR) "النغمة وأدوات المصنع" else if (lang == AppLanguage.EN) "Beep and factory tools" else "صدای کلیدها و ابزار کارخانه",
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
