package com.huyluong.vnedmontonwidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.Switch
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId
import java.time.ZonedDateTime

class MainActivity : AppCompatActivity() {

    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val animHandler = Handler(Looper.getMainLooper())
    private var animTick = 0
    private var isUpdatingMoodRadios = false

    private val previewAnimRunnable = object : Runnable {
        override fun run() {
            animTick++
            updateAnimatedLayersOnly()
            animHandler.postDelayed(this, 650L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            setContentView(R.layout.activity_main)
            WeatherSyncWorker.schedule(this)

            setupCurrencyConverter()
            setupSwitchesAndRadios()
            refreshPreview(forceNetwork = true)

            val toggleSecListener = View.OnClickListener {
                val next = !DualTimeWeatherWidget.isShowSeconds(this)
                DualTimeWeatherWidget.setShowSeconds(this, next)
                findViewById<Switch>(R.id.sw_show_seconds)?.isChecked = next
                refreshPreview(forceNetwork = false)
                DualTimeWeatherWidget.refreshAllWidgetsFromCache(this)
            }
            findViewById<View>(R.id.clock_box_left)?.setOnClickListener(toggleSecListener)
            findViewById<View>(R.id.clock_box_right)?.setOnClickListener(toggleSecListener)

            findViewById<TextView>(R.id.btn_widget_glance)?.setOnClickListener {
                val next = !DualTimeWeatherWidget.isGlanceMode(this)
                DualTimeWeatherWidget.setGlanceMode(this, next)
                findViewById<Switch>(R.id.sw_glance_mode)?.isChecked = next
                refreshPreview(forceNetwork = false)
                DualTimeWeatherWidget.refreshAllWidgetsFromCache(this)
            }

            findViewById<TextView>(R.id.btn_widget_refresh)?.setOnClickListener {
                refreshPreview(forceNetwork = true)
                DualTimeWeatherWidget.syncAndUpdateAll(this, showDoneToast = true)
            }

            findViewById<Button>(R.id.btn_refresh)?.setOnClickListener {
                refreshPreview(forceNetwork = true)
                DualTimeWeatherWidget.syncAndUpdateAll(this, showDoneToast = true)
            }

            findViewById<Button>(R.id.btn_pin_widget)?.setOnClickListener {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        val appWidgetManager = getSystemService(AppWidgetManager::class.java)
                        val myProvider = ComponentName(this, DualTimeWeatherWidget::class.java)
                        if (appWidgetManager != null && appWidgetManager.isRequestPinAppWidgetSupported) {
                            appWidgetManager.requestPinAppWidget(myProvider, null, null)
                            return@setOnClickListener
                        }
                    }
                    Toast.makeText(this, "Nhấn giữ màn hình chính -> Tiện ích -> VN - Edmonton.", Toast.LENGTH_LONG).show()
                } catch (_: Exception) {
                    Toast.makeText(this, "Nhấn giữ màn hình chính -> Tiện ích -> VN - Edmonton.", Toast.LENGTH_LONG).show()
                }
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Lỗi khởi tạo: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun setupCurrencyConverter() {
        val etAmount = findViewById<EditText>(R.id.et_fx_amount)
        val rgCurrency = findViewById<RadioGroup>(R.id.rg_fx_currency)

        etAmount?.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                updateCurrencyResult()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        rgCurrency?.setOnCheckedChangeListener { _, _ ->
            updateCurrencyResult()
        }
        updateCurrencyResult()
    }

    private fun updateCurrencyResult() {
        val etAmount = findViewById<EditText>(R.id.et_fx_amount)
        val rgCurrency = findViewById<RadioGroup>(R.id.rg_fx_currency)
        val tvResult = findViewById<TextView>(R.id.tv_fx_converted_result)

        val amount = etAmount?.text?.toString()?.toDoubleOrNull() ?: 0.0
        val fx = DualTimeWeatherWidget.getCachedFx(this)
        val isCad = rgCurrency?.checkedRadioButtonId != R.id.rb_fx_usd
        val rate = if (isCad) fx.cadToVnd else fx.usdToVnd
        val vndTotal = Math.round(amount * rate).toInt()
        tvResult?.text = "= ${DualTimeWeatherWidget.formatVnd(vndTotal)} (Tỷ giá: ${DualTimeWeatherWidget.formatVnd(rate)})"
    }

    private fun setupSwitchesAndRadios() {
        val swShowSec = findViewById<Switch>(R.id.sw_show_seconds)
        swShowSec?.isChecked = DualTimeWeatherWidget.isShowSeconds(this)
        swShowSec?.setOnCheckedChangeListener { _, isChecked ->
            DualTimeWeatherWidget.setShowSeconds(this, isChecked)
            refreshPreview(forceNetwork = false)
            DualTimeWeatherWidget.refreshAllWidgetsFromCache(this)
        }

        val swShowFx = findViewById<Switch>(R.id.sw_show_fx)
        swShowFx?.isChecked = DualTimeWeatherWidget.isFxBarVisible(this)
        swShowFx?.setOnCheckedChangeListener { _, isChecked ->
            DualTimeWeatherWidget.setFxBarVisible(this, isChecked)
            refreshPreview(forceNetwork = false)
            DualTimeWeatherWidget.refreshAllWidgetsFromCache(this)
        }

        val swSwap = findViewById<Switch>(R.id.sw_swap_sides)
        swSwap?.isChecked = DualTimeWeatherWidget.isSwappedSides(this)
        swSwap?.setOnCheckedChangeListener { _, isChecked ->
            DualTimeWeatherWidget.setSwappedSides(this, isChecked)
            refreshPreview(forceNetwork = false)
            DualTimeWeatherWidget.refreshAllWidgetsFromCache(this)
        }

        val swGlance = findViewById<Switch>(R.id.sw_glance_mode)
        swGlance?.isChecked = DualTimeWeatherWidget.isGlanceMode(this)
        swGlance?.setOnCheckedChangeListener { _, isChecked ->
            DualTimeWeatherWidget.setGlanceMode(this, isChecked)
            refreshPreview(forceNetwork = false)
            DualTimeWeatherWidget.refreshAllWidgetsFromCache(this)
        }

        val rgMood1 = findViewById<RadioGroup>(R.id.rg_mood_style_row1)
        val rgMood2 = findViewById<RadioGroup>(R.id.rg_mood_style_row2)

        isUpdatingMoodRadios = true
        when (DualTimeWeatherWidget.getMoodStyle(this)) {
            "cyber" -> rgMood1?.check(R.id.rb_style_cyber)
            "pastel" -> rgMood1?.check(R.id.rb_style_pastel)
            "aurora" -> rgMood1?.check(R.id.rb_style_aurora)
            "gold" -> rgMood2?.check(R.id.rb_style_gold)
            "ocean" -> rgMood2?.check(R.id.rb_style_ocean)
            "sakura" -> rgMood2?.check(R.id.rb_style_sakura)
            else -> rgMood1?.check(R.id.rb_style_ios)
        }
        isUpdatingMoodRadios = false

        rgMood1?.setOnCheckedChangeListener { _, checkedId ->
            if (isUpdatingMoodRadios || checkedId == -1) return@setOnCheckedChangeListener
            isUpdatingMoodRadios = true
            rgMood2?.clearCheck()
            isUpdatingMoodRadios = false
            val style = when (checkedId) {
                R.id.rb_style_cyber -> "cyber"
                R.id.rb_style_pastel -> "pastel"
                R.id.rb_style_aurora -> "aurora"
                else -> "ios"
            }
            DualTimeWeatherWidget.saveMoodStyle(this, style)
            refreshPreview(forceNetwork = false)
            DualTimeWeatherWidget.refreshAllWidgetsFromCache(this)
        }

        rgMood2?.setOnCheckedChangeListener { _, checkedId ->
            if (isUpdatingMoodRadios || checkedId == -1) return@setOnCheckedChangeListener
            isUpdatingMoodRadios = true
            rgMood1?.clearCheck()
            isUpdatingMoodRadios = false
            val style = when (checkedId) {
                R.id.rb_style_gold -> "gold"
                R.id.rb_style_ocean -> "ocean"
                R.id.rb_style_sakura -> "sakura"
                else -> "ios"
            }
            DualTimeWeatherWidget.saveMoodStyle(this, style)
            refreshPreview(forceNetwork = false)
            DualTimeWeatherWidget.refreshAllWidgetsFromCache(this)
        }

        val rgTime = findViewById<RadioGroup>(R.id.rg_time_theme)
        when (DualTimeWeatherWidget.getTimeThemeOverride(this)) {
            "morning" -> rgTime?.check(R.id.rb_time_morning)
            "noon" -> rgTime?.check(R.id.rb_time_noon)
            "afternoon", "twilight" -> rgTime?.check(R.id.rb_time_afternoon)
            "night" -> rgTime?.check(R.id.rb_time_night)
            else -> rgTime?.check(R.id.rb_time_auto)
        }
        rgTime?.setOnCheckedChangeListener { _, checkedId ->
            val mode = when (checkedId) {
                R.id.rb_time_morning -> "morning"
                R.id.rb_time_noon -> "noon"
                R.id.rb_time_afternoon -> "twilight"
                R.id.rb_time_night -> "night"
                else -> "auto"
            }
            DualTimeWeatherWidget.saveTimeThemeOverride(this, mode)
            refreshPreview(forceNetwork = false)
            DualTimeWeatherWidget.refreshAllWidgetsFromCache(this)
        }

        val rgGlass = findViewById<RadioGroup>(R.id.rg_glass_level)
        when (DualTimeWeatherWidget.getGlassLevel(this)) {
            0 -> rgGlass?.check(R.id.rb_glass_0)
            2 -> rgGlass?.check(R.id.rb_glass_2)
            3 -> rgGlass?.check(R.id.rb_glass_3)
            4 -> rgGlass?.check(R.id.rb_glass_4)
            else -> rgGlass?.check(R.id.rb_glass_1)
        }
        rgGlass?.setOnCheckedChangeListener { _, checkedId ->
            val lvl = when (checkedId) {
                R.id.rb_glass_0 -> 0
                R.id.rb_glass_2 -> 2
                R.id.rb_glass_3 -> 3
                R.id.rb_glass_4 -> 4
                else -> 1
            }
            DualTimeWeatherWidget.saveGlassLevel(this, lvl)
            refreshPreview(forceNetwork = false)
            DualTimeWeatherWidget.refreshAllWidgetsFromCache(this)
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPreview(forceNetwork = true)
        DualTimeWeatherWidget.syncAndUpdateAll(this, showDoneToast = false)
        animHandler.post(previewAnimRunnable)
    }

    override fun onPause() {
        super.onPause()
        animHandler.removeCallbacks(previewAnimRunnable)
    }

    private fun updateAnimatedLayersOnly() {
        try {
            val (vnW, edmW) = DualTimeWeatherWidget.getCachedWeather(this)
            val swapped = DualTimeWeatherWidget.isSwappedSides(this)
            val leftW = if (swapped) edmW else vnW
            val rightW = if (swapped) vnW else edmW

            findViewById<ImageView>(R.id.iv_particles_left)?.setImageBitmap(
                WeatherVisualArt.createParticleBitmap(leftW.temp, leftW.code, animTick)
            )
            findViewById<ImageView>(R.id.iv_particles_right)?.setImageBitmap(
                WeatherVisualArt.createParticleBitmap(rightW.temp, rightW.code, animTick + 5)
            )
        } catch (_: Exception) {
        }
    }

    private fun refreshPreview(forceNetwork: Boolean) {
        val (cachedVn, cachedEdm) = DualTimeWeatherWidget.getCachedWeather(this)
        val cachedFx = DualTimeWeatherWidget.getCachedFx(this)
        renderData(cachedVn, cachedEdm, cachedFx)

        if (!forceNetwork) return

        uiScope.launch {
            try {
                val (vnW, edmW, fx) = withContext(Dispatchers.IO) {
                    DualTimeWeatherWidget.fetchAllLive(this@MainActivity)
                }
                renderData(vnW, edmW, fx)
                updateCurrencyResult()
            } catch (_: Exception) {
            }
        }
    }

    private fun renderData(
        vnW: DualTimeWeatherWidget.Companion.WeatherInfo,
        edmW: DualTimeWeatherWidget.Companion.WeatherInfo,
        fx: DualTimeWeatherWidget.Companion.FxRates
    ) {
        try {
            val glassLvl = DualTimeWeatherWidget.getGlassLevel(this)
            val themeOverride = DualTimeWeatherWidget.getTimeThemeOverride(this)
            val moodStyle = DualTimeWeatherWidget.getMoodStyle(this)
            val showFx = DualTimeWeatherWidget.isFxBarVisible(this)
            val swapped = DualTimeWeatherWidget.isSwappedSides(this)
            val glance = DualTimeWeatherWidget.isGlanceMode(this)
            val showSeconds = DualTimeWeatherWidget.isShowSeconds(this)

            // Apply exact transparency level to Outer Shell Preview
            findViewById<ImageView>(R.id.iv_shell_bg)?.setImageBitmap(
                WeatherVisualArt.createShellBitmap(glassLvl)
            )

            findViewById<LinearLayout>(R.id.header_mood_bar)?.visibility = if (glance) View.GONE else View.VISIBLE
            val detailVis = if (glance) View.GONE else View.VISIBLE
            findViewById<TextView>(R.id.tv_left_rhythm)?.visibility = detailVis
            findViewById<TextView>(R.id.tv_right_rhythm)?.visibility = detailVis
            findViewById<TextView>(R.id.tv_left_lunar)?.visibility = detailVis
            findViewById<TextView>(R.id.tv_right_lunar)?.visibility = detailVis
            findViewById<TextView>(R.id.tv_left_sun_radar)?.visibility = detailVis
            findViewById<TextView>(R.id.tv_right_sun_radar)?.visibility = detailVis

            val boxBg = if (glance) R.drawable.bg_glance_pill else R.drawable.bg_clock_3d
            findViewById<LinearLayout>(R.id.clock_box_left)?.setBackgroundResource(boxBg)
            findViewById<LinearLayout>(R.id.clock_box_right)?.setBackgroundResource(boxBg)

            val clockSizeSp = when {
                showSeconds && glance -> 23f
                showSeconds -> 20f
                glance -> 31f
                else -> 26f
            }
            val fmt24 = if (showSeconds) "HH:mm:ss" else "HH:mm"
            val fmt12 = if (showSeconds) "h:mm:ss" else "h:mm"

            for (cid in listOf(R.id.clock_left_vn, R.id.clock_left_edm, R.id.clock_right_edm, R.id.clock_right_vn)) {
                findViewById<TextClock>(cid)?.apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, clockSizeSp)
                    format24Hour = fmt24
                    format12Hour = fmt12
                }
            }

            val fxBar = findViewById<LinearLayout>(R.id.footer_fx_bar)
            fxBar?.visibility = if (showFx) View.VISIBLE else View.GONE
            fxBar?.setBackgroundResource(
                if (glassLvl == 4) R.drawable.bg_fx_footer_bordered_clear else R.drawable.bg_fx_footer
            )

            val vnNow = ZonedDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"))
            val edmNow = ZonedDateTime.now(ZoneId.of("America/Edmonton"))

            findViewById<TextView>(R.id.tv_living_mood)?.text =
                DualTimeWeatherWidget.buildLivingMoodText(vnNow, vnW, edmNow, edmW)

            val vnTimeStr = String.format("%02d:%02d", vnNow.hour, vnNow.minute)
            val edmTimeStr = String.format("%02d:%02d", edmNow.hour, edmNow.minute)
            val callStatus = if (vnNow.hour in 7..22 && edmNow.hour in 7..22) {
                "Khung giờ tốt ($vnTimeStr VN / $edmTimeStr EDM) - Tiện gọi điện!"
            } else {
                "Hiện tại ($vnTimeStr VN / $edmTimeStr EDM) - Một bên đang nghỉ ngơi."
            }
            findViewById<TextView>(R.id.tv_call_window_status)?.text = callStatus

            val vnSlot = DualTimeWeatherWidget.Companion.CitySlotData(true, "Việt Nam", vnNow, vnW)
            val edmSlot = DualTimeWeatherWidget.Companion.CitySlotData(false, "Edmonton", edmNow, edmW)
            val leftData = if (swapped) edmSlot else vnSlot
            val rightData = if (swapped) vnSlot else edmSlot

            findViewById<TextClock>(R.id.clock_left_vn)?.visibility = if (leftData.isVietnam) View.VISIBLE else View.GONE
            findViewById<TextClock>(R.id.clock_left_edm)?.visibility = if (!leftData.isVietnam) View.VISIBLE else View.GONE
            findViewById<TextClock>(R.id.clock_right_edm)?.visibility = if (!rightData.isVietnam) View.VISIBLE else View.GONE
            findViewById<TextClock>(R.id.clock_right_vn)?.visibility = if (rightData.isVietnam) View.VISIBLE else View.GONE

            bindPreviewSlot(leftData, R.id.iv_bg_left, R.id.lens_left, R.id.iv_particles_left,
                R.id.tv_left_city, R.id.tv_left_rhythm, R.id.tv_left_temp, R.id.tv_left_solar,
                R.id.tv_left_lunar, R.id.tv_left_sun_radar, glassLvl, themeOverride, moodStyle)
            bindPreviewSlot(rightData, R.id.iv_bg_right, R.id.lens_right, R.id.iv_particles_right,
                R.id.tv_right_city, R.id.tv_right_rhythm, R.id.tv_right_temp, R.id.tv_right_solar,
                R.id.tv_right_lunar, R.id.tv_right_sun_radar, glassLvl, themeOverride, moodStyle)

            findViewById<TextView>(R.id.tv_fx_rates)?.text =
                "CAD: ${DualTimeWeatherWidget.formatVnd(fx.cadToVnd)} • USD: ${DualTimeWeatherWidget.formatVnd(fx.usdToVnd)}"
            findViewById<TextView>(R.id.btn_widget_glance)?.text = if (glance) "Đầy đủ" else "Gọn"

            findViewById<TextView>(R.id.tv_forecast_5days)?.text =
                "Việt Nam:\n" + vnW.forecast5Days + "\n\nEdmonton:\n" + edmW.forecast5Days

            val statusSuffix = if (vnW.isLive && edmW.isLive) "Trực tiếp" else "Lưu tạm"
            val lastSync = DualTimeWeatherWidget.getLastSyncText(this)
            findViewById<TextView>(R.id.tv_sync_status)?.text = "Cập nhật: $lastSync ($statusSuffix) • Tự động mỗi 15 phút"
        } catch (_: Exception) {
        }
    }

    private fun bindPreviewSlot(
        data: DualTimeWeatherWidget.Companion.CitySlotData,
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
        val severe = DualTimeWeatherWidget.isSevereWeather(data.weather.temp, data.weather.code, !data.isVietnam)
        val lunar = LunarCalendar.convertSolar2Lunar(data.now.dayOfMonth, data.now.monthValue, data.now.year, 7.0)

        findViewById<TextView>(cityId)?.text = data.cityName
        findViewById<TextView>(rhythmId)?.text = DualTimeWeatherWidget.buildContextRhythmTag(data.now)
        findViewById<TextView>(tempId)?.apply {
            text = "${data.weather.temp}°"
            setTextColor(DualTimeWeatherWidget.getTemperatureColor(data.weather.temp))
        }
        findViewById<TextView>(solarId)?.text = DualTimeWeatherWidget.formatFullSolarDate(data.now)
        findViewById<TextView>(lunarId)?.apply {
            text = lunar.formatFullCanChi()
            setBackgroundResource(if (lunar.isSpecialDay()) R.drawable.bg_lunar_special else R.drawable.bg_lunar_normal)
        }
        findViewById<TextView>(radarId)?.text = DualTimeWeatherWidget.buildNextSunRadar(data.now, !data.isVietnam)
        findViewById<ImageView>(bgId)?.setImageBitmap(
            WeatherVisualArt.createCardBitmap(data.now.hour, severe, glassLvl, themeOverride, moodStyle)
        )
        findViewById<ImageView>(lensId)?.setImageResource(
            DualTimeWeatherWidget.pickLensOverlay(data.weather.temp, data.weather.code, glassLvl)
        )
        findViewById<ImageView>(particlesId)?.setImageBitmap(
            WeatherVisualArt.createParticleBitmap(data.weather.temp, data.weather.code, animTick)
        )
    }
}
