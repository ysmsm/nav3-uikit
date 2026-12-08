package dev.seungmin.nav3.uikit

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.isSpecified
import platform.UIKit.NSForegroundColorAttributeName
import platform.UIKit.UIColor
import platform.UIKit.UITabBarAppearance
import platform.UIKit.UITabBarItemStateAppearance

/** A tab bar's standard and scroll edge appearances as the system set them. */
internal class SystemTabBarAppearances(
    val standard: UITabBarAppearance,
    val scrollEdge: UITabBarAppearance?,
)

/**
 * A copy of this appearance with [colors] in every item layout: stacked, as in a portrait iPhone
 * tab bar, and inline and compact inline, as in landscape and on wider screens.
 */
internal fun UITabBarAppearance.withColors(colors: NativeTabBarColors): UITabBarAppearance {
    val appearance = copy()
    listOf(
        appearance.stackedLayoutAppearance,
        appearance.inlineLayoutAppearance,
        appearance.compactInlineLayoutAppearance,
    ).forEach { item ->
        item.selected.setForeground(colors.selectedIcon)
        item.normal.setForeground(colors.unselectedIcon)
        listOf(item.normal, item.selected, item.focused).forEach { state ->
            state.setBadgeColors(colors.badge, colors.badgeContent)
        }
    }
    return appearance
}

/** Draws the icon and the title in [color], if it is specified. */
private fun UITabBarItemStateAppearance.setForeground(color: Color) {
    if (!color.isSpecified) return
    val uiColor = color.toUIColor()
    iconColor = uiColor
    titleTextAttributes = titleTextAttributes + (NSForegroundColorAttributeName to uiColor)
}

private fun UITabBarItemStateAppearance.setBadgeColors(background: Color, content: Color) {
    if (background.isSpecified) badgeBackgroundColor = background.toUIColor()
    if (content.isSpecified) {
        badgeTextAttributes = badgeTextAttributes + (NSForegroundColorAttributeName to content.toUIColor())
    }
}

/** Extended sRGB keeps colors outside sRGB, such as Display P3 ones, as UIColor takes them. */
private fun Color.toUIColor(): UIColor {
    val color = convert(ColorSpaces.ExtendedSrgb)
    return UIColor.colorWithRed(
        red = color.red.toDouble(),
        green = color.green.toDouble(),
        blue = color.blue.toDouble(),
        alpha = color.alpha.toDouble(),
    )
}
