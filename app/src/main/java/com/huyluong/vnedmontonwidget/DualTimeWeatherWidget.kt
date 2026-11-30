package com.huyluong.vnedmontonwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class DualTimeWeatherWidget : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WeatherSyncWorker.schedule(context)
        syncAndUpdateAll(context, showDoneToast = false)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_MANUAL_REFRESH -> {
                Toast.makeText(context, "Đang cập nhật thời tiết & tỷ giá...", Toast.LENGTH_SHORT).show()
                syncAndUpdateAll(context, showDoneToast = true)
            }
            ACTION_TOGGLE_GLANCE -> {
                val nextGlance = !isGlanceMode(context)
                setGlanceMode(context, nextGlance)
                refreshAllWidgetsFromCache(context)
            }
            ACTION_TOGGLE_SECONDS -> {
                val nextSec = !isShowSeconds(context)
                setShowSeconds(context, nextSec)
                val label = if (nextSec) "Giờ : Phút : Giây" else "Giờ : Phút"
                Toast.makeText(context, "Chế độ đồng hồ: $label", Toast.LENGTH_SHORT).show()
                refreshAllWidgetsFromCache(context)
            }
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WeatherSyncWorker.schedule(context)
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id, forceFetch = true)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        updateWidget(context, appWidgetManager, appWidgetId, forceFetch = false)
    }

    companion object {
        const val ACTION_MANUAL_REFRESH = "com.huyluong.vnedmontonwidget.ACTION_MANUAL_REFRESH"
        const val ACTION_TOGGLE_GLANCE = "com.huyluong.vnedmontonwidget.ACTION_TOGGLE_GLANCE"
        const val ACTION_TOGGLE_SECONDS = "com.huyluong.vnedmontonwidget.ACTION_TOGGLE_SECONDS"
        const val PREFS_NAME = "ios_glass_prefs_v16"

        const val KEY_GLASS_LEVEL = "glass_level"
        const val KEY_TIME_THEME = "time_theme_override"
        const val KEY_MOOD_STYLE = "mood_style"
        const val KEY_SHOW_FX_BAR = "show_fx_bar"
        const val KEY_SWAP_SIDES = "swap_sides"
        const val KEY_GLANCE_MODE = "glance_mode"
        const val KEY_SHOW_SECONDS = "show_seconds"

        private const val KEY_VN_TEMP = "vn_temp"
        private const val KEY_VN_CODE = "vn_code"
        private const val KEY_VN_HUM = "vn_hum"
        private const val KEY_VN_WIND = "vn_wind"
        private const val KEY_VN_FORECAST = "vn_forecast"

        private const val KEY_EDM_TEMP = "edm_temp"
        private const val KEY_EDM_CODE = "edm_code"
        private const val KEY_EDM_HUM = "edm_hum"
        private const val KEY_EDM_WIND = "edm_wind"
        private const val KEY_EDM_FORECAST = "edm_forecast"

        private const val KEY_CAD_VND = "cad_vnd"
        private const val KEY_USD_VND = "usd_vnd"
        private const val KEY_LAST_SYNC = "last_sync_str"

        data class WeatherInfo(
            val temp: Int,
            val code: Int,
            val humidity: Int,
            val wind: Int,
            val forecast5Days: String,
            val isLive: Boolean
        )

        data class FxRates(val cadToVnd: Int, val usdToVnd: Int, val isLive: Boolean)

        data class CitySlotData(
            val isVietnam: Boolean,
            val cityName: String,
            val now: ZonedDateTime,
            val weather: WeatherInfo
        )

        fun getGlassLevel(context: Context): Int =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getInt(KEY_GLASS_LEVEL, 1).coerceIn(0, 4)

        fun saveGlassLevel(context: Context, level: Int) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putInt(KEY_GLASS_LEVEL, level.coerceIn(0, 4)).apply()
        }

        fun getTimeThemeOverride(context: Context): String =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_TIME_THEME, "auto") ?: "auto"

        fun saveTimeThemeOverride(context: Context, mode: String) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_TIME_THEME, mode).apply()
        }

        fun getMoodStyle(context: Context): String =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_MOOD_STYLE, "ios") ?: "ios"

        fun saveMoodStyle(context: Context, style: String) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_MOOD_STYLE, style).apply()
        }

        fun isFxBarVisible(context: Context): Boolean =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_SHOW_FX_BAR, true)

        fun setFxBarVisible(context: Context, visible: Boolean) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_SHOW_FX_BAR, visible).apply()
        }

        fun isSwappedSides(context: Context): Boolean =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_SWAP_SIDES, false)

        fun setSwappedSides(context: Context, swapped: Boolean) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_SWAP_SIDES, swapped).apply()
        }

        fun isGlanceMode(context: Context): Boolean =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_GLANCE_MODE, false)

        fun setGlanceMode(context: Context, glance: Boolean) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_GLANCE_MODE, glance).apply()
        }

        fun isShowSeconds(context: Context): Boolean =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_SHOW_SECONDS, false)

        fun setShowSeconds(context: Context, showSec: Boolean) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_SHOW_SECONDS, showSec).apply()
        }

        fun refreshAllWidgetsFromCache(context: Context) {
            val (vn, edm) = getCachedWeather(context)
            val fx = getCachedFx(context)
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, DualTimeWeatherWidget::class.java))
            for (id in ids) {
                val opt = manager.getAppWidgetOptions(id)
                val w = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 280)
                val h = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 140)
                manager.updateAppWidget(id, buildRemoteViews(context, w, h, vn, edm, fx))
            }
        }

        fun getCachedWeather(context: Context): Pair<WeatherInfo, WeatherInfo> {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val vn = WeatherInfo(
                temp = prefs.getInt(KEY_VN_TEMP, 25),
                code = prefs.getInt(KEY_VN_CODE, 2),
                humidity = prefs.getInt(KEY_VN_HUM, 68),
                wind = prefs.getInt(KEY_VN_WIND, 9),
                forecast5Days = prefs.getString(KEY_VN_FORECAST, "Đang tải...") ?: "Đang tải...",
                isLive = prefs.contains(KEY_VN_TEMP)
            )
            val edm = WeatherInfo(
                temp = prefs.getInt(KEY_EDM_TEMP, -1),
                code = prefs.getInt(KEY_EDM_CODE, 71),
                humidity = prefs.getInt(KEY_EDM_HUM, 78),
                wind = prefs.getInt(KEY_EDM_WIND, 14),
                forecast5Days = prefs.getString(KEY_EDM_FORECAST, "Đang tải...") ?: "Đang tải...",
                isLive = prefs.contains(KEY_EDM_TEMP)
            )
            return Pair(vn, edm)
        }

        fun getCachedFx(context: Context): FxRates {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return FxRates(
                cadToVnd = prefs.getInt(KEY_CAD_VND, 18137),
                usdToVnd = prefs.getInt(KEY_USD_VND, 25831),
                isLive = prefs.contains(KEY_CAD_VND)
            )
        }

        fun saveCache(context: Context, vn: WeatherInfo, edm: WeatherInfo, fx: FxRates) {
            val nowVn = ZonedDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"))
                .format(DateTimeFormatter.ofPattern("HH:mm dd/MM"))
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putInt(KEY_VN_TEMP, vn.temp)
                .putInt(KEY_VN_CODE, vn.code)
                .putInt(KEY_VN_HUM, vn.humidity)
                .putInt(KEY_VN_WIND, vn.wind)
                .putString(KEY_VN_FORECAST, vn.forecast5Days)
                .putInt(KEY_EDM_TEMP, edm.temp)
                .putInt(KEY_EDM_CODE, edm.code)
                .putInt(KEY_EDM_HUM, edm.humidity)
                .putInt(KEY_EDM_WIND, edm.wind)
                .putString(KEY_EDM_FORECAST, edm.forecast5Days)
                .putInt(KEY_CAD_VND, fx.cadToVnd)
                .putInt(KEY_USD_VND, fx.usdToVnd)
                .putString(KEY_LAST_SYNC, nowVn)
                .apply()
        }

        fun getLastSyncText(context: Context): String =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_LAST_SYNC, "Chưa đồng bộ") ?: "Chưa đồng bộ"

        fun formatVnd(amount: Int): String {
            val symbols = DecimalFormatSymbols(Locale("vi", "VN")).apply {
                groupingSeparator = '.'
            }
            return DecimalFormat("#,###", symbols).format(amount) + "đ"
        }

        fun syncAndUpdateAll(context: Context, showDoneToast: Boolean = false) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, DualTimeWeatherWidget::class.java))

            CoroutineScope(Dispatchers.IO).launch {
                val (vnLive, edmLive, fxLive) = fetchAllLive(context)
                for (id in ids) {
                    val options = manager.getAppWidgetOptions(id)
                    val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 280)
                    val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 140)
                    val views = buildRemoteViews(context, w, h, vnLive, edmLive, fxLive)
                    manager.updateAppWidget(id, views)
                }
                if (showDoneToast) {
                    Handler(Looper.getMainLooper()).post {
                        val timeNow = ZonedDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"))
                            .format(DateTimeFormatter.ofPattern("HH:mm"))
                        Toast.makeText(
                            context,
                            "Đã cập nhật ($timeNow): VN ${vnLive.temp}° | EDM ${edmLive.temp}° | USD ${formatVnd(fxLive.usdToVnd)}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }

        fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int, forceFetch: Boolean) {
            val options = manager.getAppWidgetOptions(widgetId)
            val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 280)
            val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 140)

            val (cachedVn, cachedEdm) = getCachedWeather(context)
            val cachedFx = getCachedFx(context)
            manager.updateAppWidget(widgetId, buildRemoteViews(context, minWidth, minHeight, cachedVn, cachedEdm, cachedFx))

            if (forceFetch) {
                CoroutineScope(Dispatchers.IO).launch {
                    val (vnLive, edmLive, fxLive) = fetchAllLive(context)
                    val views = buildRemoteViews(context, minWidth, minHeight, vnLive, edmLive, fxLive)
                    manager.updateAppWidget(widgetId, views)
                }
            }
        }

        suspend fun fetchAllLive(context: Context): Triple<WeatherInfo, WeatherInfo, FxRates> {
            val (cachedVn, cachedEdm) = getCachedWeather(context)
            val cachedFx = getCachedFx(context)
            val vn = fetchWeather(10.8231, 106.6297, cachedVn)
            val edm = fetchWeather(53.5461, -113.4938, cachedEdm)
            val fx = fetchFxRates(cachedFx)
            if (vn.isLive || edm.isLive || fx.isLive) {
                saveCache(context, vn, edm, fx)
            }
            return Triple(vn, edm, fx)
        }

        fun buildLivingMoodText(vnNow: ZonedDateTime, vnW: WeatherInfo, edmNow: ZonedDateTime, edmW: WeatherInfo): String {
            fun mood(hour: Int, temp: Int, code: Int): String {
                val period = when (hour) {
                    in 5..10 -> "sáng"
                    in 11..16 -> "trưa chiều"
                    in 17..18 -> "chiều tối"
                    else -> "đêm"
                }
                val feel = when {
                    code in listOf(71, 73, 75, 77, 85, 86) -> "tuyết rơi"
                    code in listOf(61, 63, 65, 80, 81, 82, 95, 96, 99) -> "có mưa"
                    temp < 0 -> "rét âm"
                    temp <= 15 -> "se lạnh"
                    temp >= 32 -> "nắng nóng"
                    else -> "dễ chịu"
                }
                return "$period $feel (${temp}°)"
            }
            return "VN ${mood(vnNow.hour, vnW.temp, vnW.code)} • EDM ${mood(edmNow.hour, edmW.temp, edmW.code)}"
        }

        fun buildContextRhythmTag(zdt: ZonedDateTime): String {
            val period = when (zdt.hour) {
                in 5..10 -> "Buổi sáng"
                in 11..16 -> "Buổi trưa"
                in 17..18 -> "Chiều tối"
                else -> "Ban đêm"
            }
            val rhythm = when (zdt.hour) {
                in 6..8 -> "Thức giấc"
                in 9..11 -> "Làm việc"
                in 12..13 -> "Nghỉ trưa"
                in 14..17 -> "Buổi chiều"
                in 18..21 -> "Sum họp"
                else -> "Nghỉ ngơi"
            }
            return "$period • $rhythm"
        }

        fun buildNextSunRadar(zdt: ZonedDateTime, isEdmonton: Boolean): String {
            val sunriseHour = if (isEdmonton) 8 else 6
            val sunsetHour = if (isEdmonton) 17 else 18
            val nowMins = zdt.hour * 60 + zdt.minute
            val riseMins = sunriseHour * 60
            val setMins = sunsetHour * 60

            return when {
                nowMins < riseMins -> {
                    val diff = riseMins - nowMins
                    "Bình minh sau ${diff / 60}g${diff % 60}p"
                }
                nowMins < setMins -> {
                    val diff = setMins - nowMins
                    "Hoàng hôn sau ${diff / 60}g${diff % 60}p"
                }
                else -> {
                    val diff = (24 * 60 - nowMins) + riseMins
                    "Bình minh sau ${diff / 60}g${diff % 60}p"
                }
            }
        }

        fun formatFullSolarDate(zdt: ZonedDateTime): String {
            val dow = when (zdt.dayOfWeek.value) {
                1 -> "Thứ Hai"
                2 -> "Thứ Ba"
                3 -> "Thứ Tư"
                4 -> "Thứ Năm"
                5 -> "Thứ Sáu"
                6 -> "Thứ Bảy"
                else -> "Chủ Nhật"
            }
            return "%s, %02d/%02d/%d".format(dow, zdt.dayOfMonth, zdt.monthValue, zdt.year)
        }

        /**
         * 5-tier semantic temperature color coding:
         * >= 32C (Hot): Fiery Red-Orange (#FF6B4A)
         * 20..31C (Warm/Normal): Sunlit Gold-Yellow (#FDE047)
         * 6..19C (Cool): Fresh Emerald-Mint (#34D399)
         * 0..5C (Cold): Ice Cyan (#7DD3FC)
         * < 0C (Freezing): Electric Frost Blue (#38BDF8)
         */
        fun getTemperatureColor(temp: Int): Int {
            val hex = when {
                temp >= 32 -> "#FF6B4A"
                temp >= 20 -> "#FDE047"
                temp >= 6 -> "#34D399"
                temp >= 0 -> "#7DD3FC"
                else -> "#38BDF8"
            }
            return Color.parseColor(hex)
        }

        fun buildRemoteViews(
            context: Context,
            widthDp: Int,
            heightDp: Int,
            vnWeather: WeatherInfo,
            edmWeather: WeatherInfo,
            fxRates: FxRates
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_dual_clock)
            val glassLvl = getGlassLevel(context)
            val themeOverride = getTimeThemeOverride(context)
            val moodStyle = getMoodStyle(context)
            val showFx = isFxBarVisible(context)
            val swapped = isSwappedSides(context)
            val glance = isGlanceMode(context)
            val showSeconds = isShowSeconds(context)

            val isCompact = heightDp <= 115
            val isTall = heightDp >= 195

            val clockSize = when {
                showSeconds && glance -> 23f
                showSeconds -> 20f
                glance -> 31f
                isCompact -> 22f
                isTall -> 31f
                else -> 26f
            }

            val format24 = if (showSeconds) "HH:mm:ss" else "HH:mm"
            val format12 = if (showSeconds) "h:mm:ss" else "h:mm"

            for (clockId in listOf(R.id.clock_left_vn, R.id.clock_left_edm, R.id.clock_right_edm, R.id.clock_right_vn)) {
                views.setTextViewTextSize(clockId, TypedValue.COMPLEX_UNIT_SP, clockSize)
                views.setCharSequence(clockId, "setFormat24Hour", format24)
                views.setCharSequence(clockId, "setFormat12Hour", format12)
            }

            views.setViewVisibility(R.id.header_mood_bar, if (glance || isCompact) View.GONE else View.VISIBLE)
            val detailVis = if (glance || heightDp < 105) View.GONE else View.VISIBLE
            views.setViewVisibility(R.id.tv_left_rhythm, detailVis)
            views.setViewVisibility(R.id.tv_right_rhythm, detailVis)
            views.setViewVisibility(R.id.tv_left_lunar, detailVis)
            views.setViewVisibility(R.id.tv_right_lunar, detailVis)
            views.setViewVisibility(R.id.tv_left_sun_radar, detailVis)
            views.setViewVisibility(R.id.tv_right_sun_radar, detailVis)

            val clockBoxDrawable = if (glance) R.drawable.bg_glance_pill else R.drawable.bg_clock_3d
            views.setInt(R.id.clock_box_left, "setBackgroundResource", clockBoxDrawable)
            views.setInt(R.id.clock_box_right, "setBackgroundResource", clockBoxDrawable)

            views.setViewVisibility(R.id.footer_fx_bar, if (showFx) View.VISIBLE else View.GONE)

            // Apply exact transparency level to Outer Shell Bitmap
            views.setImageViewBitmap(R.id.iv_shell_bg, WeatherVisualArt.createShellBitmap(glassLvl))

            views.setInt(
                R.id.footer_fx_bar,
                "setBackgroundResource",
                if (glassLvl == 4) R.drawable.bg_fx_footer_bordered_clear else R.drawable.bg_fx_footer
            )

            val vnNow = ZonedDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"))
            val edmNow = ZonedDateTime.now(ZoneId.of("America/Edmonton"))

            views.setTextViewText(R.id.tv_living_mood, buildLivingMoodText(vnNow, vnWeather, edmNow, edmWeather))

            val vnSlot = CitySlotData(true, "Việt Nam", vnNow, vnWeather)
            val edmSlot = CitySlotData(false, "Edmonton", edmNow, edmWeather)

            val leftData = if (swapped) edmSlot else vnSlot
            val rightData = if (swapped) vnSlot else edmSlot

            views.setViewVisibility(R.id.clock_left_vn, if (leftData.isVietnam) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.clock_left_edm, if (!leftData.isVietnam) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.clock_right_edm, if (!rightData.isVietnam) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.clock_right_vn, if (rightData.isVietnam) View.VISIBLE else View.GONE)

            bindSlot(
                views, leftData,
                bgId = R.id.iv_bg_left,
                lensId = R.id.lens_left,
                particlesId = R.id.iv_particles_left,
                cityId = R.id.tv_left_city,
                rhythmId = R.id.tv_left_rhythm,
                tempId = R.id.tv_left_temp,
                solarId = R.id.tv_left_solar,
                lunarId = R.id.tv_left_lunar,
                radarId = R.id.tv_left_sun_radar,
                glassLvl = glassLvl,
                themeOverride = themeOverride,
                moodStyle = moodStyle
            )

            bindSlot(
                views, rightData,
                bgId = R.id.iv_bg_right,
                lensId = R.id.lens_right,
                particlesId = R.id.iv_particles_right,
                cityId = R.id.tv_right_city,
                rhythmId = R.id.tv_right_rhythm,
                tempId = R.id.tv_right_temp,
                solarId = R.id.tv_right_solar,
                lunarId = R.id.tv_right_lunar,
                radarId = R.id.tv_right_sun_radar,
                glassLvl = glassLvl,
                themeOverride = themeOverride,
                moodStyle = moodStyle
            )

            val fxText = "CAD: ${formatVnd(fxRates.cadToVnd)} • USD: ${formatVnd(fxRates.usdToVnd)}"
            views.setTextViewText(R.id.tv_fx_rates, fxText)
            views.setTextViewText(R.id.btn_widget_glance, if (glance) "Đầy đủ" else "Gọn")

            val openAppIntent = Intent(context, MainActivity::class.java)
            val openAppPending = PendingIntent.getActivity(
                context, 0, openAppIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.panel_left, openAppPending)
            views.setOnClickPendingIntent(R.id.panel_right, openAppPending)
            views.setOnClickPendingIntent(R.id.tv_fx_rates, openAppPending)

            val toggleSecIntent = Intent(context, DualTimeWeatherWidget::class.java).apply {
                action = ACTION_TOGGLE_SECONDS
                component = ComponentName(context, DualTimeWeatherWidget::class.java)
            }
            val toggleSecPending = PendingIntent.getBroadcast(
                context, 103, toggleSecIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.clock_box_left, toggleSecPending)
            views.setOnClickPendingIntent(R.id.clock_box_right, toggleSecPending)

            val glanceIntent = Intent(context, DualTimeWeatherWidget::class.java).apply {
                action = ACTION_TOGGLE_GLANCE
                component = ComponentName(context, DualTimeWeatherWidget::class.java)
            }
            val glancePending = PendingIntent.getBroadcast(
                context, 102, glanceIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_widget_glance, glancePending)

            val refreshIntent = Intent(context, DualTimeWeatherWidget::class.java).apply {
                action = ACTION_MANUAL_REFRESH
                component = ComponentName(context, DualTimeWeatherWidget::class.java)
            }
            val refreshPending = PendingIntent.getBroadcast(
                context, 101, refreshIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_widget_refresh, refreshPending)

            return views
        }

        private fun bindSlot(
            views: RemoteViews,
            data: CitySlotData,
            bgId: Int,
            lensId: Int,
            particlesId: Int,
            cityId: Int,
            rhythmId: Int,
            tempId: Int,
            solarId: Int,
            lunarId: Int,
            radarId: Int,
            glassLvl: Int,
            themeOverride: String,
            moodStyle: String
        ) {
            val severe = isSevereWeather(data.weather.temp, data.weather.code, !data.isVietnam)
            val lunar = LunarCalendar.convertSolar2Lunar(data.now.dayOfMonth, data.now.monthValue, data.now.year, 7.0)

            views.setTextViewText(cityId, data.cityName)
            views.setTextViewText(rhythmId, buildContextRhythmTag(data.now))
            views.setTextViewText(tempId, "${data.weather.temp}°")
            views.setTextColor(tempId, getTemperatureColor(data.weather.temp))
            views.setTextViewText(solarId, formatFullSolarDate(data.now))
            views.setTextViewText(lunarId, lunar.formatFullCanChi())
            views.setTextViewText(radarId, buildNextSunRadar(data.now, !data.isVietnam))

            views.setInt(
                lunarId,
                "setBackgroundResource",
                if (lunar.isSpecialDay()) R.drawable.bg_lunar_special else R.drawable.bg_lunar_normal
            )

            // Apply high-contrast Day vs Evening/Night card gradient with exact transparency level
            views.setImageViewBitmap(
                bgId,
                WeatherVisualArt.createCardBitmap(data.now.hour, severe, glassLvl, themeOverride, moodStyle)
            )

            views.setImageViewResource(
                lensId,
                pickLensOverlay(data.weather.temp, data.weather.code, glassLvl)
            )

            val seedMin = data.now.hour * 60 + data.now.minute
            views.setImageViewBitmap(
                particlesId,
                WeatherVisualArt.createParticleBitmap(data.weather.temp, data.weather.code, seedMin)
            )
        }

        fun pickLensOverlay(temp: Int, code: Int, glassLvl: Int): Int {
            if (glassLvl == 4) return R.drawable.bg_lens_clear
            return when {
                temp <= 0 || code in listOf(71, 73, 75, 77, 85, 86) -> R.drawable.bg_lens_frost
                code in listOf(51, 53, 55, 61, 63, 65, 80, 81, 82, 95, 96, 99) -> R.drawable.bg_lens_rain
                else -> R.drawable.bg_lens_clear
            }
        }

        fun isSevereWeather(temp: Int, code: Int, isEdmonton: Boolean): Boolean {
            if (code in listOf(75, 86, 95, 96, 99)) return true
            if (isEdmonton && temp <= -20) return true
            return false
        }

        private fun weatherLabel(code: Int): String = when (code) {
            0 -> "Trời quang"
            1, 2 -> "Ít mây"
            3 -> "Nhiều mây"
            45, 48 -> "Sương mù"
            in 51..55 -> "Mưa phùn"
            in 61..67, in 80..82 -> "Có mưa"
            in 71..77, 85, 86 -> "Tuyết rơi"
            in 95..99 -> "Dông bão"
            else -> "Ổn định"
        }

        fun fetchWeather(lat: Double, lon: Double, fallback: WeatherInfo): WeatherInfo {
            return try {
                val urlStr = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m&daily=weather_code,temperature_2m_max,temperature_2m_min&forecast_days=5&timezone=auto"
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                    requestMethod = "GET"
                }
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val json = JSONObject(text)
                val current = json.getJSONObject("current")
                val daily = json.getJSONObject("daily")
                val times = daily.getJSONArray("time")
                val maxArr = daily.getJSONArray("temperature_2m_max")
                val minArr = daily.getJSONArray("temperature_2m_min")
                val codeArr = daily.getJSONArray("weather_code")

                val sb = StringBuilder()
                for (i in 0 until times.length()) {
                    val dateParts = times.getString(i).split("-")
                    val dLabel = if (dateParts.size == 3) "${dateParts[2]}/${dateParts[1]}" else times.getString(i)
                    val tMin = Math.round(minArr.getDouble(i)).toInt()
                    val tMax = Math.round(maxArr.getDouble(i)).toInt()
                    val wTag = weatherLabel(codeArr.getInt(i))
                    if (i > 0) sb.append("  |  ")
                    sb.append("$dLabel ($wTag): $tMin°..$tMax°")
                }

                WeatherInfo(
                    temp = Math.round(current.getDouble("temperature_2m")).toInt(),
                    code = current.getInt("weather_code"),
                    humidity = current.getInt("relative_humidity_2m"),
                    wind = Math.round(current.getDouble("wind_speed_10m")).toInt(),
                    forecast5Days = sb.toString(),
                    isLive = true
                )
            } catch (_: Exception) {
                fallback.copy(isLive = false)
            }
        }

        fun fetchFxRates(fallback: FxRates): FxRates {
            return try {
                val conn = (URL("https://open.er-api.com/v6/latest/USD").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                    requestMethod = "GET"
                }
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val json = JSONObject(text)
                val rates = json.getJSONObject("rates")
                val usdToVnd = rates.getDouble("VND")
                val usdToCad = rates.getDouble("CAD")
                val cadToVnd = usdToVnd / usdToCad
                FxRates(
                    cadToVnd = Math.round(cadToVnd).toInt(),
                    usdToVnd = Math.round(usdToVnd).toInt(),
                    isLive = true
                )
            } catch (_: Exception) {
                fallback.copy(isLive = false)
            }
        }
    }
}
