package com.planruler.feature.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.planruler.designsystem.theme.Space

/**
 * Short messages over a drawing. The stock snackbar is a Surface, which consumes every touch: a point
 * tapped under "Calibration saved" was lost. These messages have no button, so touches go to the drawing.
 */
@Composable
internal fun PassThroughMessages(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(state, modifier) { data ->
        Text(
            data.visuals.message,
            Modifier
                .padding(12.dp)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.inverseSurface, MaterialTheme.shapes.extraSmall)
                .padding(horizontal = Space.x4, vertical = Space.x3),
            color = MaterialTheme.colorScheme.inverseOnSurface,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
