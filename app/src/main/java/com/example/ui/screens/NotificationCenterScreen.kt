package com.example.ui.screens

import com.example.ui.touch.touchFeedbackClickable
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CockpitIconContainer
import com.example.ui.components.CockpitInlineDataRow
import com.example.ui.components.CockpitInlineSeparator
import com.example.ui.components.CockpitSegmentedTab

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.NotificationEventEntity
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.LocalCockpitSemanticColors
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
    scrollRequestId: Int = 0,
    onScrollAnchorChange: (Long?, Int) -> Unit,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onOpenEvent: (NotificationEventEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val counts = remember(events) { NotificationCenterPolicy.counts(events) }
    val visibleEvents = remember(events, filter) {
        NotificationCenterPolicy.visibleEvents(events, filter)
    }

    val currentVisibleEvents = rememberUpdatedState(visibleEvents)
    LaunchedEffect(listState, filter, scrollRequestId) {
        val anchorIndex = anchorEventId?.let { id ->
            visibleEvents.indexOfFirst { it.id == id }
        } ?: -1
        if (anchorIndex >= 0) {
            listState.scrollToItem(anchorIndex, anchorScrollOffset)
        } else if (scrollRequestId > 0) {
            listState.scrollToItem(0)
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
        // The filters are the page header: no separate title block wastes vertical room.
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CockpitSegmentedTab(
                label = label(settings.language, "الكل", "All", "همه") + " " + counts.all,
                selected = filter == NotificationFilter.ALL,
                onClick = { onFilterChange(NotificationFilter.ALL) },
                modifier = Modifier.testTag("notification_filter_all")
            )
            CockpitSegmentedTab(
                label = label(settings.language, "النشطة", "Active", "فعال") + " " + counts.active,
                selected = filter == NotificationFilter.ACTIVE,
                onClick = { onFilterChange(NotificationFilter.ACTIVE) },
                modifier = Modifier.testTag("notification_filter_active")
            )
            CockpitSegmentedTab(
                label = label(settings.language, "غير المقروءة", "Unread", "خوانده‌نشده") + " " + counts.unread,
                selected = filter == NotificationFilter.UNREAD,
                onClick = { onFilterChange(NotificationFilter.UNREAD) },
                modifier = Modifier.testTag("notification_filter_unread")
            )
            CockpitSegmentedTab(
                label = label(settings.language, "الصيانة", "Maintenance", "سرویس") + " " + counts.maintenance,
                selected = filter == NotificationFilter.MAINTENANCE,
                onClick = { onFilterChange(NotificationFilter.MAINTENANCE) },
                modifier = Modifier.testTag("notification_filter_maintenance")
            )
            CockpitSegmentedTab(
                label = label(settings.language, "السجل", "History", "سوابق") + " " + counts.history,
                selected = filter == NotificationFilter.HISTORY,
                onClick = { onFilterChange(NotificationFilter.HISTORY) },
                leadingIcon = { Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(15.dp)) },
                modifier = Modifier.testTag("notification_filter_history")
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("notification_event_list"),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (visibleEvents.isEmpty()) {
                item(key = "empty_notifications") {
                    Box(
                        modifier = Modifier
                            .fillParentMaxSize()
                            .testTag("notification_empty_state_viewport"),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyNotificationsState(
                            filter = filter,
                            language = settings.language
                        )
                    }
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
    val semantic = LocalCockpitSemanticColors.current
    val active = event.status == "ACTIVE"
    val unread = active && !event.isRead
    val title = notificationTitle(event, language, strings)
    val subtitle = buildString {
        append(event.message)
        if (event.targetSubId?.isNotBlank() == true && event.targetEntityId == "tpms") {
            append(" (")
            append(wheelNames(event.targetSubId, language))
            append(")")
        }
        if (event.source == "EXPERIMENTAL") {
            append(" (")
            append(label(language, "تنبيه احتمالي غير مؤكد", "Heuristic reminder; not definitive", "یادآور احتمالی و غیرقطعی"))
            append(")")
        }
    }.ifBlank { event.details }
    val severityColor = when {
        event.source == "EXPERIMENTAL" -> MaterialTheme.colorScheme.tertiary
        event.severity == "CRITICAL" -> MaterialTheme.colorScheme.error
        event.severity == "WARNING" -> semantic.warning
        else -> MaterialTheme.colorScheme.primary
    }
    val leadingIcon = when {
        event.category == "MAINTENANCE" -> Icons.Filled.Build
        event.status != "ACTIVE" -> Icons.Filled.CheckCircle
        event.severity == "CRITICAL" || event.severity == "WARNING" -> Icons.Filled.Warning
        else -> Icons.Filled.Info
    }

    CockpitGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("notification_event_" + event.id)
            .touchFeedbackClickable(role = Role.Button, onClick = onClick),
        accentColor = severityColor,
        highlighted = unread,
        contentPadding = 9.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            CockpitIconContainer(
                containerSize = 34.dp,
                highlighted = unread,
                contentPadding = 7.dp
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
                        text = title,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("notification_event_title_${event.id}"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (unread) FontWeight.Bold else FontWeight.SemiBold,
                        softWrap = true
                    )
                    if (unread) {
                        Box(
                            modifier = Modifier.size(7.dp).clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        modifier = Modifier.testTag("notification_event_message_${event.id}"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        softWrap = true
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CockpitInlineDataRow(
                        items = listOf(
                            NumeralFormatter.formatDate(event.createdAtMs, settings.calendarType, language, settings.numeralStyle),
                            NumeralFormatter.formatTime(event.createdAtMs, settings.use24HourClock, settings.numeralStyle)
                        ),
                        modifier = Modifier.weight(1.1f),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        separatorHeight = 8.dp,
                        itemGap = 4.dp
                    )
                    CockpitInlineSeparator(height = 9.dp)
                    Text(
                        when (event.status) {
                            "ACTIVE" -> label(language, "قيد المتابعة", "Ongoing", "در حال پیگیری")
                            "RESOLVED" -> label(language, "تمت المعالجة", "Resolved", "رسیدگی‌شده")
                            "CANCELLED" -> label(language, "أُلغي", "Cancelled", "لغوشده")
                            else -> label(language, "سجل سابق", "Previous record", "سابقه")
                        },
                        modifier = Modifier.weight(0.85f),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) severityColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    if (event.source == "EXPERIMENTAL") {
                        CockpitInlineSeparator(height = 9.dp)
                        Text(
                            label(language, "تجريبي", "Experimental", "آزمایشی"),
                            modifier = Modifier.weight(0.7f),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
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
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 30.dp, horizontal = 16.dp)
            .testTag("notification_empty_state"),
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
        "DRIVER_SEATBELT_UNBUCKLED" -> label(language, "حزام أمان السائق غير مربوط", "Driver seatbelt unfastened", "کمربند راننده بسته نیست")
        "DANGEROUS_SEATBELT_WHILE_MOVING" -> label(language, "حزام السائق غير مربوط أثناء الحركة", "Seat belt is unfastened while moving", "کمربند راننده هنگام حرکت بسته نیست")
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
