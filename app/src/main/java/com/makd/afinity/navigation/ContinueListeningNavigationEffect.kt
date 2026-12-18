package com.makd.afinity.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.makd.afinity.player.ContinueListeningQueue

@Composable
fun ContinueListeningNavigationEffect(
    continueListeningQueue: ContinueListeningQueue,
    navigator: Navigator,
) {
    LaunchedEffect(continueListeningQueue, navigator) {
        continueListeningQueue.advancedTo.collect { pending ->
            continueListeningQueue.finishAdvancing(pending.generation)
        }
    }
}
