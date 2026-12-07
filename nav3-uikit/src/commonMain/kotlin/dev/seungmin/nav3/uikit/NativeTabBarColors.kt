package dev.seungmin.nav3.uikit

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Colors of the tab bar of [NativeTabDisplay]. A color left at [Color.Unspecified] keeps the
 * system color.
 *
 * [selectedIcon] and [unselectedIcon] color the icon and the title of the selected tab and of
 * the other tabs; [badge] and [badgeContent] are the background and the text of tab badges.
 *
 * On iOS the colors go into the tab bar's item appearance; the tab bar's background and material
 * stay with the system. The Liquid Glass tab bar of iOS 27 draws unselected tabs in the system
 * color, whatever [unselectedIcon] is. Other platforms use the colors in the default tab
 * bar; an app that passes its own `tabBar` draws its own colors.
 */
@Immutable
public class NativeTabBarColors(
    public val selectedIcon: Color = Color.Unspecified,
    public val unselectedIcon: Color = Color.Unspecified,
    public val badge: Color = Color.Unspecified,
    public val badgeContent: Color = Color.Unspecified,
) {
    override fun equals(other: Any?): Boolean =
        other is NativeTabBarColors &&
            selectedIcon == other.selectedIcon &&
            unselectedIcon == other.unselectedIcon &&
            badge == other.badge &&
            badgeContent == other.badgeContent

    override fun hashCode(): Int {
        var result = selectedIcon.hashCode()
        result = 31 * result + unselectedIcon.hashCode()
        result = 31 * result + badge.hashCode()
        result = 31 * result + badgeContent.hashCode()
        return result
    }

    override fun toString(): String =
        "NativeTabBarColors(selectedIcon=$selectedIcon, unselectedIcon=$unselectedIcon, " +
            "badge=$badge, badgeContent=$badgeContent)"
}
