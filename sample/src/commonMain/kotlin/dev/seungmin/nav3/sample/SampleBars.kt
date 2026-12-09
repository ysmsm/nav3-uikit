package dev.seungmin.nav3.sample

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// What the sample's bars and sheets show. Entry providers are common code, but on iOS the app sets
// titles, bar buttons, sheet detents, and tab images on the UIKit objects, so these helpers have
// an iOS actual that does that and an Android and desktop actual that keeps the common behaviour.

/**
 * Metadata that shows the native navigation bar titled [title] on iOS, with a large title where
 * [large]. Other platforms only get [dev.seungmin.nav3.uikit.NativeNavigation.navigationBar].
 */
expect fun screenBar(title: String, large: Boolean = false): Map<String, Any>

/**
 * Metadata that shows the entry as a sheet. On iOS the sheet has a grabber and opens at the medium
 * detent where [medium], or at the large detent otherwise.
 */
expect fun sheet(medium: Boolean = false): Map<String, Any>

/** Sets the native bar's title to "Toolbar [count]" and adds an Add button that calls [onAdd]. */
@Composable
expect fun ToolbarItems(count: Int, onAdd: () -> Unit)

/** Adds Save and Share buttons to the native bar; the Save heart is filled while [saved]. */
@Composable
expect fun TripItems(saved: Boolean, onSave: () -> Unit)

/** The title and SF Symbol of a tab. */
class TabItem(val title: String, val symbol: String)

internal val restartTabNames = listOf("First", "Second")

/**
 * The tab whose root key is [root], in every tab sample. The iOS tabs and the Compose [TabBar]
 * both read it, so the labels the UI tests look for are the same everywhere.
 */
fun tabItem(root: Any?): TabItem = when (root) {
    Home -> TabItem("Home", "house")
    SearchHome -> TabItem("Search", "magnifyingglass")
    Profile -> TabItem("Profile", "person.crop.circle")
    is TabRoot -> TabItem(restartTabNames[root.tab], "circle")
    ShowcaseDiscover -> TabItem("Discover", "safari")
    ShowcaseSaved -> TabItem("Saved", "heart")
    ShowcaseProfile -> TabItem("Profile", "person.crop.circle")
    else -> TabItem(root?.toString() ?: "", "circle")
}

/**
 * The tab bar to pass as `tabBar`. [badges] holds each tab's badge, or null for none. On iOS with
 * UIKit containers it sets the badges on the native tabs and draws nothing; elsewhere it draws
 * [TabBar].
 */
@Composable
expect fun AppTabBar(roots: List<Any?>, selected: Int, badges: List<String?> = emptyList(), onSelect: (Int) -> Unit)

/**
 * Each native tab's title and badge as UIKit holds them, such as "Home:-,Search:1,Profile:-" ("-"
 * for no badge), read back from the `UITab`s of the tab bar controller that shows the screen. The UI
 * tests read it where iOS 26 leaves the badge out of the accessibility tree. Null outside a native
 * tab display.
 */
@Composable
expect fun nativeTabBadges(): String?

/**
 * The tab bar drawn in Compose: on platforms other than iOS, and on iOS with
 * `NativeContainers.Compose`. A badge sits next to its tab's title, outside the tab's button, so the
 * button's label stays the title.
 */
@Composable
fun TabBar(roots: List<Any?>, selected: Int, badges: List<String?> = emptyList(), onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().background(Color(0xFFF2F2F7)).navigationBarsPadding()) {
        roots.forEachIndexed { index, root ->
            Box(Modifier.weight(1f)) {
                BasicText(
                    tabItem(root).title,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Tab) { onSelect(index) }
                        .padding(vertical = 14.dp),
                    style = TextStyle(
                        color = if (index == selected) LocalAccent.current else Color.Gray,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    ),
                )
                badges.getOrNull(index)?.let { badge ->
                    BasicText(
                        badge,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 4.dp, end = 8.dp)
                            .background(Color.Red, RoundedCornerShape(50))
                            .padding(horizontal = 6.dp),
                        style = TextStyle(color = Color.White, fontSize = 12.sp),
                    )
                }
            }
        }
    }
}
