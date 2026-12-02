package com.example.ui.screens

import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.model.BtControlRoute
import com.example.model.LauncherSettings
import com.example.ui.components.CockpitContrastOutlinedButton
import com.example.ui.components.CockpitModeTile
import com.example.ui.components.SettingsItemDivider
import com.example.ui.components.SettingsSectionBlock
import com.example.ui.theme.CockpitColors

private data class BtTestButtonSpec(
    val keyCode: Int,
    val tagSuffix: String,
    val labelAr: String,
    val labelEn: String,
    val labelFa: String
) {
    fun label(lang: AppLanguage): String = when (lang) {
        AppLanguage.AR -> labelAr
        AppLanguage.EN -> labelEn
        AppLanguage.FA -> labelFa
    }
}

private val BT_TEST_BUTTONS = listOf(
    BtTestButtonSpec(
        keyCode = KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, // 85
        tagSuffix = "85",
        labelAr = "تشغيل / إيقاف (85)",
        labelEn = "Play / Pause (85)",
        labelFa = "پخش / مکث (85)"
    ),
    BtTestButtonSpec(
        keyCode = KeyEvent.KEYCODE_MEDIA_NEXT, // 87
        tagSuffix = "87",
        labelAr = "التالي (87)",
        labelEn = "Next (87)",
        labelFa = "بعدی (87)"
    ),
    BtTestButtonSpec(
        keyCode = KeyEvent.KEYCODE_MEDIA_PREVIOUS, // 88
        tagSuffix = "88",
        labelAr = "السابق (88)",
        labelEn = "Previous (88)",
        labelFa = "قبلی (88)"
    )
)

internal fun btRouteShortLabel(route: BtControlRoute): String = when (route) {
    BtControlRoute.A1_80MS -> "A1 (80ms)"
    BtControlRoute.A2_250MS -> "A2 (250ms)"
    BtControlRoute.B_MEDIA_SESSION -> "B (Session)"
}

private fun btRouteFullLabel(route: BtControlRoute, lang: AppLanguage): String = when (route) {
    BtControlRoute.A1_80MS -> when (lang) {
        AppLanguage.AR -> "A1 — 80ms"
        AppLanguage.EN -> "A1 — 80ms"
        AppLanguage.FA -> "A1 — 80ms"
    }
    BtControlRoute.A2_250MS -> when (lang) {
        AppLanguage.AR -> "A2 — 250ms"
        AppLanguage.EN -> "A2 — 250ms"
        AppLanguage.FA -> "A2 — 250ms"
    }
    BtControlRoute.B_MEDIA_SESSION -> when (lang) {
        AppLanguage.AR -> "B — MediaSession"
        AppLanguage.EN -> "B — MediaSession"
        AppLanguage.FA -> "B — MediaSession"
    }
}

private fun btRouteTestTag(route: BtControlRoute): String = when (route) {
    BtControlRoute.A1_80MS -> "bt_test_route_A1"
    BtControlRoute.A2_250MS -> "bt_test_route_A2"
    BtControlRoute.B_MEDIA_SESSION -> "bt_test_route_B"
}

@Composable
internal fun BluetoothControlTestBlock(
    settings: LauncherSettings,
    logicSourceId: Int,
    isBtRouteBAvailable: () -> Boolean,
    onTestBtControlButton: (Int, BtControlRoute) -> Unit,
    onAdoptBtControlRoute: (Int, BtControlRoute) -> Unit
) {
    val lang = settings.language
    val primary = MaterialTheme.colorScheme.primary
    var testExpanded by remember { mutableStateOf(false) }
    var selectedKeyCode by remember { mutableIntStateOf(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
    var selectedRoute by remember { mutableStateOf(settings.btPlayPauseRoute) }
    var routeBAvailable by remember { mutableStateOf(false) }
    var dispatchedPair by remember { mutableStateOf<Pair<Int, BtControlRoute>?>(null) }
    var failedPairs by remember { mutableStateOf<Set<Pair<Int, BtControlRoute>>>(emptySet()) }
    var confirmedButtons by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var statusNotice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(testExpanded, selectedKeyCode) {
        if (testExpanded) {
            routeBAvailable = isBtRouteBAvailable()
            val adopted = when (selectedKeyCode) {
                KeyEvent.KEYCODE_MEDIA_NEXT -> settings.btNextRoute
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> settings.btPrevRoute
                else -> settings.btPlayPauseRoute
            }
            if (adopted == BtControlRoute.B_MEDIA_SESSION && !routeBAvailable) {
                selectedRoute = BtControlRoute.A1_80MS
            } else {
                selectedRoute = adopted
            }
        }
    }

    val candidateRoutes = remember(routeBAvailable) {
        buildList {
            add(BtControlRoute.A1_80MS)
            add(BtControlRoute.A2_250MS)
            if (routeBAvailable) add(BtControlRoute.B_MEDIA_SESSION)
        }
    }

    val title = when (lang) {
        AppLanguage.AR -> "اختبار أزرار موسيقى البلوتوث"
        AppLanguage.EN -> "Bluetooth Music Button Test"
        AppLanguage.FA -> "تست کلیدهای موسیقی بلوتوث"
    }

    val toggleText = if (testExpanded) {
        when (lang) {
            AppLanguage.AR -> "إغلاق الاختبار"
            AppLanguage.EN -> "Close Test"
            AppLanguage.FA -> "بستن تست"
        }
    } else {
        when (lang) {
            AppLanguage.AR -> "بدء الاختبار"
            AppLanguage.EN -> "Start Test"
            AppLanguage.FA -> "شروع تست"
        }
    }

    SettingsSectionBlock(
        title = title,
        subtitle = when (lang) {
            AppLanguage.AR -> "اختبار يدوي لكل زر واعتماد المسار الذي يغيّر موسيقى الهاتف"
            AppLanguage.EN -> "Manually test routes per button and save what controls your phone"
            AppLanguage.FA -> "تست دستی مسیر هر کلید و ذخیره روش کارآمد"
        },
        badge = if (logicSourceId == 3) "Logic: 3" else "Logic: $logicSourceId",
        accentColor = if (logicSourceId == 3) CockpitColors.StatusGood else primary,
        icon = Icons.Filled.BluetoothAudio,
        headerTrailing = {
            CockpitContrastOutlinedButton(
                text = toggleText,
                onClick = {
                    val nextOpen = !testExpanded
                    testExpanded = nextOpen
                    if (nextOpen) {
                        routeBAvailable = isBtRouteBAvailable()
                        statusNotice = null
                    }
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("bt_test_toggle_btn")
            )
        }
    ) {
        // Compact summary of currently adopted routes for each button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BT_TEST_BUTTONS.forEach { btn ->
                val activeRoute = when (btn.keyCode) {
                    KeyEvent.KEYCODE_MEDIA_NEXT -> settings.btNextRoute
                    KeyEvent.KEYCODE_MEDIA_PREVIOUS -> settings.btPrevRoute
                    else -> settings.btPlayPauseRoute
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                            RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = btn.label(lang),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = btRouteShortLabel(activeRoute),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("bt_adopted_route_${btn.tagSuffix}")
                    )
                }
            }
        }

        AnimatedVisibility(visible = testExpanded) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingsItemDivider()

                // Logic source state banner + Route B availability note
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            (if (logicSourceId == 3) CockpitColors.StatusGood else CockpitColors.StatusWarning)
                                .copy(alpha = 0.12f)
                        )
                        .border(
                            1.dp,
                            (if (logicSourceId == 3) CockpitColors.StatusGood else CockpitColors.StatusWarning)
                                .copy(alpha = 0.35f),
                            RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val sourceExplain = when (lang) {
                        AppLanguage.AR -> when (logicSourceId) {
                            3 -> "مصدر Logic: 3 (بلوتوث مع تركيز)"
                            4099 -> "مصدر Logic: 4099 (بلوتوث بلا تركيز — سيتم إرسال مصافحة واحدة عند الإرسال)"
                            else -> "مصدر Logic: $logicSourceId (سيتم إرسال مصافحة البلوتوث مرة واحدة عند الإرسال)"
                        }
                        AppLanguage.EN -> "Logic source: $logicSourceId" + if (logicSourceId == 3) " (BT focused)" else " (one-shot A2DP acquire on send)"
                        AppLanguage.FA -> "منبع Logic: $logicSourceId"
                    }
                    Text(
                        text = sourceExplain,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!routeBAvailable) {
                        Text(
                            text = when (lang) {
                                AppLanguage.AR -> "المسار B غير متاح"
                                AppLanguage.EN -> "المسار B غير متاح (Route B unavailable)"
                                AppLanguage.FA -> "المسار B غير متاح"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("bt_test_route_b_unavailable")
                        )
                    }
                }

                // Step 1: Pick button (85 / 87 / 88)
                Text(
                    text = when (lang) {
                        AppLanguage.AR -> "1. اختر الزر المراد اختباره:"
                        AppLanguage.EN -> "1. Choose button to test:"
                        AppLanguage.FA -> "1. کلید مورد تست را انتخاب کنید:"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BT_TEST_BUTTONS.forEach { btn ->
                        val isConfirmed = confirmedButtons.contains(btn.keyCode)
                        CockpitModeTile(
                            title = btn.label(lang),
                            subtitle = if (isConfirmed) {
                                when (lang) {
                                    AppLanguage.AR -> "معتمد"
                                    AppLanguage.EN -> "Saved"
                                    AppLanguage.FA -> "ذخیره شد"
                                }
                            } else null,
                            selected = selectedKeyCode == btn.keyCode,
                            onClick = {
                                selectedKeyCode = btn.keyCode
                                dispatchedPair = null
                                statusNotice = null
                                routeBAvailable = isBtRouteBAvailable()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("bt_test_btn_${btn.tagSuffix}")
                        )
                    }
                }

                // Step 2: Pick candidate route (B omitted silently when unavailable)
                Text(
                    text = when (lang) {
                        AppLanguage.AR -> "2. اختر المسار المرشح ثم أرسل التجربة:"
                        AppLanguage.EN -> "2. Choose candidate route then send test:"
                        AppLanguage.FA -> "2. مسیر آزمایشی را انتخاب و ارسال کنید:"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    candidateRoutes.forEach { route ->
                        val failed = failedPairs.contains(selectedKeyCode to route)
                        CockpitModeTile(
                            title = btRouteFullLabel(route, lang),
                            subtitle = if (failed) {
                                when (lang) {
                                    AppLanguage.AR -> "لم ينجح"
                                    AppLanguage.EN -> "Failed"
                                    AppLanguage.FA -> "ناموفق"
                                }
                            } else null,
                            selected = selectedRoute == route,
                            onClick = {
                                selectedRoute = route
                                dispatchedPair = null
                                statusNotice = null
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag(btRouteTestTag(route))
                        )
                    }
                }

                // Step 3: Send button + User Yes/No confirmation
                Button(
                    onClick = {
                        val effectiveRoute = if (selectedRoute == BtControlRoute.B_MEDIA_SESSION && !routeBAvailable) {
                            BtControlRoute.A1_80MS
                        } else {
                            selectedRoute
                        }
                        selectedRoute = effectiveRoute
                        dispatchedPair = selectedKeyCode to effectiveRoute
                        statusNotice = null
                        onTestBtControlButton(selectedKeyCode, effectiveRoute)
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("bt_test_send_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when (lang) {
                            AppLanguage.AR -> "إرسال تجربة (${btRouteShortLabel(selectedRoute)})"
                            AppLanguage.EN -> "Send Test (${btRouteShortLabel(selectedRoute)})"
                            AppLanguage.FA -> "ارسال تست (${btRouteShortLabel(selectedRoute)})"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }

                val testedThisSelection = dispatchedPair == (selectedKeyCode to selectedRoute)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                        .border(
                            1.dp,
                            (if (testedThisSelection) primary else MaterialTheme.colorScheme.outline).copy(alpha = 0.4f),
                            RoundedCornerShape(12.dp)
                        )
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = when (lang) {
                            AppLanguage.AR -> if (testedThisSelection) {
                                "هل تغيّر تشغيل موسيقى الهاتف الآن؟"
                            } else {
                                "أرسل التجربة أولاً ثم أكد النتيجة (نعم / لا):"
                            }
                            AppLanguage.EN -> if (testedThisSelection) {
                                "Did the phone music respond?"
                            } else {
                                "Tap Send Test first, then answer Yes / No:"
                            }
                            AppLanguage.FA -> if (testedThisSelection) {
                                "آیا موسیقی گوشی تغییر کرد؟"
                            } else {
                                "ابتدا تست را ارسال کنید و سپس بله/خیر را بزنید:"
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                val chosenRoute = selectedRoute
                                val chosenKey = selectedKeyCode
                                onAdoptBtControlRoute(chosenKey, chosenRoute)
                                confirmedButtons = confirmedButtons + chosenKey
                                failedPairs = failedPairs - (chosenKey to chosenRoute)
                                dispatchedPair = null
                                statusNotice = when (lang) {
                                    AppLanguage.AR -> "تم اعتماد ${btRouteShortLabel(chosenRoute)} وتفعيله مباشرة"
                                    AppLanguage.EN -> "Adopted ${btRouteShortLabel(chosenRoute)}"
                                    AppLanguage.FA -> "مسیر ${btRouteShortLabel(chosenRoute)} ذخیره شد"
                                }
                                val currentIdx = BT_TEST_BUTTONS.indexOfFirst { it.keyCode == chosenKey }
                                val nextBtn = BT_TEST_BUTTONS.getOrNull(currentIdx + 1)
                                if (nextBtn != null) {
                                    selectedKeyCode = nextBtn.keyCode
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CockpitColors.StatusGood
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("bt_test_judge_yes_btn")
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when (lang) {
                                    AppLanguage.AR -> "نعم، عملت"
                                    AppLanguage.EN -> "Yes, it worked"
                                    AppLanguage.FA -> "بله، کار کرد"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Button(
                            onClick = {
                                val chosenRoute = selectedRoute
                                val chosenKey = selectedKeyCode
                                val updatedFailed = failedPairs + (chosenKey to chosenRoute)
                                failedPairs = updatedFailed
                                dispatchedPair = null
                                val nextCandidate = candidateRoutes.firstOrNull { candidate ->
                                    candidate != chosenRoute && !updatedFailed.contains(chosenKey to candidate)
                                } ?: candidateRoutes.getOrNull(
                                    (candidateRoutes.indexOf(chosenRoute) + 1) % candidateRoutes.size
                                )
                                if (nextCandidate != null) {
                                    selectedRoute = nextCandidate
                                }
                                val allTried = candidateRoutes.all { updatedFailed.contains(chosenKey to it) }
                                statusNotice = if (allTried) {
                                    when (lang) {
                                        AppLanguage.AR -> "تمت تجربة كل المسارات المتاحة لهذا الزر"
                                        AppLanguage.EN -> "All available routes failed for this button"
                                        AppLanguage.FA -> "همه مسیرهای موجود برای این کلید آزمایش شدند"
                                    }
                                } else {
                                    when (lang) {
                                        AppLanguage.AR -> "جرّب الآن المسار التالي: ${btRouteShortLabel(selectedRoute)}"
                                        AppLanguage.EN -> "Now try next route: ${btRouteShortLabel(selectedRoute)}"
                                        AppLanguage.FA -> "اکنون مسیر بعدی را آزمایش کنید: ${btRouteShortLabel(selectedRoute)}"
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("bt_test_judge_no_btn")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when (lang) {
                                    AppLanguage.AR -> "لا، لم تعمل"
                                    AppLanguage.EN -> "No, failed"
                                    AppLanguage.FA -> "خیر، کار نکرد"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (!statusNotice.isNullOrBlank()) {
                        Text(
                            text = statusNotice!!,
                            style = MaterialTheme.typography.labelMedium,
                            color = primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("bt_test_status_notice")
                        )
                    }
                }
            }
        }
    }
}
