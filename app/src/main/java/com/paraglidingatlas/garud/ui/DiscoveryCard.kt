package com.paraglidingatlas.garud.ui

import androidx.compose.runtime.Composable

// G1, builder B: the "New for you" card under the home grid and the green "New" marks. Lead pre-work stubs.

/** Home, under the grid: at most one introduction. Never in "At launch", never in demo mode, never while recording. */
@Composable
fun DiscoveryCard(moment: Moment, demo: Boolean, onScreen: (Screen) -> Unit) {}

/** Home: the "New" mark for a tile ([BentoGrid]'s badge), or null. */
@Composable
fun rememberDiscoveryBadges(moment: Moment, demo: Boolean): (TileId) -> String? = { null }
