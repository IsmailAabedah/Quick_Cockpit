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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.NotificationEventEntity
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.NumeralFormatter
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collect
import androidx.compose.runtime.snapshotFlow

enum class NotificationFilter {
    ALL,
    ACTIVE,
    UNREAD,
    MAINTENANCE,
    HISTORY
}

@Composable
fun NotificationCenterScreen(
    events: List<NotificationEventEntity>,
    filter: NotificationFilter,
    onFilterChange: (NotificationFilter) -> Unit,
    listState: LazyListState,
    anchorEventId: Long?,
    anchorScrollOffset: Int,
    onScrollAnchorChange: (Long?, Int) -> Unit,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onOpenEvent: (NotificationEventEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeEvents = remember(events) { events.filter { it.status == "ACTIVE" } }
    val unreadCount = remember(events) { events.count { !it.isRead } }
    val activeCount = remember(activeEvents) { activeEvents.count { it.category != "MAINTENANCE" } }
    val maintenanceCount = remember(activeEvents) { activeEvents.count { it.category == "MAINTENANCE" } }

    val visibleEvents = remember(events, filter) {
        val selected = when (filter) {
            NotificationFilter.ALL -> events.filter { it.status == "ACTIVE" }
            NotificationFilter.ACTIVE -> events.filter { it.status == "ACTIVE" && it.category != "MAINTENANCE" }
            NotificationFilter.UNREAD -> events.filter { !it.isRead }
            NotificationFilter.MAINTENANCE -> events.filter { it.status == "ACTIVE" && it.category == "MAINTENANCE" }
            NotificationFilter.HISTORY -> events.filter { it.status != "ACTIVE" }
        }
        selected.sortedWith(
            compareBy<NotificationEventEntity> {
                when (it.status) {
                    "ACTIVE" -> 0
                    else -> 1
                }
            }.thenBy {
                when (it.severity) {
                    "CRITICAL" -> 0
                    "WARNING" -> 1
                    else -> 2
                }
            }.thenByDescending { it.createdAtMs }
        )
    }

    val currentVisibleEvents = rememberUpdatedState(visibleEvents)
    LaunchedEffect(listState, filter) {
        val anchorIndex = anchorEventId?.let { id ->
            visibleEvents.indexOfFirst { it.id == id }
        } ?: -1
        if (anchorIndex >= 0) {
            listState.scrollToItem(anchorIndex, anchorScrollOffset)
        }

        // Observe actual user/list movement, not event-list mutations. New events may arrive
        // while details are open; their insertion must not overwrite the saved stable anchor.
        snapshotFlow {
            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }.distinctUntilChanged().collect { (index, offset) ->
            val eventId = currentVisibleEvents.value.getOrNull(index)?.id
            onScrollAnchorChange(eventId, offset)
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Notifications,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = when (settings.language) {
                        AppLanguage.AR -> "مركز الإشعارات"
                        AppLanguage.EN -> "Notifications"
                        AppLanguage.FA -> "مرکز اعلان‌ها"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Surface(
                onClick = {
                    onFilterChange(
                        if (filter == NotificationFilter.HISTORY) NotificationFilter.ALL
                        else NotificationFilter.HISTORY
                    )
                },
                shape = RoundedCornerShape(9.dp),
                color = if (filter == NotificationFilter.HISTORY) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(15.dp))
                    Text(
                        text = when (settings.language) {
                            AppLanguage.AR -> "السجل"
                            AppLanguage.EN -> "History"
                            AppLanguage.FA -> "سوابق"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = filter == NotificationFilter.ALL,
                onClick = { onFilterChange(NotificationFilter.ALL) },
                label = { Text(label(settings.language, "الكل", "All", "همه") + " " + activeEvents.size) }
            )
            FilterChip(
                selected = filter == NotificationFilter.ACTIVE,
                onClick = { onFilterChange(NotificationFilter.ACTIVE) },
                label = { Text(label(settings.language, "النشطة", "Active", "فعال") + " " + activeCount) }
            )
            FilterChip(
                selected = filter == NotificationFilter.UNREAD,
                onClick = { onFilterChange(NotificationFilter.UNREAD) },
                label = { Text(label(settings.language, "غير المقروءة", "Unread", "خوانده‌نشده") + " " + unreadCount) }
            )
            FilterChip(
                selected = filter == NotificationFilter.MAINTENANCE,
                onClick = { onFilterChange(NotificationFilter.MAINTENANCE) },
                label = { Text(label(settings.language, "الصيانة", "Maintenance", "سرویس") + " " + maintenanceCount) }
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("notification_event_list"),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (visibleEvents.isEmpty()) {
                item(key = "empty_notifications") {
                    EmptyNotificationsState(filter = filter, language = settings.language)
                }
            } else {
                items(visibleEvents, key = { it.id }) { event ->
                    NotificationEventRow(
                        event = event,
                        language = settings.language,
                        settings = settings,
                        strings = strings,
                        onClick = { onOpenEvent(event) }
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationEventRow(
    event: NotificationEventEntity,
    language: AppLanguage,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onClick: () -> Unit
) {
    val active = event.status == "ACTIVE"
    val title = notificationTitle(event, language, strings)
    val subtitle = buildString {
        append(event.message)
        if (event.targetSubId?.isNotBlank() == true && event.targetEntityId == "tpms") {
            append(" · ")
            append(wheelNames(event.targetSubId, language))
        }
        if (event.source == "EXPERIMENTAL") {
            append(" · ")
            append(label(language, "تنبيه احتمالي غير مؤكد", "Heuristic reminder; not definitive", "یادآور احتمالی و غیرقطعی"))
        }
    }.ifBlank { event.details }
    val severityColor = when {
        event.source == "EXPERIMENTAL" -> MaterialTheme.colorScheme.tertiary
        event.severity == "CRITICAL" -> MaterialTheme.colorScheme.error
        event.severity == "WARNING" -> Color(0xFFD18A19)
        else -> MaterialTheme.colorScheme.primary
    }
    val leadingIcon = when {
        event.category == "MAINTENANCE" -> Icons.Filled.Build
        event.status != "ACTIVE" -> Icons.Filled.CheckCircle
        event.severity == "CRITICAL" || event.severity == "WARNING" -> Icons.Filled.Warning
        else -> Icons.Filled.Info
    }

    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag("notification_event_" + event.id),
        shape = RoundedCornerShape(11.dp),
        color = if (!event.isRead) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.30f)
        else MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (!event.isRead) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Box(
                modifier = Modifier.size(34.dp).clip(RoundedCornerShape(9.dp))
                    .background(severityColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(leadingIcon, contentDescription = null, tint = severityColor, modifier = Modifier.size(18.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        title,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (!event.isRead) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!event.isRead) {
                        Box(
                            modifier = Modifier.size(7.dp).clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
                if (subtitle.isNotBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        NumeralFormatter.formatTime(event.createdAtMs, settings.use24HourClock, settings.numeralStyle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("·", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        when (event.status) {
                            "ACTIVE" -> label(language, "قيد المتابعة", "Ongoing", "در حال پیگیری")
                            "RESOLVED" -> label(language, "تمت المعالجة", "Resolved", "رسیدگی‌شده")
                            "CANCELLED" -> label(language, "أُلغي", "Cancelled", "لغوشده")
                            else -> label(language, "سجل سابق", "Previous record", "سابقه")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) severityColor else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (event.source == "EXPERIMENTAL") {
                        Text(
                            label(language, "تجريبي", "Experimental", "آزمایشی"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyNotificationsState(filter: NotificationFilter, language: AppLanguage) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 30.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            if (filter == NotificationFilter.HISTORY) Icons.Filled.History else Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier.size(34.dp)
        )
        Text(
            when (filter) {
                NotificationFilter.HISTORY -> label(language, "لا توجد أحداث سابقة", "No previous events", "رویداد قبلی وجود ندارد")
                NotificationFilter.UNREAD -> label(language, "لا توجد إشعارات غير مقروءة", "No unread notifications", "اعلان خوانده‌نشده‌ای نیست")
                NotificationFilter.MAINTENANCE -> label(language, "لا توجد تذكيرات صيانة", "No maintenance reminders", "یادآور سرویسی وجود ندارد")
                else -> label(language, "لا توجد إشعارات قيد المتابعة", "Nothing needs attention", "اعلانی برای پیگیری نیست")
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private fun notificationTitle(
    event: NotificationEventEntity,
    language: AppLanguage,
    strings: CockpitStrings
): String {
    if (event.category == "MAINTENANCE") {
        return strings.maintNames[event.title] ?: event.title
    }
    if (event.category == "SYSTEM" && event.eventType == "MAINTENANCE_BACKUP_FAILED") {
        return label(language, "فشل النسخ الاحتياطي للصيانة", "Maintenance backup failed", "پشتیبان‌گیری سرویس ناموفق بود")
    }
    return when (event.eventType) {
        "DOOR_FL_OPEN" -> label(language, "الباب الأمامي الأيسر مفتوح", "Front-left door open", "درِ جلو چپ باز است")
        "DOOR_FR_OPEN" -> label(language, "الباب الأمامي الأيمن مفتوح", "Front-right door open", "درِ جلو راست باز است")
        "DOOR_RL_OPEN" -> label(language, "الباب الخلفي الأيسر مفتوح", "Rear-left door open", "درِ عقب چپ باز است")
        "DOOR_RR_OPEN" -> label(language, "الباب الخلفي الأيمن مفتوح", "Rear-right door open", "درِ عقب راست باز است")
        "TRUNK_OPEN" -> label(language, "صندوق الأمتعة مفتوح", "Trunk open", "صندوق عقب باز است")
        "DANGEROUS_DOOR_WHILE_MOVING" -> label(language, "باب مفتوح أثناء الحركة", "Door open while moving", "در هنگام حرکت باز است")
        "DANGEROUS_TRUNK_WHILE_MOVING" -> label(language, "صندوق الأمتعة مفتوح أثناء الحركة", "Trunk open while moving", "صندوق عقب هنگام حرکت باز است")
        "DRIVER_SEATBELT_UNBUCKLED", "DANGEROUS_SEATBELT_WHILE_MOVING" -> label(language, "حزام أمان السائق غير مربوط", "Driver seatbelt unfastened", "کمربند راننده بسته نیست")
        "HANDBRAKE_WHILE_MOVING" -> label(language, "فرامل اليد مفعّلة أثناء الحركة", "Handbrake engaged while moving", "ترمز دستی هنگام حرکت فعال است")
        "ENGINE_RUNNING_DOOR_OPEN" -> label(language, "المحرك يعمل وأحد الأبواب مفتوح", "Engine running with a door open", "موتور روشن است و یک در باز است")
        "TPMS_LOW_PRESSURE" -> label(language, "انخفاض ضغط إطار", "Tyre pressure low", "فشار تایر پایین است")
        "TPMS_HIGH_PRESSURE" -> label(language, "ارتفاع ضغط إطار", "Tyre pressure high", "فشار تایر بالا است")
        "TPMS_HIGH_TEMP" -> label(language, "ارتفاع حرارة إطار", "Tyre temperature high", "دمای تایر بالا است")
        "TPMS_LEAK" -> label(language, "رصد تسرب في إطار", "Tyre leak detected", "نشتی تایر شناسایی شد")
        "TPMS_SENSOR_ERROR" -> label(language, "خلل في حساس ضغط الإطار", "Tyre sensor fault", "خطای حسگر تایر")
        "TPMS_LOW_BATTERY" -> label(language, "بطارية حساس الإطار منخفضة", "Tyre sensor battery low", "باتری حسگر تایر ضعیف است")
        "TRANSMISSION_WARNING" -> label(language, "تحذير ناقل الحركة CVT", "CVT transmission warning", "هشدار گیربکس CVT")
        "OVERSPEED" -> label(language, "تجاوز السرعة المحددة", "Speed limit exceeded", "سرعت از حد مجاز بیشتر است")
        "LIGHTS_LEFT_ON" -> label(language, "الإنارة الخارجية ما زالت تعمل", "Exterior lights left on", "چراغ‌های بیرونی روشن مانده‌اند")
        "REMOTE_KEY_LEFT_EXPERIMENTAL" -> label(language, "تذكير المفتاح الذكي (تجريبي)", "Smart-key reminder (experimental)", "یادآور کلید هوشمند (آزمایشی)")
        else -> event.title.ifBlank { event.message }
    }
}

private fun wheelNames(codes: String, language: AppLanguage): String =
    codes.split(",").mapNotNull { code ->
        when (code.trim()) {
            "FL" -> label(language, "أمامي أيسر", "Front left", "جلو چپ")
            "FR" -> label(language, "أمامي أيمن", "Front right", "جلو راست")
            "RL" -> label(language, "خلفي أيسر", "Rear left", "عقب چپ")
            "RR" -> label(language, "خلفي أيمن", "Rear right", "عقب راست")
            else -> null
        }
    }.joinToString("، ")

private fun label(language: AppLanguage, ar: String, en: String, fa: String): String =
    when (language) {
        AppLanguage.AR -> ar
        AppLanguage.EN -> en
        AppLanguage.FA -> fa
    }
