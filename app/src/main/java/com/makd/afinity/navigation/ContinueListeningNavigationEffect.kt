package com.makd.afinity.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavController
import com.makd.afinity.player.ContinueListeningQueue

@Composable
fun ContinueListeningNavigationEffect(
    continueListeningQueue: ContinueListeningQueue,
    navController: NavController,
) {
    LaunchedEffect(continueListeningQueue, navController) {
        continueListeningQueue.advancedTo.collect { pending ->
            continueListeningQueue.finishAdvancing(pending.generation)
        }
    }
}
