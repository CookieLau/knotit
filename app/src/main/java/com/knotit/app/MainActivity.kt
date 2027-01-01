package com.knotit.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.knotit.app.core.theme.KnotTheme
import com.knotit.app.data.AppContainer
import com.knotit.app.data.local.ThemeMode
import com.knotit.app.data.local.UserPreferences
import com.knotit.app.data.remote.SyncResult
import com.knotit.app.ui.calendar.CalendarMode
import com.knotit.app.ui.calendar.CalendarScreen
import com.knotit.app.ui.calendar.CalendarViewModel
import com.knotit.app.ui.home.HomeScreen
import com.knotit.app.ui.onboarding.OnboardingScreen
import com.knotit.app.ui.profile.ProfileScreen
import com.knotit.app.widget.WidgetUpdater
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.time.YearMonth

private data class DeepLink(
    val tab: String,
    val eventId: String?,
    val nonce: Long = System.nanoTime(),
)

class MainActivity : ComponentActivity() {

    private var deepLink by mutableStateOf<DeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        if (savedInstanceState == null) handleIntent(intent)
        val container = AppContainer.getInstance(this)
        setContent {
            val prefs by container.preferencesRepository.preferencesFlow.collectAsState(initial = null)
            val systemDark = isSystemInDarkTheme()
            val isDark = when (prefs?.themeMode ?: ThemeMode.SYSTEM) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            LaunchedEffect(isDark) {
                val style = if (isDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            KnotTheme(darkTheme = isDark) {
                val loadedPrefs = prefs
                if (loadedPrefs == null) {
                    // Wait for initial DataStore emission on matching paper surface to avoid any flash
                    Box(modifier = Modifier.fillMaxSize().background(KnotTheme.colors.bgPrimary))
                } else if (!loadedPrefs.hasCompletedOnboarding) {
                    val scope = rememberCoroutineScope()
                    OnboardingScreen(
                        initialDisplayName = loadedPrefs.displayName,
                        onComplete = { nickname ->
                            scope.launch {
                                if (!nickname.isNullOrBlank()) {
                                    container.preferencesRepository.setDisplayName(nickname)
                                }
                                container.knotRepository.seedInitialDemoDataIfNeeded()
                                container.preferencesRepository.setOnboardingCompleted(true)
                            }
                        },
                    )
                } else {
                    MainRoot(container = container, deepLink = deepLink)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val container = AppContainer.getInstance(this)
        lifecycleScope.launch {
            runCatching {
                val prefs = container.preferencesRepository.getPreferences()
                if (!prefs.isSignedIn || !prefs.autoSyncEnabled) return@runCatching
                val elapsed = System.currentTimeMillis() - prefs.lastSyncTimestamp
                if (elapsed >= 30_000L || container.authSyncManager.hasPendingChanges()) {
                    val result = container.authSyncManager.syncNow()
                    if (result is SyncResult.Success &&
                        (result.pulledEvents + result.pulledLogs + result.pulledPhotos > 0)
                    ) {
                        WidgetUpdater.updateAllWidgets(applicationContext)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val data = intent.data
        if (data?.scheme.equals("knotit", ignoreCase = true) &&
            data?.host.equals("auth", ignoreCase = true)
        ) {
            AppContainer.getInstance(this).authSyncManager.handleOAuthIntent(intent)
            return
        }
        val tab = intent.getStringExtra("open_tab") ?: return
        deepLink = DeepLink(tab, intent.getStringExtra("event_id"))
    }
}

@OptIn(FlowPreview::class)
@Composable
private fun MainRoot(
    container: AppContainer,
    deepLink: DeepLink?,
) {
    val colors = KnotTheme.colors
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val calendarVm: CalendarViewModel = viewModel(factory = CalendarViewModel.factory(ctx))

    // Keep desktop Glance widgets synced whenever events or knot logs change anywhere in the app.
    LaunchedEffect(container) {
        combine(
            container.knotRepository.observeAllEvents(),
            container.knotRepository.observeAllLogs(),
        ) { events, logs -> events to logs }
            .drop(1)
            .debounce(300)
            .collect {
                runCatching { WidgetUpdater.updateAllWidgets(ctx.applicationContext) }
            }
    }

    LaunchedEffect(deepLink?.nonce) {
        val link = deepLink ?: return@LaunchedEffect
        when (link.tab) {
            "calendar_month" -> {
                tab = 1
                calendarVm.openMonth(YearMonth.now(), link.eventId)
            }
            "calendar_week" -> {
                tab = 1
                calendarVm.selectMode(CalendarMode.WEEK)
            }
        }
    }

    val navContentHeight = 60.dp
    val barHeight = navContentHeight + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(modifier = Modifier.fillMaxSize().background(colors.bgPrimary)) {
        when (tab) {
            0 -> HomeScreen(contentBottomPadding = barHeight)
            1 -> CalendarScreen(contentBottomPadding = barHeight, viewModel = calendarVm)
            else -> ProfileScreen(modifier = Modifier.padding(bottom = barHeight))
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to ComposeColor.Transparent,
                            0.28f to colors.bgPrimary.copy(alpha = 0.88f),
                            0.65f to colors.bgPrimary.copy(alpha = 0.96f),
                            1.0f to colors.bgPrimary,
                        )
                    )
                )
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(navContentHeight)
                    .padding(top = 6.dp),
            ) {
                NavItem(
                    label = "首页",
                    icon = Icons.Outlined.Home,
                    selectedIcon = Icons.Rounded.Home,
                    selected = tab == 0,
                    onClick = { tab = 0 },
                )
                NavItem(
                    label = "日历",
                    icon = Icons.Outlined.CalendarMonth,
                    selectedIcon = Icons.Rounded.CalendarMonth,
                    selected = tab == 1,
                    onClick = { tab = 1 },
                )
                NavItem(
                    label = "我的",
                    icon = Icons.Outlined.PersonOutline,
                    selectedIcon = Icons.Rounded.Person,
                    selected = tab == 2,
                    onClick = { tab = 2 },
                )
            }
        }
    }
}

@Composable
private fun RowScope.NavItem(
    label: String,
    icon: ImageVector,
    selectedIcon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = KnotTheme.colors
    val tint = if (selected) colors.textPrimary else colors.textMuted
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = if (selected) selectedIcon else icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            style = KnotTheme.typography.caption,
            color = tint,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
