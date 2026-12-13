package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

enum class AppThemeOption(
    val id: String,
    val displayName: String,
    val shortLabel: String,
    val subtitle: String,
    val effectSummary: String,
) {
    RAINY(
        id = "RAINY",
        displayName = "Rainy",
        shortLabel = "Rainy",
        subtitle = "Deep slate indigo glass & cool cyan mist",
        effectSummary = "Soft rain streaks & gentle glass droplets",
    ),
    SUMMER(
        id = "SUMMER",
        displayName = "Summer",
        shortLabel = "Summer",
        subtitle = "Warm golden-amber dusk & serene teal glass",
        effectSummary = "Warm sun rays & shimmering golden motes",
    ),
    RIVER(
        id = "RIVER",
        displayName = "River",
        shortLabel = "River",
        subtitle = "Calm aqua depth & deep teal glass",
        effectSummary = "Flowing water waves & gentle aqua ripples",
    ),
    NATURE(
        id = "NATURE",
        displayName = "Nature",
        shortLabel = "Nature",
        subtitle = "Fresh botanical emerald & moss glass",
        effectSummary = "Drifting botanical leaves & soft fireflies",
    ),
    SNOW(
        id = "SNOW",
        displayName = "Snow",
        shortLabel = "Snow",
        subtitle = "Crisp icy-slate frost & winter stillness",
        effectSummary = "Slowly drifting soft snowflakes",
    ),
    CLOUD(
        id = "CLOUD",
        displayName = "Cloud",
        shortLabel = "Cloud",
        subtitle = "Soft twilight & misty-blue horizon glass",
        effectSummary = "Slow drifting cloud wisps & wind streamlines",
    ),
    HIMA(
        id = "HIMA",
        displayName = "Hima",
        shortLabel = "Hima",
        subtitle = "Deep alpine frost & crystalline ice-blue glass",
        effectSummary = "Delicate frost crystals & chilly alpine mist",
    ),
    SAKURA_FLOWER(
        id = "SAKURA_FLOWER",
        displayName = "Sakura Flower",
        shortLabel = "Sakura",
        subtitle = "Soft dusk-plum & blossom rose glass",
        effectSummary = "Gently falling pink sakura petals",
    ),
    ZEN_TEMPLE(
        id = "ZEN_TEMPLE",
        displayName = "Zen Temple",
        shortLabel = "Zen",
        subtitle = "Calm charcoal, lantern gold & serene jade glass",
        effectSummary = "Warm rising incense glow & Zen temple arcs",
    ),
    FOREST(
        id = "FOREST",
        displayName = "Forest",
        shortLabel = "Forest",
        subtitle = "Deep woodland pine & quiet sage glass",
        effectSummary = "Dappled canopy light & drifting forest leaves",
    );

    companion object {
        val RAINY_ZEN: AppThemeOption = RAINY

        fun fromId(raw: String?): AppThemeOption = when (raw) {
            "RAINY_ZEN" -> RAINY
            "MIDNIGHT_AURORA" -> CLOUD
            "MATCHA_MIST" -> NATURE
            "WARM_SUNSET" -> SUMMER
            else -> entries.firstOrNull { it.id == raw } ?: RAINY
        }
    }
}

typealias AtmosphereType = AppThemeOption
typealias AtmosphereTheme = GlassThemePalette

enum class AtmosphereIntensity(
    val id: String,
    val label: String,
    val multiplier: Float,
) {
    OFF("OFF", "Off", 0f),
    GENTLE("GENTLE", "Gentle", 0.58f),
    CALM_FLOW("CALM_FLOW", "Calm Flow", 1.0f);

    companion object {
        fun fromId(raw: String?): AtmosphereIntensity =
            entries.firstOrNull { it.id == raw } ?: GENTLE
    }
}

data class AtmosphereConfiguration(
    val primaryTheme: AppThemeOption = AppThemeOption.RAINY,
    val activeThemes: List<AppThemeOption> = listOf(AppThemeOption.RAINY),
    val intensity: AtmosphereIntensity = AtmosphereIntensity.GENTLE,
) {
    val normalizedActiveThemes: List<AppThemeOption>
        get() = (listOf(primaryTheme) + activeThemes).distinct()

    val isMixed: Boolean
        get() = normalizedActiveThemes.size > 1

    val summaryLabel: String
        get() = normalizedActiveThemes.joinToString(" + ") { it.displayName }

    val compactSummaryLabel: String
        get() {
            val active = normalizedActiveThemes
            return if (active.size <= 2) {
                active.joinToString(" + ") { it.shortLabel }
            } else {
                "${primaryTheme.shortLabel} + ${active.size - 1}"
            }
        }
}

data class GlassThemePalette(
    val themeOption: AppThemeOption,
    val bgTop: Color,
    val bgMid: Color,
    val bgBottom: Color,
    val orbPrimary: Color,
    val orbSecondary: Color,
    val accentPrimary: Color,
    val accentSecondary: Color,
    val glassSurface: Color,
    val glassSurfaceStrong: Color,
    val glassBorderTop: Color,
    val glassBorderBottom: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val successColor: Color,
    val warningColor: Color,
    val errorColor: Color,
)

val RainyPalette = GlassThemePalette(
    themeOption = AppThemeOption.RAINY,
    bgTop = Color(0xFF060B1A),
    bgMid = Color(0xFF0D1834),
    bgBottom = Color(0xFF091329),
    orbPrimary = Color(0xFF38BDF8),
    orbSecondary = Color(0xFF6366F1),
    accentPrimary = Color(0xFF56CCF2),
    accentSecondary = Color(0xFF818CF8),
    glassSurface = Color(0x26FFFFFF),
    glassSurfaceStrong = Color(0x38FFFFFF),
    glassBorderTop = Color(0x66FFFFFF),
    glassBorderBottom = Color(0x1AFFFFFF),
    textPrimary = Color(0xFFF4F8FF),
    textSecondary = Color(0xFFB5C4DF),
    successColor = Color(0xFF4ADE80),
    warningColor = Color(0xFFFBBF24),
    errorColor = Color(0xFFF87171),
)

val SummerPalette = GlassThemePalette(
    themeOption = AppThemeOption.SUMMER,
    bgTop = Color(0xFF141118),
    bgMid = Color(0xFF231B20),
    bgBottom = Color(0xFF0E1D23),
    orbPrimary = Color(0xFFF59E0B),
    orbSecondary = Color(0xFF14B8A6),
    accentPrimary = Color(0xFFFCD34D),
    accentSecondary = Color(0xFF2DD4BF),
    glassSurface = Color(0x24FFFFFF),
    glassSurfaceStrong = Color(0x36FFFFFF),
    glassBorderTop = Color(0x66FDE68A),
    glassBorderBottom = Color(0x1A2DD4BF),
    textPrimary = Color(0xFFFFFBF2),
    textSecondary = Color(0xFFDAD2C5),
    successColor = Color(0xFF4ADE80),
    warningColor = Color(0xFFFBBF24),
    errorColor = Color(0xFFFB7185),
)

val RiverPalette = GlassThemePalette(
    themeOption = AppThemeOption.RIVER,
    bgTop = Color(0xFF04141A),
    bgMid = Color(0xFF0A2430),
    bgBottom = Color(0xFF061B24),
    orbPrimary = Color(0xFF22D3EE),
    orbSecondary = Color(0xFF0D9488),
    accentPrimary = Color(0xFF67E8F9),
    accentSecondary = Color(0xFF2DD4BF),
    glassSurface = Color(0x24FFFFFF),
    glassSurfaceStrong = Color(0x36FFFFFF),
    glassBorderTop = Color(0x66A5F3FC),
    glassBorderBottom = Color(0x1A0D9488),
    textPrimary = Color(0xFFF0FDFF),
    textSecondary = Color(0xFFB1D6DF),
    successColor = Color(0xFF34D399),
    warningColor = Color(0xFFFBBF24),
    errorColor = Color(0xFFF87171),
)

val NaturePalette = GlassThemePalette(
    themeOption = AppThemeOption.NATURE,
    bgTop = Color(0xFF06140E),
    bgMid = Color(0xFF0D261B),
    bgBottom = Color(0xFF091B13),
    orbPrimary = Color(0xFF34D399),
    orbSecondary = Color(0xFFA7F3D0),
    accentPrimary = Color(0xFF4ADE80),
    accentSecondary = Color(0xFF86EFAC),
    glassSurface = Color(0x24FFFFFF),
    glassSurfaceStrong = Color(0x36FFFFFF),
    glassBorderTop = Color(0x66D1FAE5),
    glassBorderBottom = Color(0x1A34D399),
    textPrimary = Color(0xFFF2FBF6),
    textSecondary = Color(0xFFB4D6C5),
    successColor = Color(0xFF4ADE80),
    warningColor = Color(0xFFFCD34D),
    errorColor = Color(0xFFFCA5A5),
)

val SnowPalette = GlassThemePalette(
    themeOption = AppThemeOption.SNOW,
    bgTop = Color(0xFF0B1220),
    bgMid = Color(0xFF172235),
    bgBottom = Color(0xFF101929),
    orbPrimary = Color(0xFFE0F2FE),
    orbSecondary = Color(0xFF93C5FD),
    accentPrimary = Color(0xFFE0F2FE),
    accentSecondary = Color(0xFFBAE6FD),
    glassSurface = Color(0x29FFFFFF),
    glassSurfaceStrong = Color(0x3DFFFFFF),
    glassBorderTop = Color(0x73FFFFFF),
    glassBorderBottom = Color(0x24BAE6FD),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFFC2D0E3),
    successColor = Color(0xFF4ADE80),
    warningColor = Color(0xFFFDE047),
    errorColor = Color(0xFFFCA5A5),
)

val CloudPalette = GlassThemePalette(
    themeOption = AppThemeOption.CLOUD,
    bgTop = Color(0xFF0B0E1D),
    bgMid = Color(0xFF171E38),
    bgBottom = Color(0xFF10172B),
    orbPrimary = Color(0xFFA5B4FC),
    orbSecondary = Color(0xFF7DD3FC),
    accentPrimary = Color(0xFFC7D2FE),
    accentSecondary = Color(0xFF93C5FD),
    glassSurface = Color(0x26FFFFFF),
    glassSurfaceStrong = Color(0x38FFFFFF),
    glassBorderTop = Color(0x66E0E7FF),
    glassBorderBottom = Color(0x1A93C5FD),
    textPrimary = Color(0xFFF6F8FF),
    textSecondary = Color(0xFFC0C9E2),
    successColor = Color(0xFF4ADE80),
    warningColor = Color(0xFFFBBF24),
    errorColor = Color(0xFFF87171),
)

val HimaPalette = GlassThemePalette(
    themeOption = AppThemeOption.HIMA,
    bgTop = Color(0xFF050F1D),
    bgMid = Color(0xFF0C2038),
    bgBottom = Color(0xFF08172A),
    orbPrimary = Color(0xFF7DD3FC),
    orbSecondary = Color(0xFF60A5FA),
    accentPrimary = Color(0xFFBAE6FD),
    accentSecondary = Color(0xFF7DD3FC),
    glassSurface = Color(0x26FFFFFF),
    glassSurfaceStrong = Color(0x38FFFFFF),
    glassBorderTop = Color(0x6CE0F2FE),
    glassBorderBottom = Color(0x1F38BDF8),
    textPrimary = Color(0xFFF2F9FF),
    textSecondary = Color(0xFFB5CEE6),
    successColor = Color(0xFF34D399),
    warningColor = Color(0xFFFBBF24),
    errorColor = Color(0xFFFB7185),
)

val SakuraFlowerPalette = GlassThemePalette(
    themeOption = AppThemeOption.SAKURA_FLOWER,
    bgTop = Color(0xFF160B17),
    bgMid = Color(0xFF281429),
    bgBottom = Color(0xFF1B1021),
    orbPrimary = Color(0xFFF9A8D4),
    orbSecondary = Color(0xFFC084FC),
    accentPrimary = Color(0xFFFBCFE8),
    accentSecondary = Color(0xFFF472B6),
    glassSurface = Color(0x26FFFFFF),
    glassSurfaceStrong = Color(0x38FFFFFF),
    glassBorderTop = Color(0x66FBCFE8),
    glassBorderBottom = Color(0x1AF472B6),
    textPrimary = Color(0xFFFFF7FB),
    textSecondary = Color(0xFFE0C2D6),
    successColor = Color(0xFF4ADE80),
    warningColor = Color(0xFFFCD34D),
    errorColor = Color(0xFFFDA4AF),
)

val ZenTemplePalette = GlassThemePalette(
    themeOption = AppThemeOption.ZEN_TEMPLE,
    bgTop = Color(0xFF111210),
    bgMid = Color(0xFF1E2019),
    bgBottom = Color(0xFF121A16),
    orbPrimary = Color(0xFFF59E0B),
    orbSecondary = Color(0xFF34D399),
    accentPrimary = Color(0xFFFCD34D),
    accentSecondary = Color(0xFF6EE7B7),
    glassSurface = Color(0x24FFFFFF),
    glassSurfaceStrong = Color(0x36FFFFFF),
    glassBorderTop = Color(0x66FDE68A),
    glassBorderBottom = Color(0x1A6EE7B7),
    textPrimary = Color(0xFFFFFAF0),
    textSecondary = Color(0xFFD2CEC0),
    successColor = Color(0xFF4ADE80),
    warningColor = Color(0xFFFBBF24),
    errorColor = Color(0xFFF87171),
)

val ForestPalette = GlassThemePalette(
    themeOption = AppThemeOption.FOREST,
    bgTop = Color(0xFF05110B),
    bgMid = Color(0xFF0C2117),
    bgBottom = Color(0xFF081710),
    orbPrimary = Color(0xFF22C55E),
    orbSecondary = Color(0xFF14B8A6),
    accentPrimary = Color(0xFF86EFAC),
    accentSecondary = Color(0xFF5EEAD4),
    glassSurface = Color(0x24FFFFFF),
    glassSurfaceStrong = Color(0x36FFFFFF),
    glassBorderTop = Color(0x66BBF7D0),
    glassBorderBottom = Color(0x1A22C55E),
    textPrimary = Color(0xFFF1FCF5),
    textSecondary = Color(0xFFAFD1BD),
    successColor = Color(0xFF4ADE80),
    warningColor = Color(0xFFFBBF24),
    errorColor = Color(0xFFFCA5A5),
)

val RainyZenPalette: GlassThemePalette = RainyPalette

fun paletteFor(option: AppThemeOption): GlassThemePalette = when (option) {
    AppThemeOption.RAINY -> RainyPalette
    AppThemeOption.SUMMER -> SummerPalette
    AppThemeOption.RIVER -> RiverPalette
    AppThemeOption.NATURE -> NaturePalette
    AppThemeOption.SNOW -> SnowPalette
    AppThemeOption.CLOUD -> CloudPalette
    AppThemeOption.HIMA -> HimaPalette
    AppThemeOption.SAKURA_FLOWER -> SakuraFlowerPalette
    AppThemeOption.ZEN_TEMPLE -> ZenTemplePalette
    AppThemeOption.FOREST -> ForestPalette
}

fun blendPalettes(config: AtmosphereConfiguration): GlassThemePalette {
    val active = config.normalizedActiveThemes
    val primary = paletteFor(config.primaryTheme)
    val secondaries = active.drop(1).map { paletteFor(it) }
    if (secondaries.isEmpty()) return primary

    fun blendWithSecondaries(
        primaryColor: Color,
        weight: Float,
        selector: (GlassThemePalette) -> Color,
    ): Color {
        var acc = selector(secondaries.first())
        for (i in 1 until secondaries.size) {
            acc = lerp(acc, selector(secondaries[i]), 1f / (i + 1))
        }
        return lerp(primaryColor, acc, weight)
    }

    return primary.copy(
        bgMid = blendWithSecondaries(primary.bgMid, 0.38f) { it.bgMid },
        bgBottom = blendWithSecondaries(primary.bgBottom, 0.45f) { it.bgBottom },
        orbPrimary = blendWithSecondaries(primary.orbPrimary, 0.35f) { it.orbPrimary },
        orbSecondary = blendWithSecondaries(primary.orbSecondary, 0.65f) { it.orbPrimary },
        accentSecondary = blendWithSecondaries(primary.accentSecondary, 0.65f) { it.accentPrimary },
        glassBorderTop = blendWithSecondaries(primary.glassBorderTop, 0.35f) { it.glassBorderTop },
        glassBorderBottom = blendWithSecondaries(primary.glassBorderBottom, 0.55f) { it.accentPrimary.copy(alpha = 0.22f) },
    )
}
