package com.wadhakkir.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.ui.graphics.vector.ImageVector

/** The five primary sections from the brief. */
enum class TopDestination(
    val route: String,
    val labelAr: String,
    val icon: ImageVector,
) {
    TODAY("today", "اليوم", Icons.Outlined.Home),
    WORSHIP("worship", "عبادتي", Icons.Outlined.LightMode),
    MY_TIME("mytime", "وقتي", Icons.Outlined.AccessTime),
    ZAD("zad", "زاد", Icons.Outlined.AutoStories),
    LIBRARY("library", "مكتبتي", Icons.Outlined.MenuBook),
}

object Routes {
    const val PURPOSE_SETUP = "purpose_setup"
}
