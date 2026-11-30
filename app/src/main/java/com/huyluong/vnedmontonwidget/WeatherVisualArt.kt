package com.huyluong.vnedmontonwidget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.sin
import kotlin.random.Random

object WeatherVisualArt {

    /**
     * Renders the outer shell rounded rectangle with exact opacity for glassLvl:
     * 0 = 80% transparent (very light tint)
     * 1 = 50% transparent
     * 2 = 25% transparent
     * 3 = Solid dark glass
     * 4 = 0% background (100% clear center) with crisp glass border
     */
    fun createShellBitmap(glassLvl: Int): Bitmap {
        val w = 480
        val h = 300
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val rect = RectF(2f, 2f, w - 2f, h - 2f)
        val radius = 36f

        val (fillAlpha, strokeAlpha) = when (glassLvl) {
            0 -> Pair(16, 75)     // 80% transparent
            1 -> Pair(46, 110)    // 50% transparent
            2 -> Pair(95, 145)    // 25% transparent
            3 -> Pair(205, 185)   // Solid
            else -> Pair(0, 155)  // 0% background with crisp border
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (fillAlpha > 0) {
            paint.style = Paint.Style.FILL
            paint.color = if (glassLvl == 3) {
                Color.argb(fillAlpha, 15, 23, 42)
            } else {
                Color.argb(fillAlpha, 255, 255, 255)
            }
            canvas.drawRoundRect(rect, radius, radius, paint)
        }

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.2f
        paint.color = Color.argb(strokeAlpha, 255, 255, 255)
        canvas.drawRoundRect(rect, radius, radius, paint)
        return bmp
    }

    /**
     * Renders each city card with:
     * - Unmistakable Day (05:00..16:59) vs Evening/Night (17:00..04:59) color contrast!
     * - Exact transparency level (0=80% transparent, 1=50%, 2=25%, 3=Solid, 4=0% bg + crisp border)!
     */
    fun createCardBitmap(
        hour: Int,
        isSevere: Boolean,
        glassLvl: Int,
        themeOverride: String,
        moodStyle: String
    ): Bitmap {
        val w = 320
        val h = 260
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val rect = RectF(2f, 2f, w - 2f, h - 2f)
        val radius = 28f

        // Determine time bucket with strong visual contrast:
        // Day = 05:00..16:59 (bright, sunlit, vivid)
        // Evening/Dusk = 17:00..18:59 (deep sunset purple-crimson)
        // Night = 19:00..04:59 (deep pitch indigo/midnight)
        val bucket = when {
            themeOverride == "morning" -> "morning"
            themeOverride == "noon" -> "noon"
            themeOverride == "twilight" || themeOverride == "afternoon" -> "evening"
            themeOverride == "night" -> "night"
            isSevere -> "alert"
            hour in 5..10 -> "morning"
            hour in 11..16 -> "noon"
            hour in 17..18 -> "evening"
            else -> "night"
        }

        val isDayBucket = bucket == "morning" || bucket == "noon"

        // High-contrast Day vs Evening/Night color palettes for all 7 Mood Styles
        val (rgbStart, rgbEnd, rgbBorder) = when (moodStyle) {
            "cyber" -> if (isDayBucket) {
                Triple(intArrayOf(6, 182, 212), intArrayOf(59, 130, 246), intArrayOf(34, 211, 238))      // Bright Electric Cyan -> Sky
            } else {
                Triple(intArrayOf(24, 10, 48), intArrayOf(88, 28, 135), intArrayOf(244, 114, 182))       // Deep Neon Night Violet
            }
            "pastel" -> if (isDayBucket) {
                Triple(intArrayOf(125, 211, 252), intArrayOf(253, 224, 71), intArrayOf(255, 255, 255))   // Bright Pastel Sky -> Lemon Sun
            } else {
                Triple(intArrayOf(30, 27, 75), intArrayOf(76, 29, 149), intArrayOf(196, 181, 253))      // Deep Twilight Indigo
            }
            "aurora" -> if (isDayBucket) {
                Triple(intArrayOf(16, 185, 129), intArrayOf(56, 189, 248), intArrayOf(167, 243, 208))   // Bright Emerald -> Sky Day
            } else {
                Triple(intArrayOf(4, 24, 32), intArrayOf(17, 24, 68), intArrayOf(52, 211, 153))         // Deep Midnight Aurora
            }
            "gold" -> if (isDayBucket) {
                Triple(intArrayOf(251, 191, 36), intArrayOf(234, 88, 12), intArrayOf(254, 240, 138))    // Bright Sunlit Gold -> Amber
            } else {
                Triple(intArrayOf(24, 16, 12), intArrayOf(69, 26, 3), intArrayOf(245, 158, 11))         // Deep Espresso Night
            }
            "ocean" -> if (isDayBucket) {
                Triple(intArrayOf(14, 165, 233), intArrayOf(45, 212, 191), intArrayOf(186, 230, 253))   // Bright Tropical Lagoon
            } else {
                Triple(intArrayOf(2, 12, 27), intArrayOf(15, 23, 42), intArrayOf(56, 189, 248))         // Deep Abyssal Midnight
            }
            "sakura" -> if (isDayBucket) {
                Triple(intArrayOf(251, 113, 133), intArrayOf(253, 186, 116), intArrayOf(255, 241, 242)) // Bright Cherry Blossom -> Peach
            } else {
                Triple(intArrayOf(44, 6, 26), intArrayOf(30, 27, 75), intArrayOf(251, 113, 133))        // Deep Plum Night
            }
            else -> when (bucket) { // "ios" default
                "alert" -> Triple(intArrayOf(185, 28, 28), intArrayOf(217, 119, 6), intArrayOf(253, 224, 71))
                "morning" -> Triple(intArrayOf(14, 165, 233), intArrayOf(245, 158, 11), intArrayOf(254, 240, 138))  // Sky Blue -> Warm Morning Gold
                "noon" -> Triple(intArrayOf(2, 132, 199), intArrayOf(56, 189, 248), intArrayOf(255, 255, 255))      // Crisp Bright Azure Day
                "evening" -> Triple(intArrayOf(88, 28, 135), intArrayOf(194, 65, 12), intArrayOf(251, 146, 60))     // Deep Sunset Violet -> Burnt Orange
                else -> Triple(intArrayOf(3, 7, 18), intArrayOf(15, 23, 42), intArrayOf(100, 116, 139))             // Pitch Midnight Black-Blue
            }
        }

        // Exact opacity mapping for all 5 transparency levels:
        // 0 = 80% transparent (alpha 52 / 255)
        // 1 = 50% transparent (alpha 128 / 255)
        // 2 = 25% transparent (alpha 192 / 255)
        // 3 = Solid opaque (alpha 248 / 255)
        // 4 = 0% background (alpha 0) with crisp border!
        val (bgAlpha, borderAlpha) = when (glassLvl) {
            0 -> Pair(52, 125)
            1 -> Pair(128, 175)
            2 -> Pair(192, 210)
            3 -> Pair(248, 240)
            else -> Pair(0, 190)
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (bgAlpha > 0) {
            val startColor = Color.argb(bgAlpha, rgbStart[0], rgbStart[1], rgbStart[2])
            val endColor = Color.argb(bgAlpha, rgbEnd[0], rgbEnd[1], rgbEnd[2])
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), startColor, endColor, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(rect, radius, radius, paint)
            paint.shader = null
        }

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.6f
        paint.color = Color.argb(borderAlpha, rgbBorder[0], rgbBorder[1], rgbBorder[2])
        canvas.drawRoundRect(rect, radius, radius, paint)

        return bmp
    }

    fun createParticleBitmap(temp: Int, code: Int, seedMinute: Int): Bitmap {
        val w = 320
        val h = 240
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val isSnow = temp <= 0 || code in listOf(71, 73, 75, 77, 85, 86)
        val isRain = !isSnow && code in listOf(51, 53, 55, 61, 63, 65, 80, 81, 82, 95, 96, 99)

        if (!isSnow && !isRain) return bmp

        val rng = Random(seedMinute * 37 + code)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        if (isSnow) {
            for (i in 0 until 20) {
                val depth = i % 3
                val baseX = rng.nextFloat() * w
                val sway = sin((seedMinute * 0.45 + i).toDouble()).toFloat() * (4f + depth * 2.5f)
                val x = (baseX + sway + w) % w
                val baseY = rng.nextFloat() * h
                val speed = 11f + depth * 6f
                val y = (baseY + (seedMinute * speed)) % h

                val radius = when (depth) {
                    0 -> 2.0f + rng.nextFloat() * 1.2f
                    1 -> 2.8f + rng.nextFloat() * 1.5f
                    else -> 1.6f + rng.nextFloat() * 1.0f
                }

                val haloAlpha = when (depth) {
                    0 -> 30
                    1 -> 46
                    else -> 24
                }
                paint.style = Paint.Style.FILL
                paint.shader = RadialGradient(
                    x, y, radius * 2.3f,
                    intArrayOf(
                        Color.argb(haloAlpha + 60, 255, 255, 255),
                        Color.argb(haloAlpha, 224, 242, 254),
                        Color.argb(0, 255, 255, 255)
                    ),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawCircle(x, y, radius * 2.3f, paint)
                paint.shader = null

                val coreAlpha = if (depth == 1) 165 else 115
                paint.color = Color.argb(coreAlpha, 255, 255, 255)
                canvas.drawCircle(x, y, radius * 0.7f, paint)
            }
        } else {
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            for (i in 0 until 22) {
                val x = rng.nextFloat() * w
                val baseY = rng.nextFloat() * h
                val y = (baseY + (seedMinute * 26f)) % h
                val len = 8f + rng.nextFloat() * 9f
                val alpha = 50 + rng.nextInt(65)

                paint.strokeWidth = 1.1f
                paint.color = Color.argb(alpha, 186, 230, 253)
                canvas.drawLine(x, y, x - 2.2f, y + len, paint)
            }
        }
        return bmp
    }
}
