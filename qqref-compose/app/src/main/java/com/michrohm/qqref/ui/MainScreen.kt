package com.michrohm.qqref.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController

sealed class Screen(val route: String, val title: String, val icon: ImageVector) {
    object Surah : Screen("surah", "Al-Qur'an", Icons.Default.Book)
    object Root : Screen("root", "Kata Dasar", Icons.Default.Search)
    object Asma : Screen("asma", "Asmaul Husna", Icons.Default.AutoAwesome)
    object Bookmark : Screen("bookmark", "Bookmark", Icons.Default.Bookmark)
}

@Composable
fun MainScreen(
    quranViewModel: QuranViewModel = viewModel(),
    rootViewModel: RootViewModel = viewModel(),
    asmaViewModel: AsmaViewModel = viewModel()
) {
    val navController = rememberNavController()
    val navigateToSurahEvent by quranViewModel.navigateToSurahEvent.collectAsState()

    LaunchedEffect(navigateToSurahEvent) {
        if (navigateToSurahEvent) {
            navController.navigate(Screen.Surah.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
            quranViewModel.onSurahNavigated()
        }
    }

    val screens = listOf(
        Screen.Surah,
        Screen.Root,
        Screen.Asma,
        Screen.Bookmark
    )

    Scaffold(
        bottomBar = {
            NavigationBar {
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = navBackStackEntry?.destination?.route

                screens.forEach { screen ->
                    NavigationBarItem(
                        icon = { Icon(screen.icon, contentDescription = screen.title) },
                        label = { Text(screen.title) },
                        selected = currentRoute == screen.route,
                        onClick = {
                            if (currentRoute != screen.route) {
                                navController.navigate(screen.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Surah.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Screen.Surah.route) {
                SurahScreen(
                    viewModel = quranViewModel,
                    onGoToRoot = { root ->
                        rootViewModel.search(root)
                        navController.navigate(Screen.Root.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }

            composable(Screen.Root.route) {
                RootScreen(
                    viewModel = rootViewModel,
                    onNavigateToAyah = { surahId, ayahNumber, wordId ->
                        quranViewModel.openAyahTarget(surahId, ayahNumber, wordId, isPerKata = true)
                    }
                )
            }

            composable(Screen.Asma.route) {
                AsmaScreen(viewModel = asmaViewModel)
            }

            composable(Screen.Bookmark.route) {
                BookmarkScreen(
                    viewModel = quranViewModel,
                    onNavigateToAyah = { surahId, ayahNumber ->
                        quranViewModel.openAyahTarget(surahId, ayahNumber, isPerKata = false)
                    }
                )
            }
        }
    }
}
