package com.example.ui.feedback

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AppLanguage
import com.example.ui.theme.LocalCockpitSemanticColors
import kotlinx.coroutines.delay

enum class LauncherFeedbackKind {
    SUCCESS,
    ERROR,
    WARNING,
    INFO
}

enum class LauncherFeedbackMessage {
    TRIP_STARTED,
    TRIP_SAVED,
    TRIP_NOT_ACTIVE,
    TRIP_NEW_STARTED,
    TRIPS_CLEARED,
    TRIPS_CLEAR_FAILED,
    TRIPS_EMPTY,
    TRIP_DELETED,
    TRIP_DELETE_FAILED,
    TRIP_ACTION_FAILED,
    FUEL_SAVED,
    FUEL_DELETED,
    FUEL_ACTION_FAILED,
    MAINTENANCE_ITEM_ADDED,
    MAINTENANCE_SETTINGS_SAVED,
    MAINTENANCE_NOTIFICATIONS_ENABLED,
    MAINTENANCE_NOTIFICATIONS_DISABLED,
    MAINTENANCE_RECORDED,
    MAINTENANCE_RECORD_UPDATED,
    MAINTENANCE_ACTION_FAILED,
    NAV_DESTINATION_SAVED,
    NAV_DESTINATION_DELETED,
    NAV_DESTINATION_SAVE_FAILED,
    NAV_DESTINATION_DELETE_FAILED,
    NO_NAV_APP,
    NAV_SEARCH_UNSUPPORTED,
    NAV_ACCESSIBILITY_REQUIRED,
    NAV_SEARCH_AUTOMATION_FAILED,
    GPS_SEARCHING,
    APP_FAVORITE_ADDED,
    APP_FAVORITE_REMOVED,
    APP_FAVORITE_FAILED,
    APP_LAUNCH_FAILED,
    APP_INFO_FAILED,
    RADIO_FAVORITE_ADDED,
    RADIO_FAVORITE_REMOVED,
    RADIO_FAVORITE_FAILED,
    PHONE_FAVORITE_ADDED,
    PHONE_FAVORITE_UPDATED,
    PHONE_FAVORITE_REMOVED,
    PHONE_FAVORITE_INVALID,
    PHONE_FAVORITE_DUPLICATE,
    PHONE_FAVORITE_FAILED,
    PHONE_CONTROL_UNAVAILABLE,
    PHONE_NUMBER_INVALID,
    SETTINGS_RESET,
    SETTINGS_RESET_FAILED,
    SETTINGS_SAVE_FAILED,
    AUDIO_EQ_APPLIED,
    AUDIO_UNAVAILABLE,
    AUDIO_RESTORED,
    AUDIO_RESTORE_FAILED,
    MCU_WRITE_UNCONFIRMED,
    WRITE_SETTINGS_REQUIRED,
    NO_SAVED_BRIGHTNESS,
    FLOATING_ENABLED,
    FLOATING_DISABLED,
    OVERLAY_REQUIRED,
    FLOATING_SERVICE_FAILED,
    ACCESSIBILITY_SETTINGS_FAILED,
    ALERT_HISTORY_CLEARED,
    ALERT_HISTORY_EMPTY,
    ZIP_READY,
    ZIP_FAILED,
    USB_EXPORT_OK,
    USB_EXPORT_MISSING,
    USB_EXPORT_FAILED,
    LOGS_CLEARED,
    LOGS_CLEAR_FAILED,
    APK_INSTALLER_OPENED,
    APK_LAUNCH_FAILED,
    APK_READ_FAILED,
    FACTORY_EXIT_FALLBACK,
    SIMULATION_ENABLED,
    SIMULATION_DISABLED,
    OPERATION_FAILED,
    LAYOUT_APPLIED,
    PHONE_LINK_UNAVAILABLE
}

data class LauncherFeedbackEvent(
    val id: Long,
    val kind: LauncherFeedbackKind,
    val message: String,
    val durationMs: Long = when (kind) {
        LauncherFeedbackKind.SUCCESS -> 2_100L
        LauncherFeedbackKind.INFO -> 2_200L
        LauncherFeedbackKind.WARNING -> 3_000L
        LauncherFeedbackKind.ERROR -> 3_300L
    }
)

private data class LauncherFeedbackTextLayout(
    val visibleText: String,
    val width: Dp
)

private fun truncateFeedbackMessage(
    message: String,
    maxWidthPx: Int,
    fontSizePx: Float
): String {
    // Reserve one em for the ellipsis and a small safety inset. The 0.62em estimate
    // deliberately errs on the safe side when a message reaches the width cap.
    val availableWidthPx = (maxWidthPx - fontSizePx - 4f).coerceAtLeast(fontSizePx)
    var usedWidthPx = 0f
    var endIndex = 0

    while (endIndex < message.length) {
        val codePoint = Character.codePointAt(message, endIndex)
        val codePointLength = Character.charCount(codePoint)
        val characterType = Character.getType(codePoint)
        val advance = when (characterType) {
            Character.NON_SPACING_MARK.toInt(),
            Character.COMBINING_SPACING_MARK.toInt(),
            Character.ENCLOSING_MARK.toInt() -> 0f
            else -> if (Character.isWhitespace(codePoint)) {
                fontSizePx * 0.30f
            } else {
                fontSizePx * 0.62f
            }
        }
        if (usedWidthPx + advance > availableWidthPx) break
        usedWidthPx += advance
        endIndex += codePointLength
    }

    var prefix = message.substring(0, endIndex).trimEnd()
    val lastWhitespace = prefix.indexOfLast { it.isWhitespace() }
    if (lastWhitespace >= (prefix.length * 0.65f).toInt()) {
        prefix = prefix.substring(0, lastWhitespace).trimEnd()
    }
    if (prefix.isEmpty()) prefix = message.take(1)
    return "$prefix…"
}

/**
 * An active error or warning must remain visible for its full display window.
 * Higher-priority feedback can replace it, and any new event may replace an expired one.
 */
object LauncherFeedbackPolicy {
    fun shouldReplace(
        currentKind: LauncherFeedbackKind,
        incomingKind: LauncherFeedbackKind,
        currentAgeMs: Long,
        currentDurationMs: Long
    ): Boolean {
        if (currentAgeMs >= currentDurationMs) return true
        return priority(incomingKind) >= priority(currentKind)
    }

    private fun priority(kind: LauncherFeedbackKind): Int = when (kind) {
        LauncherFeedbackKind.ERROR -> 4
        LauncherFeedbackKind.WARNING -> 3
        LauncherFeedbackKind.SUCCESS -> 2
        LauncherFeedbackKind.INFO -> 1
    }
}

object LauncherFeedbackText {
    fun resolve(message: LauncherFeedbackMessage, language: AppLanguage): String {
        val words = when (message) {
            LauncherFeedbackMessage.TRIP_STARTED -> Triple("بدأ تسجيل الرحلة", "Trip recording started", "ثبت سفر آغاز شد")
            LauncherFeedbackMessage.TRIP_SAVED -> Triple("تم حفظ الرحلة بنجاح", "Trip saved successfully", "سفر با موفقیت ذخیره شد")
            LauncherFeedbackMessage.TRIP_NOT_ACTIVE -> Triple("لا توجد رحلة نشطة لإنهائها", "There is no active trip to finish", "سفر فعالی برای پایان دادن وجود ندارد")
            LauncherFeedbackMessage.TRIP_NEW_STARTED -> Triple("تم حفظ الرحلة السابقة وبدء رحلة جديدة", "Previous trip saved and a new trip started", "سفر قبلی ذخیره شد و سفر جدید آغاز شد")
            LauncherFeedbackMessage.TRIPS_CLEARED -> Triple("تم مسح سجل الرحلات", "Trip history cleared", "تاریخچه سفرها پاک شد")
            LauncherFeedbackMessage.TRIPS_CLEAR_FAILED -> Triple("تعذر مسح سجل الرحلات", "Unable to clear trip history", "پاک کردن تاریخچه سفرها ممکن نشد")
            LauncherFeedbackMessage.TRIPS_EMPTY -> Triple("لا توجد رحلات محفوظة لمسحها", "There are no saved trips to clear", "سفر ذخیره‌شده‌ای برای پاک کردن وجود ندارد")
            LauncherFeedbackMessage.TRIP_DELETED -> Triple("تم حذف الرحلة", "Trip deleted", "سفر حذف شد")
            LauncherFeedbackMessage.TRIP_DELETE_FAILED -> Triple("تعذر حذف الرحلة", "Unable to delete trip", "حذف سفر ممکن نشد")
            LauncherFeedbackMessage.TRIP_ACTION_FAILED -> Triple("تعذر تنفيذ عملية الرحلة", "Unable to complete the trip operation", "انجام عملیات سفر ممکن نشد")
            LauncherFeedbackMessage.FUEL_SAVED -> Triple("تم حفظ سجل تعبئة الوقود", "Fuel entry saved", "سوخت‌گیری ذخیره شد")
            LauncherFeedbackMessage.FUEL_DELETED -> Triple("تم حذف سجل الوقود", "Fuel entry deleted", "سابقه سوخت حذف شد")
            LauncherFeedbackMessage.FUEL_ACTION_FAILED -> Triple("تعذر حفظ أو تحديث سجل الوقود", "Unable to save or update the fuel entry", "ذخیره یا به‌روزرسانی سابقه سوخت ممکن نشد")
            LauncherFeedbackMessage.MAINTENANCE_ITEM_ADDED -> Triple("تمت إضافة بند الصيانة", "Maintenance item added", "مورد سرویس اضافه شد")
            LauncherFeedbackMessage.MAINTENANCE_SETTINGS_SAVED -> Triple("تم حفظ إعدادات الصيانة", "Maintenance settings saved", "تنظیمات سرویس ذخیره شد")
            LauncherFeedbackMessage.MAINTENANCE_NOTIFICATIONS_ENABLED -> Triple("تم تفعيل تذكيرات الصيانة", "Maintenance reminders enabled", "یادآورهای سرویس فعال شد")
            LauncherFeedbackMessage.MAINTENANCE_NOTIFICATIONS_DISABLED -> Triple("تم تعطيل تذكيرات الصيانة", "Maintenance reminders disabled", "یادآورهای سرویس غیرفعال شد")
            LauncherFeedbackMessage.MAINTENANCE_RECORDED -> Triple("تم تسجيل الصيانة وحفظها في الأرشيف", "Service recorded and saved to history", "سرویس ثبت و در بایگانی ذخیره شد")
            LauncherFeedbackMessage.MAINTENANCE_RECORD_UPDATED -> Triple("تم تحديث سجل الصيانة", "Maintenance record updated", "سابقه سرویس به‌روزرسانی شد")
            LauncherFeedbackMessage.MAINTENANCE_ACTION_FAILED -> Triple("تعذر حفظ بيانات الصيانة", "Unable to save maintenance data", "ذخیره اطلاعات سرویس ممکن نشد")
            LauncherFeedbackMessage.NAV_DESTINATION_SAVED -> Triple("تمت إضافة الوجهة إلى المفضلة", "Destination saved to favorites", "مقصد به برگزیده‌ها اضافه شد")
            LauncherFeedbackMessage.NAV_DESTINATION_DELETED -> Triple("تم حذف الوجهة المحفوظة", "Saved destination deleted", "مقصد ذخیره‌شده حذف شد")
            LauncherFeedbackMessage.NAV_DESTINATION_SAVE_FAILED -> Triple("تعذر حفظ الوجهة؛ ربما كانت مكررة أو اكتمل العدد المسموح", "Destination could not be saved; it may be a duplicate or the list may be full", "ذخیره مقصد ممکن نشد؛ شاید تکراری باشد یا ظرفیت فهرست تکمیل شده باشد")
            LauncherFeedbackMessage.NAV_DESTINATION_DELETE_FAILED -> Triple("تعذر حذف الوجهة", "Unable to delete destination", "حذف مقصد ممکن نشد")
            LauncherFeedbackMessage.NO_NAV_APP -> Triple("لا يوجد تطبيق ملاحة متاح", "No navigation app is available", "برنامه مسیریابی در دسترس نیست")
            LauncherFeedbackMessage.NAV_SEARCH_UNSUPPORTED -> Triple("تطبيق الملاحة المختار لا يتيح البحث النصي بهذه الطريقة", "The selected navigation app does not support this search method", "برنامه مسیریابی انتخاب‌شده از این روش جست‌وجو پشتیبانی نمی‌کند")
            LauncherFeedbackMessage.NAV_ACCESSIBILITY_REQUIRED -> Triple("لتشغيل البحث داخل نشان أو بلد، فعّل خدمة إمكانية الوصول لكويك كوكبيت", "Enable Quick Cockpit Accessibility to enter searches in Neshan or Balad", "برای وارد کردن جست‌وجو در نشان یا بلد، دسترس‌پذیری کوئیک کاکپیت را فعال کنید")
            LauncherFeedbackMessage.NAV_SEARCH_AUTOMATION_FAILED -> Triple("تعذر تحديد حقل البحث في تطبيق الخرائط؛ افتح البحث فيه يدوياً", "Could not safely identify the map app's search field; open search manually", "تشخیص ایمن کادر جست‌وجو ممکن نشد؛ جست‌وجو را در برنامه نقشه دستی باز کنید")
            LauncherFeedbackMessage.GPS_SEARCHING -> Triple("جارٍ البحث عن إشارة GPS", "Searching for a GPS signal", "در حال جست‌وجوی سیگنال GPS")
            LauncherFeedbackMessage.APP_FAVORITE_ADDED -> Triple("تمت إضافة التطبيق إلى المفضلة", "App added to favorites", "برنامه به برگزیده‌ها اضافه شد")
            LauncherFeedbackMessage.APP_FAVORITE_REMOVED -> Triple("تمت إزالة التطبيق من المفضلة", "App removed from favorites", "برنامه از برگزیده‌ها حذف شد")
            LauncherFeedbackMessage.APP_FAVORITE_FAILED -> Triple("تعذر تحديث مفضلة التطبيقات", "Unable to update app favorites", "به‌روزرسانی برگزیده‌های برنامه ممکن نشد")
            LauncherFeedbackMessage.APP_LAUNCH_FAILED -> Triple("تعذر تشغيل التطبيق أو المصدر المطلوب", "Unable to launch the selected app or source", "اجرای برنامه یا منبع انتخابی ممکن نشد")
            LauncherFeedbackMessage.APP_INFO_FAILED -> Triple("تعذر فتح معلومات التطبيق", "Unable to open app information", "باز کردن اطلاعات برنامه ممکن نشد")
            LauncherFeedbackMessage.RADIO_FAVORITE_ADDED -> Triple("تمت إضافة المحطة إلى المفضلة", "Station added to favorites", "ایستگاه به برگزیده‌ها اضافه شد")
            LauncherFeedbackMessage.RADIO_FAVORITE_REMOVED -> Triple("تم حذف المحطة من المفضلة", "Station removed from favorites", "ایستگاه از برگزیده‌ها حذف شد")
            LauncherFeedbackMessage.RADIO_FAVORITE_FAILED -> Triple("تعذر تحديث محطات الراديو المفضلة", "Unable to update radio favorites", "به‌روزرسانی ایستگاه‌های برگزیده رادیو ممکن نشد")
            LauncherFeedbackMessage.PHONE_FAVORITE_ADDED -> Triple("تمت إضافة الرقم إلى المفضلة", "Number added to favorites", "شماره به برگزیده‌ها اضافه شد")
            LauncherFeedbackMessage.PHONE_FAVORITE_UPDATED -> Triple("تم تحديث جهة الاتصال المفضلة", "Favorite contact updated", "مخاطب برگزیده به‌روزرسانی شد")
            LauncherFeedbackMessage.PHONE_FAVORITE_REMOVED -> Triple("تم حذف جهة الاتصال من المفضلة", "Contact removed from favorites", "مخاطب از برگزیده‌ها حذف شد")
            LauncherFeedbackMessage.PHONE_FAVORITE_INVALID -> Triple("يرجى إدخال اسم ورقم هاتف صالحين", "Enter a valid name and phone number", "نام و شماره تلفن معتبر وارد کنید")
            LauncherFeedbackMessage.PHONE_FAVORITE_DUPLICATE -> Triple("هذا الرقم موجود بالفعل في المفضلة", "This number is already in favorites", "این شماره از قبل در برگزیده‌ها وجود دارد")
            LauncherFeedbackMessage.PHONE_FAVORITE_FAILED -> Triple("تعذر حفظ جهة الاتصال المفضلة", "Unable to save the favorite contact", "ذخیره مخاطب برگزیده ممکن نشد")
            LauncherFeedbackMessage.PHONE_CONTROL_UNAVAILABLE -> Triple("التحكم المباشر بالهاتف غير متاح حالياً", "Direct phone control is currently unavailable", "کنترل مستقیم تلفن در حال حاضر در دسترس نیست")
            LauncherFeedbackMessage.PHONE_NUMBER_INVALID -> Triple("رقم الهاتف غير صالح", "Invalid phone number", "شماره تلفن معتبر نیست")
            LauncherFeedbackMessage.SETTINGS_RESET -> Triple("تمت إعادة ضبط إعدادات اللانشر", "Launcher settings reset", "تنظیمات لانچر بازنشانی شد")
            LauncherFeedbackMessage.SETTINGS_RESET_FAILED -> Triple("تعذرت إعادة ضبط إعدادات اللانشر", "Unable to reset launcher settings", "بازنشانی تنظیمات لانچر ممکن نشد")
            LauncherFeedbackMessage.SETTINGS_SAVE_FAILED -> Triple("تعذر حفظ الإعدادات", "Unable to save settings", "ذخیره تنظیمات ممکن نشد")
            LauncherFeedbackMessage.AUDIO_EQ_APPLIED -> Triple("تم تطبيق إعداد الصوت", "Audio preset applied", "پیش‌تنظیم صدا اعمال شد")
            LauncherFeedbackMessage.AUDIO_UNAVAILABLE -> Triple("تعذر تطبيق إعداد الصوت", "Unable to apply the audio preset", "اعمال پیش‌تنظیم صدا ممکن نشد")
            LauncherFeedbackMessage.AUDIO_RESTORED -> Triple("تمت استعادة إعدادات الصوت", "Audio settings restored", "تنظیمات صدا بازیابی شد")
            LauncherFeedbackMessage.AUDIO_RESTORE_FAILED -> Triple("تعذرت استعادة إعدادات الصوت", "Unable to restore audio settings", "بازیابی تنظیمات صدا ممکن نشد")
            LauncherFeedbackMessage.MCU_WRITE_UNCONFIRMED -> Triple("لم تؤكد وحدة التحكم تطبيق الإعداد", "The vehicle controller did not confirm the setting", "واحد کنترل، اعمال تنظیم را تأیید نکرد")
            LauncherFeedbackMessage.WRITE_SETTINGS_REQUIRED -> Triple("يرجى منح صلاحية تعديل إعدادات النظام", "Grant permission to modify system settings", "مجوز تغییر تنظیمات سیستم را بدهید")
            LauncherFeedbackMessage.NO_SAVED_BRIGHTNESS -> Triple("لا يوجد مستوى سطوع سابق محفوظ لاستعادته", "No previously saved brightness level is available", "سطح روشنایی ذخیره‌شده‌ای برای بازیابی وجود ندارد")
            LauncherFeedbackMessage.FLOATING_ENABLED -> Triple("تم تفعيل زر الرجوع العائم", "Floating return button enabled", "دکمه بازگشت شناور فعال شد")
            LauncherFeedbackMessage.FLOATING_DISABLED -> Triple("تم تعطيل زر الرجوع العائم", "Floating return button disabled", "دکمه بازگشت شناور غیرفعال شد")
            LauncherFeedbackMessage.OVERLAY_REQUIRED -> Triple("يرجى منح صلاحية الظهور فوق التطبيقات", "Grant permission to display over other apps", "مجوز نمایش روی برنامه‌های دیگر را بدهید")
            LauncherFeedbackMessage.FLOATING_SERVICE_FAILED -> Triple("تعذر تشغيل خدمة زر الرجوع العائم", "Unable to start the floating return service", "راه‌اندازی سرویس دکمه بازگشت شناور ممکن نشد")
            LauncherFeedbackMessage.ACCESSIBILITY_SETTINGS_FAILED -> Triple("تعذر فتح إعدادات إمكانية الوصول", "Unable to open Accessibility settings", "باز کردن تنظیمات دسترس‌پذیری ممکن نشد")
            LauncherFeedbackMessage.ALERT_HISTORY_CLEARED -> Triple("تم مسح سجل التنبيهات السابقة", "Previous alert history cleared", "تاریخچه هشدارهای قبلی پاک شد")
            LauncherFeedbackMessage.ALERT_HISTORY_EMPTY -> Triple("لا توجد تنبيهات سابقة لمسحها", "There are no previous alerts to clear", "هشدار قبلی‌ای برای پاک کردن وجود ندارد")
            LauncherFeedbackMessage.ZIP_READY -> Triple("تم تجهيز ملف التشخيص", "Diagnostic archive prepared", "بایگانی عیب‌یابی آماده شد")
            LauncherFeedbackMessage.ZIP_FAILED -> Triple("تعذر إنشاء ملف التشخيص", "Unable to create the diagnostic archive", "ساخت بایگانی عیب‌یابی ممکن نشد")
            LauncherFeedbackMessage.USB_EXPORT_OK -> Triple("تم حفظ تقرير التشخيص على USB", "Diagnostic report saved to USB", "گزارش عیب‌یابی در USB ذخیره شد")
            LauncherFeedbackMessage.USB_EXPORT_MISSING -> Triple("لم يُعثر على فلاش USB قابل للكتابة", "No writable USB drive was found", "فلش USB قابل نوشتن پیدا نشد")
            LauncherFeedbackMessage.USB_EXPORT_FAILED -> Triple("تعذر تصدير تقرير التشخيص إلى USB", "Unable to export diagnostics to USB", "خروجی گزارش عیب‌یابی به USB ممکن نشد")
            LauncherFeedbackMessage.LOGS_CLEARED -> Triple("تم مسح سجلات التشخيص", "Diagnostic logs cleared", "گزارش‌های عیب‌یابی پاک شد")
            LauncherFeedbackMessage.LOGS_CLEAR_FAILED -> Triple("تعذر مسح سجلات التشخيص", "Unable to clear diagnostic logs", "پاک کردن گزارش‌های عیب‌یابی ممکن نشد")
            LauncherFeedbackMessage.APK_INSTALLER_OPENED -> Triple("تم فتح مثبّت الحزم", "Package installer opened", "نصب‌کننده بسته باز شد")
            LauncherFeedbackMessage.APK_LAUNCH_FAILED -> Triple("تعذر فتح مثبّت الحزم", "Unable to open the package installer", "باز کردن نصب‌کننده بسته ممکن نشد")
            LauncherFeedbackMessage.APK_READ_FAILED -> Triple("تعذرت قراءة ملف APK المحدد", "Unable to read the selected APK file", "خواندن فایل APK انتخاب‌شده ممکن نشد")
            LauncherFeedbackMessage.FACTORY_EXIT_FALLBACK -> Triple("واجهة المصنع غير متاحة؛ تم فتح الإعدادات البديلة", "Factory home is unavailable; opened the fallback settings", "صفحه کارخانه در دسترس نبود؛ تنظیمات جایگزین باز شد")
            LauncherFeedbackMessage.SIMULATION_ENABLED -> Triple("وضع المحاكاة مفعّل؛ البيانات المعروضة تجريبية", "Simulation is enabled; displayed vehicle data is simulated", "حالت شبیه‌سازی فعال است؛ داده‌های خودرو آزمایشی هستند")
            LauncherFeedbackMessage.SIMULATION_DISABLED -> Triple("تم تعطيل وضع المحاكاة", "Simulation mode disabled", "حالت شبیه‌سازی غیرفعال شد")
            LauncherFeedbackMessage.OPERATION_FAILED -> Triple("تعذر إتمام العملية", "The operation could not be completed", "انجام عملیات ممکن نشد")
            LauncherFeedbackMessage.LAYOUT_APPLIED -> Triple("تم تطبيق تخطيط الشاشة الرئيسية", "Dashboard layout applied", "چیدمان صفحه اصلی اعمال شد")
            LauncherFeedbackMessage.PHONE_LINK_UNAVAILABLE -> Triple("تطبيق ربط الهاتف غير متاح", "Phone-link app is unavailable", "برنامه اتصال تلفن در دسترس نیست")
        }
        return when (language) {
            AppLanguage.AR -> words.first
            AppLanguage.EN -> words.second
            AppLanguage.FA -> words.third
        }
    }
}

@Composable
fun LauncherFeedbackHost(
    event: LauncherFeedbackEvent?,
    onDismiss: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalCockpitSemanticColors.current
    var displayedEvent by remember { mutableStateOf(event) }
    LaunchedEffect(event?.id) {
        val active = event
        if (active == null) {
            delay(180L)
            displayedEvent = null
        } else {
            displayedEvent = active
            delay(active.durationMs)
            onDismiss(active.id)
        }
    }

    AnimatedVisibility(
        visible = event != null,
        modifier = modifier,
        enter = fadeIn(tween(160)) + slideInVertically(tween(180)) { it / 3 },
        exit = fadeOut(tween(150)) + slideOutVertically(tween(150)) { it / 3 }
    ) {
        displayedEvent?.let { active ->
            val accent = when (active.kind) {
                LauncherFeedbackKind.SUCCESS -> semantic.good
                LauncherFeedbackKind.ERROR -> semantic.critical
                LauncherFeedbackKind.WARNING -> semantic.warning
                LauncherFeedbackKind.INFO -> semantic.info
            }
            val messageTextStyle = MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            val density = LocalDensity.current
            val layoutDirection = LocalLayoutDirection.current
            val textMeasurer = rememberTextMeasurer()
            val maxMessageWidth = 420.dp
            val feedbackTextLayout = remember(active.message, messageTextStyle, density, layoutDirection, textMeasurer) {
                val maxWidthPx = with(density) { maxMessageWidth.roundToPx() }
                val safetyWidthPx = with(density) { 4.dp.roundToPx() }
                var measuredWidthPx = 0
                // Robolectric's non-wrapping Arabic paragraph measurement can collapse a
                // multiword sentence to its widest word. Shape each word run separately and
                // preserve each inter-word space as NBSP; their advances form the actual line width.
                Regex("\\s+|\\S+").findAll(active.message).forEach { match ->
                    val token = match.value
                    val measurableToken = if (token.all(Char::isWhitespace)) {
                        "\u00A0".repeat(token.length)
                    } else {
                        token
                    }
                    val tokenLayout = textMeasurer.measure(
                        text = measurableToken,
                        style = messageTextStyle,
                        overflow = TextOverflow.Clip,
                        softWrap = false,
                        maxLines = 1,
                        constraints = Constraints(maxWidth = maxWidthPx),
                        layoutDirection = layoutDirection
                    )
                    measuredWidthPx = (measuredWidthPx + tokenLayout.size.width).coerceAtMost(maxWidthPx + 1)
                }
                val fontSizePx = with(density) { messageTextStyle.fontSize.toPx() }
                val visibleCharacterCount = active.message.count { !it.isWhitespace() }
                val whitespaceCount = active.message.length - visibleCharacterCount
                // The API 25 Robolectric fallback font can return near-zero advances for Arabic.
                // Reject values below 0.25em per visible character and use a bounded 0.50em/0.25em
                // estimate only for invalid measurements; valid on-device advances stay authoritative.
                val minimumPlausibleWidthPx = fontSizePx * 0.25f * visibleCharacterCount
                val conservativeFallbackWidthPx = (
                    fontSizePx * (0.50f * visibleCharacterCount + 0.25f * whitespaceCount)
                ).toInt()
                val widthWithFallback = if (measuredWidthPx < minimumPlausibleWidthPx) {
                    maxOf(measuredWidthPx, conservativeFallbackWidthPx)
                } else {
                    measuredWidthPx
                }
                val needsEllipsis = widthWithFallback + safetyWidthPx > maxWidthPx
                val visibleText = if (needsEllipsis) {
                    truncateFeedbackMessage(active.message, maxWidthPx, fontSizePx)
                } else {
                    active.message
                }
                val widthPx = if (needsEllipsis) maxWidthPx
                    else (widthWithFallback + safetyWidthPx).coerceAtLeast(1)
                with(density) {
                    LauncherFeedbackTextLayout(
                        visibleText = visibleText,
                        width = widthPx.coerceAtMost(maxWidthPx).toDp().coerceAtLeast(1.dp)
                    )
                }
            }
            val messageWidth = feedbackTextLayout.width
            val pillWidth = (messageWidth + 80.dp).coerceIn(180.dp, 500.dp)
            val contentWidth = pillWidth - 26.dp
            Surface(
                modifier = Modifier
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .width(pillWidth)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("launcher_feedback_pill"),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.78f)),
                shadowElevation = 9.dp
            ) {
                val icon = when (active.kind) {
                    LauncherFeedbackKind.SUCCESS -> Icons.Filled.CheckCircle
                    LauncherFeedbackKind.ERROR -> Icons.Filled.Error
                    LauncherFeedbackKind.WARNING -> Icons.Filled.Warning
                    LauncherFeedbackKind.INFO -> Icons.Filled.Info
                }
                // Keep the icon in its own fixed logical-start compartment. The flexible
                // message compartment then centres the text independently of the icon.
                // Row mirrors the compartments automatically for RTL/LTR; the pill width,
                // text measurement and truncation policy remain unchanged.
                Row(
                    modifier = Modifier
                        .padding(horizontal = 13.dp, vertical = 8.dp)
                        .width(contentWidth),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(18.dp)
                            .testTag("launcher_feedback_icon_slot"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier
                                .size(18.dp)
                                .testTag("launcher_feedback_icon")
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(16.dp)
                            .background(accent.copy(alpha = 0.34f))
                            .testTag("launcher_feedback_divider")
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("launcher_feedback_message_slot"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = feedbackTextLayout.visibleText,
                            modifier = Modifier
                                .width(messageWidth)
                                .semantics { contentDescription = active.message }
                                .testTag("launcher_feedback_message"),
                            style = messageTextStyle,
                            textAlign = TextAlign.Center,
                            softWrap = false,
                            maxLines = 1,
                            // A visible ellipsis is added before layout when the width is capped.
                            // Clip is only a final guard against platform-specific pixel rounding.
                            overflow = TextOverflow.Clip
                        )
                    }
                }
            }
        }
    }
}
