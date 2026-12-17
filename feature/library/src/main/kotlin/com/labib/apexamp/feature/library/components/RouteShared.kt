@file:OptIn(ExperimentalSharedTransitionApi::class)

package com.labib.apexamp.feature.library.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

/** Lets a cover in one library screen morph into the matching cover on the next one. */
class RouteShared(
  val transitionScope: SharedTransitionScope,
  val visibilityScope: AnimatedVisibilityScope,
)

val LocalRouteShared = staticCompositionLocalOf<RouteShared?> { null }

@Composable
fun Modifier.routeCover(key: String): Modifier {
  val shared = LocalRouteShared.current ?: return this
  return with(shared.transitionScope) {
    this@routeCover.sharedBounds(
      sharedContentState = rememberSharedContentState(key = "route_$key"),
      animatedVisibilityScope = shared.visibilityScope,
      boundsTransform = { _, _ -> tween(300, easing = FastOutSlowInEasing) },
    )
  }
}
