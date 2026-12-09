package com.pausely.app.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector

/** عنصر في البار السفلي: أيقونة + تسمية. */
@Immutable
data class BottomDestination(val labelRes: Int, val icon: ImageVector)
