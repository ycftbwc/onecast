package com.onecast.app.ui.theme
import androidx.compose.foundation.shape.RoundedCornerShape; import androidx.compose.material3.MaterialTheme; import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable; import androidx.compose.ui.unit.dp; import com.onecast.app.core.model.AppThemeMode
val OneCastShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)
@Composable
fun OneCastTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val scheme = when (themeMode) {
        AppThemeMode.DARK -> OneCastDarkColorScheme
        AppThemeMode.AMOLED -> OneCastAmoledColorScheme
        AppThemeMode.LIGHT -> OneCastLightColorScheme
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = OneCastTypography,
        shapes = OneCastShapes,
        content = content,
    )
}
