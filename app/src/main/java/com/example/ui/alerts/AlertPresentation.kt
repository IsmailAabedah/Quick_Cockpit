package com.example.ui.alerts

import com.example.model.ActiveAlert
import com.example.model.AlertType
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.model.PressureUnit
import com.example.model.SignalStatus
import com.example.model.VehicleState
import com.example.model.WheelPosition
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.NumeralFormatter
import java.util.Locale
import kotlin.math.roundToInt

internal data class AlertPresentation(
    val title: String,
    val guidance: String,
    val affectedWheels: String? = null,
    val experimentalNotice: String? = null
)

internal fun presentVehicleAlert(
    alert: ActiveAlert,
    vehicle: VehicleState,
    settings: LauncherSettings,
    strings: CockpitStrings
): AlertPresentation {
    val language = settings.language
    val copy = when (alert.type) {
        AlertType.DOOR_FL_OPEN -> when (language) {
            AppLanguage.AR -> "باب السائق مفتوح" to "أغلق باب السائق قبل التحرك."
            AppLanguage.EN -> "Driver door is open" to "Close the driver's door before moving."
            AppLanguage.FA -> "درِ راننده باز است" to "پیش از حرکت، درِ راننده را ببندید."
        }
        AlertType.DOOR_FR_OPEN -> when (language) {
            AppLanguage.AR -> "باب الراكب الأمامي مفتوح" to "أغلق باب الراكب الأمامي قبل التحرك."
            AppLanguage.EN -> "Front passenger door is open" to "Close the front passenger door before moving."
            AppLanguage.FA -> "درِ سرنشین جلو باز است" to "پیش از حرکت، درِ سرنشین جلو را ببندید."
        }
        AlertType.DOOR_RL_OPEN -> when (language) {
            AppLanguage.AR -> "الباب الخلفي الأيسر مفتوح" to "أغلق الباب الخلفي الأيسر قبل التحرك."
            AppLanguage.EN -> "Left rear door is open" to "Close the left rear door before moving."
            AppLanguage.FA -> "درِ عقب چپ باز است" to "پیش از حرکت، درِ عقب چپ را ببندید."
        }
        AlertType.DOOR_RR_OPEN -> when (language) {
            AppLanguage.AR -> "الباب الخلفي الأيمن مفتوح" to "أغلق الباب الخلفي الأيمن قبل التحرك."
            AppLanguage.EN -> "Right rear door is open" to "Close the right rear door before moving."
            AppLanguage.FA -> "درِ عقب راست باز است" to "پیش از حرکت، درِ عقب راست را ببندید."
        }
        AlertType.TRUNK_OPEN -> when (language) {
            AppLanguage.AR -> "صندوق الأمتعة مفتوح" to "أغلق الصندوق وتأكد من إحكام إقفاله."
            AppLanguage.EN -> "Boot is open" to "Close the boot and make sure it is latched."
            AppLanguage.FA -> "صندوق عقب باز است" to "صندوق را ببندید و از قفل شدن آن مطمئن شوید."
        }
        AlertType.HANDBRAKE_WHILE_MOVING -> when (language) {
            AppLanguage.AR -> "فرامل اليد مفعّلة أثناء الحركة" to "خفّف السرعة وتوقف بأمان ثم حرّر فرامل اليد."
            AppLanguage.EN -> "Parking brake is engaged while moving" to "Slow down, stop safely, then release the parking brake."
            AppLanguage.FA -> "ترمز دستی هنگام حرکت فعال است" to "سرعت را کم کنید، در محل امن توقف کنید و سپس ترمز دستی را آزاد کنید."
        }
        AlertType.ENGINE_RUNNING_DOOR_OPEN -> when (language) {
            AppLanguage.AR -> "المحرك يعمل وأحد الأبواب مفتوح" to "أغلق الباب المفتوح قبل الانطلاق."
            AppLanguage.EN -> "Engine is running with a door open" to "Close the open door before setting off."
            AppLanguage.FA -> "موتور روشن است و یکی از درها باز است" to "پیش از حرکت، درِ باز را ببندید."
        }
        AlertType.TPMS_LOW_PRESSURE -> when (language) {
            AppLanguage.AR -> "ضغط أحد الإطارات منخفض" to "تحقق من ضغط الإطار في مكان آمن واضبطه حسب ملصق ضغط الإطارات في السيارة."
            AppLanguage.EN -> "Tire pressure is low" to "Check the tire in a safe place and inflate it to the vehicle's specified cold pressure."
            AppLanguage.FA -> "فشار یکی از تایرها پایین است" to "در محل امن فشار تایر را بررسی و مطابق برچسب فشار توصیه‌شده تنظیم کنید."
        }
        AlertType.TPMS_HIGH_PRESSURE -> when (language) {
            AppLanguage.AR -> "ضغط أحد الإطارات مرتفع" to "تحقق من الضغط بعد برودة الإطار واضبطه وفق مواصفات السيارة."
            AppLanguage.EN -> "Tire pressure is high" to "Recheck the pressure when the tire is cold and adjust it to the vehicle specification."
            AppLanguage.FA -> "فشار یکی از تایرها بالاست" to "پس از سرد شدن تایر، فشار را بررسی و مطابق مشخصات خودرو تنظیم کنید."
        }
        AlertType.TPMS_HIGH_TEMP -> when (language) {
            AppLanguage.AR -> "درجة حرارة أحد الإطارات مرتفعة" to "خفّف السرعة وتوقف في مكان آمن عند الحاجة، ولا تلمس الإطار الساخن."
            AppLanguage.EN -> "Tire temperature is high" to "Reduce speed and stop safely if needed. Do not touch a hot tire."
            AppLanguage.FA -> "دمای یکی از تایرها بالاست" to "سرعت را کم کنید و در صورت نیاز در محل امن توقف کنید؛ به تایر داغ دست نزنید."
        }
        AlertType.TPMS_SENSOR_ERROR -> when (language) {
            AppLanguage.AR -> "خلل في حساس ضغط أحد الإطارات" to "قد تكون قراءة هذا الإطار غير موثوقة؛ افحص الحساس لدى مركز مختص."
            AppLanguage.EN -> "Tire pressure sensor fault" to "This tire's reading may be unreliable. Have the sensor checked."
            AppLanguage.FA -> "خطا در حسگر فشار تایر" to "ممکن است داده این تایر قابل اعتماد نباشد؛ حسگر را بررسی کنید."
        }
        AlertType.TPMS_LEAK -> when (language) {
            AppLanguage.AR -> "اشتباه بتسرّب هواء من أحد الإطارات" to "خفّف السرعة وتوقف بأمان وافحص الإطار؛ لا تواصل القيادة إذا كان متضرراً."
            AppLanguage.EN -> "Possible tire air leak" to "Slow down and stop safely to inspect the tire. Do not continue if it is damaged."
            AppLanguage.FA -> "احتمال نشت باد از تایر" to "سرعت را کم کنید و در محل امن تایر را بررسی کنید؛ در صورت آسیب‌دیدگی به حرکت ادامه ندهید."
        }
        AlertType.TPMS_LOW_BATTERY -> when (language) {
            AppLanguage.AR -> "بطارية حساس ضغط الإطار ضعيفة" to "قراءة الحساس قد تنقطع؛ افحصه واستبدل بطاريته أو الحساس عند الحاجة."
            AppLanguage.EN -> "Tire sensor battery is low" to "The sensor may stop reporting. Have its battery or sensor replaced when needed."
            AppLanguage.FA -> "باتری حسگر فشار تایر ضعیف است" to "ممکن است ارسال داده متوقف شود؛ در صورت نیاز باتری یا حسگر را تعویض کنید."
        }
        AlertType.TRANSMISSION_WARNING -> when (language) {
            AppLanguage.AR -> "تحذير في ناقل الحركة CVT" to "توقف في مكان آمن واطلب فحص ناقل الحركة؛ لا تتجاهل استمرار التحذير."
            AppLanguage.EN -> "CVT transmission warning" to "Stop safely and have the transmission inspected. Do not ignore a persistent warning."
            AppLanguage.FA -> "هشدار گیربکس CVT" to "در محل امن توقف کنید و گیربکس را بررسی کنید؛ هشدار مداوم را نادیده نگیرید."
        }
        AlertType.MAINTENANCE_DUE -> when (language) {
            AppLanguage.AR -> "موعد صيانة مستحق" to "راجع بند الصيانة في صفحة الرحلات والصيانة."
            AppLanguage.EN -> "Maintenance is due" to "Review the maintenance item in Trips & Maintenance."
            AppLanguage.FA -> "موعد سرویس فرا رسیده است" to "مورد سرویس را در صفحه سفر و نگهداری بررسی کنید."
        }
        AlertType.OVERSPEED -> {
            val threshold = if (settings.speedUnit.name == "MPH") {
                (settings.overspeedThresholdKmh * 0.621371).roundToInt()
            } else {
                settings.overspeedThresholdKmh
            }
            val thresholdText = NumeralFormatter.formatDigits(threshold.toString(), settings.numeralStyle)
            val unit = if (settings.speedUnit.name == "MPH") "mph" else "km/h"
            when (language) {
                AppLanguage.AR -> "تجاوز حد السرعة المحدد" to "الحد المضبوط $thresholdText $unit؛ خفّف السرعة تدريجياً وبأمان."
                AppLanguage.EN -> "Speed limit exceeded" to "Configured limit: $thresholdText $unit. Reduce speed smoothly and safely."
                AppLanguage.FA -> "سرعت از حد تعیین‌شده بیشتر است" to "حد تنظیم‌شده $thresholdText $unit است؛ با رعایت ایمنی سرعت را کم کنید."
            }
        }
        AlertType.LIGHTS_LEFT_ON -> when (language) {
            AppLanguage.AR -> "المصابيح الخارجية ما زالت مضاءة" to "أطفئ المصابيح قبل مغادرة السيارة لتجنب استنزاف البطارية."
            AppLanguage.EN -> "Exterior lights are still on" to "Switch the lights off before leaving the vehicle to avoid draining the battery."
            AppLanguage.FA -> "چراغ‌های بیرونی هنوز روشن هستند" to "برای جلوگیری از تخلیه باتری، پیش از ترک خودرو چراغ‌ها را خاموش کنید."
        }
        AlertType.REMOTE_KEY_LEFT_EXPERIMENTAL -> when (language) {
            AppLanguage.AR -> "تنبيه تجريبي: تحقق من وجود المفتاح" to "تحقق يدوياً من موضع المفتاح؛ هذا التنبيه تجريبي ولا يعتمد وحده لاتخاذ القرار."
            AppLanguage.EN -> "Experimental key-location alert" to "Check the key yourself. This experimental signal should not be used on its own."
            AppLanguage.FA -> "هشدار آزمایشی محل کلید" to "محل کلید را بررسی کنید؛ این هشدار آزمایشی به‌تنهایی مبنای تصمیم نیست."
        }
        AlertType.DRIVER_SEATBELT_UNBUCKLED -> when (language) {
            AppLanguage.AR -> "حزام أمان السائق غير مربوط" to "اربط حزام الأمان قبل مواصلة القيادة."
            AppLanguage.EN -> "Driver seat belt is unfastened" to "Fasten the seat belt before continuing."
            AppLanguage.FA -> "کمربند راننده بسته نیست" to "پیش از ادامه رانندگی کمربند را ببندید."
        }
        AlertType.DANGEROUS_DOOR_WHILE_MOVING -> when (language) {
            AppLanguage.AR -> "باب مفتوح أثناء حركة السيارة" to "خفّف السرعة وتوقف في مكان آمن ثم أغلق الباب."
            AppLanguage.EN -> "Door open while the vehicle is moving" to "Slow down, stop safely, and close the door."
            AppLanguage.FA -> "در هنگام حرکت خودرو باز است" to "سرعت را کم کنید، در محل امن توقف کنید و در را ببندید."
        }
        AlertType.DANGEROUS_TRUNK_WHILE_MOVING -> when (language) {
            AppLanguage.AR -> "صندوق الأمتعة مفتوح أثناء الحركة" to "توقف بأمان وتأكد من إغلاق الصندوق قبل استئناف السير."
            AppLanguage.EN -> "Boot open while the vehicle is moving" to "Stop safely and secure the boot before continuing."
            AppLanguage.FA -> "صندوق عقب هنگام حرکت باز است" to "در محل امن توقف کنید و پیش از ادامه حرکت صندوق را ببندید."
        }
        AlertType.DANGEROUS_SEATBELT_WHILE_MOVING -> when (language) {
            AppLanguage.AR -> "حزام السائق غير مربوط أثناء الحركة" to "اربط حزام الأمان فور توقفك في وضع آمن."
            AppLanguage.EN -> "Seat belt is unfastened while moving" to "Fasten the seat belt as soon as it is safe to do so."
            AppLanguage.FA -> "کمربند راننده هنگام حرکت بسته نیست" to "در نخستین فرصت ایمن کمربند را ببندید."
        }
    }

    return AlertPresentation(
        title = copy.first,
        guidance = copy.second.ifBlank { alert.message },
        affectedWheels = tpmsWheelContext(alert.type, vehicle, settings, strings),
        experimentalNotice = if (alert.isExperimental) when (language) {
            AppLanguage.AR -> "إشارة تجريبية"
            AppLanguage.EN -> "Experimental signal"
            AppLanguage.FA -> "سیگنال آزمایشی"
        } else null
    )
}

private fun tpmsWheelContext(
    type: AlertType,
    vehicle: VehicleState,
    settings: LauncherSettings,
    strings: CockpitStrings
): String? {
    val affected = vehicle.tpms.wheels.filter { wheel ->
        !wheel.isCached && wheel.status == SignalStatus.LIVE && when (type) {
            AlertType.TPMS_LOW_PRESSURE -> wheel.isReady && wheel.pressureStatus in 1..2 && !wheel.airLeakError
            AlertType.TPMS_HIGH_PRESSURE -> wheel.isReady && wheel.pressureStatus in 3..4 && !wheel.airLeakError
            AlertType.TPMS_HIGH_TEMP -> wheel.isReady && wheel.tempStatus >= 3
            AlertType.TPMS_SENSOR_ERROR -> wheel.sensorError
            AlertType.TPMS_LEAK -> wheel.airLeakError
            AlertType.TPMS_LOW_BATTERY -> wheel.lowBattery && !wheel.sensorError
            else -> false
        }
    }
    if (affected.isEmpty()) return null

    return affected.joinToString("  •  ") { wheel ->
        val position = wheel.position.localizedName(settings.language)
        val pressure = wheel.pressureBar?.let { bar ->
            val value = when (settings.pressureUnit) {
                PressureUnit.BAR -> bar
                PressureUnit.PSI -> bar * 14.5037738
            }
            val formatted = NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f", value), settings.numeralStyle)
            val unit = when (settings.pressureUnit) {
                PressureUnit.BAR -> if (settings.language == AppLanguage.EN) "bar" else "بار"
                PressureUnit.PSI -> "psi"
            }
            "$formatted $unit"
        }
        val temperature = wheel.temperatureC?.let { celsius ->
            val value = if (settings.useFahrenheit) celsius * 9.0 / 5.0 + 32.0 else celsius.toDouble()
            val formatted = NumeralFormatter.formatDigits(String.format(Locale.US, "%.0f", value), settings.numeralStyle)
            "$formatted°${if (settings.useFahrenheit) "F" else "C"}"
        }
        val condition = tpmsConditionLabel(wheel.pressureStatus, wheel.tempStatus, wheel.sensorError, wheel.airLeakError, wheel.lowBattery, type, strings, settings.language)
        val readings = listOfNotNull(pressure, temperature).joinToString(" · ")
        if (readings.isBlank()) "$position — $condition" else "$position — $condition ($readings)"
    }
}


private fun tpmsConditionLabel(
    pressureStatus: Int,
    temperatureStatus: Int,
    sensorError: Boolean,
    airLeakError: Boolean,
    lowBattery: Boolean,
    alertType: AlertType,
    strings: CockpitStrings,
    language: AppLanguage
): String = when (alertType) {
    AlertType.TPMS_LOW_PRESSURE -> if (pressureStatus == 1) strings.tpmsStatusVeryLow else strings.tpmsStatusLow
    AlertType.TPMS_HIGH_PRESSURE -> if (pressureStatus == 4) strings.tpmsStatusVeryHigh else strings.tpmsStatusHigh
    AlertType.TPMS_HIGH_TEMP -> when (language) {
        AppLanguage.AR -> "حرارة مرتفعة"
        AppLanguage.EN -> "High temperature"
        AppLanguage.FA -> "دمای بالا"
    }
    AlertType.TPMS_SENSOR_ERROR -> strings.tpmsSensorFault
    AlertType.TPMS_LEAK -> strings.tpmsStatusAirLeak
    AlertType.TPMS_LOW_BATTERY -> strings.tpmsStatusLowBattery
    else -> when {
        sensorError -> strings.tpmsSensorFault
        airLeakError -> strings.tpmsStatusAirLeak
        lowBattery -> strings.tpmsStatusLowBattery
        temperatureStatus >= 3 -> when (language) {
            AppLanguage.AR -> "حرارة مرتفعة"
            AppLanguage.EN -> "High temperature"
            AppLanguage.FA -> "دمای بالا"
        }
        else -> strings.tpmsStatusNormal
    }
}

private fun WheelPosition.localizedName(language: AppLanguage): String = when (language) {
    AppLanguage.AR -> when (this) {
        WheelPosition.FL -> "الأمامي الأيسر"
        WheelPosition.FR -> "الأمامي الأيمن"
        WheelPosition.RL -> "الخلفي الأيسر"
        WheelPosition.RR -> "الخلفي الأيمن"
    }
    AppLanguage.EN -> when (this) {
        WheelPosition.FL -> "Front left"
        WheelPosition.FR -> "Front right"
        WheelPosition.RL -> "Rear left"
        WheelPosition.RR -> "Rear right"
    }
    AppLanguage.FA -> when (this) {
        WheelPosition.FL -> "جلو چپ"
        WheelPosition.FR -> "جلو راست"
        WheelPosition.RL -> "عقب چپ"
        WheelPosition.RR -> "عقب راست"
    }
}
