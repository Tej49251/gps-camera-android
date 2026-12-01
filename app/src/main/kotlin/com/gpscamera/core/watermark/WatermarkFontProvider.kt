package com.gpscamera.core.watermark

import android.content.Context
import android.graphics.Typeface
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.res.ResourcesCompat
import com.gpscamera.R
import com.gpscamera.core.common.WatermarkFontFamily

object WatermarkFontProvider {

    @OptIn(ExperimentalTextApi::class)
    private val manropeComposeFamily: FontFamily by lazy {
        FontFamily(
            Font(
                resId = R.font.manrope_variable,
                weight = FontWeight.Normal,
                variationSettings = FontVariation.Settings(FontVariation.weight(400))
            ),
            Font(
                resId = R.font.manrope_variable,
                weight = FontWeight.Medium,
                variationSettings = FontVariation.Settings(FontVariation.weight(500))
            ),
            Font(
                resId = R.font.manrope_variable,
                weight = FontWeight.SemiBold,
                variationSettings = FontVariation.Settings(FontVariation.weight(600))
            ),
            Font(
                resId = R.font.manrope_variable,
                weight = FontWeight.Bold,
                variationSettings = FontVariation.Settings(FontVariation.weight(700))
            )
        )
    }

    @OptIn(ExperimentalTextApi::class)
    private val interComposeFamily: FontFamily by lazy {
        FontFamily(
            Font(
                resId = R.font.inter_variable,
                weight = FontWeight.Normal,
                variationSettings = FontVariation.Settings(FontVariation.weight(400))
            ),
            Font(
                resId = R.font.inter_variable,
                weight = FontWeight.Medium,
                variationSettings = FontVariation.Settings(FontVariation.weight(500))
            ),
            Font(
                resId = R.font.inter_variable,
                weight = FontWeight.SemiBold,
                variationSettings = FontVariation.Settings(FontVariation.weight(600))
            ),
            Font(
                resId = R.font.inter_variable,
                weight = FontWeight.Bold,
                variationSettings = FontVariation.Settings(FontVariation.weight(700))
            )
        )
    }

    @OptIn(ExperimentalTextApi::class)
    private val plusJakartaComposeFamily: FontFamily by lazy {
        FontFamily(
            Font(
                resId = R.font.plus_jakarta_sans_variable,
                weight = FontWeight.Normal,
                variationSettings = FontVariation.Settings(FontVariation.weight(400))
            ),
            Font(
                resId = R.font.plus_jakarta_sans_variable,
                weight = FontWeight.Medium,
                variationSettings = FontVariation.Settings(FontVariation.weight(500))
            ),
            Font(
                resId = R.font.plus_jakarta_sans_variable,
                weight = FontWeight.SemiBold,
                variationSettings = FontVariation.Settings(FontVariation.weight(600))
            ),
            Font(
                resId = R.font.plus_jakarta_sans_variable,
                weight = FontWeight.Bold,
                variationSettings = FontVariation.Settings(FontVariation.weight(700))
            )
        )
    }

    @Volatile
    private var cachedManrope: Typeface? = null

    @Volatile
    private var cachedInter: Typeface? = null

    @Volatile
    private var cachedPlusJakarta: Typeface? = null

    fun headingComposeFont(family: WatermarkFontFamily): FontFamily = when (family) {
        WatermarkFontFamily.DefaultEditorial,
        WatermarkFontFamily.Manrope -> manropeComposeFamily
        WatermarkFontFamily.Inter -> interComposeFamily
        WatermarkFontFamily.Roboto -> FontFamily.SansSerif
        WatermarkFontFamily.PlusJakartaSans -> plusJakartaComposeFamily
    }

    fun bodyComposeFont(family: WatermarkFontFamily): FontFamily = when (family) {
        WatermarkFontFamily.DefaultEditorial,
        WatermarkFontFamily.Inter -> interComposeFamily
        WatermarkFontFamily.Manrope -> manropeComposeFamily
        WatermarkFontFamily.Roboto -> FontFamily.SansSerif
        WatermarkFontFamily.PlusJakartaSans -> plusJakartaComposeFamily
    }

    fun headingTypeface(context: Context, family: WatermarkFontFamily): Typeface = when (family) {
        WatermarkFontFamily.DefaultEditorial,
        WatermarkFontFamily.Manrope -> getManrope(context)
        WatermarkFontFamily.Inter -> getInter(context)
        WatermarkFontFamily.Roboto -> Typeface.SANS_SERIF
        WatermarkFontFamily.PlusJakartaSans -> getPlusJakarta(context)
    }

    fun bodyTypeface(context: Context, family: WatermarkFontFamily): Typeface = when (family) {
        WatermarkFontFamily.DefaultEditorial,
        WatermarkFontFamily.Inter -> getInter(context)
        WatermarkFontFamily.Manrope -> getManrope(context)
        WatermarkFontFamily.Roboto -> Typeface.SANS_SERIF
        WatermarkFontFamily.PlusJakartaSans -> getPlusJakarta(context)
    }

    private fun getManrope(context: Context): Typeface =
        cachedManrope ?: loadFontSafe(context, R.font.manrope_variable).also { cachedManrope = it }

    private fun getInter(context: Context): Typeface =
        cachedInter ?: loadFontSafe(context, R.font.inter_variable).also { cachedInter = it }

    private fun getPlusJakarta(context: Context): Typeface =
        cachedPlusJakarta ?: loadFontSafe(context, R.font.plus_jakarta_sans_variable).also {
            cachedPlusJakarta = it
        }

    private fun loadFontSafe(context: Context, fontRes: Int): Typeface =
        runCatching { ResourcesCompat.getFont(context.applicationContext, fontRes) }
            .getOrNull() ?: Typeface.SANS_SERIF
}
