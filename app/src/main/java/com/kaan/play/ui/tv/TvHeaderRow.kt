package com.kaan.play.ui.tv

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

/**
 * Canlı TV başlık satırı. Yer yetiyorsa başlık solda, düğmeler sağda (eski Row + weight düzeniyle aynı);
 * yetmiyorsa ([TvScreenRules.headerStacked]) düğmeler başlığın altında, sağa yaslı ayrı satıra iner.
 * Düğmeler önce ölçülür; başlık kalan genişliği alır, böylece hiçbir koşulda harf harf dizilmez.
 */
@Composable
internal fun TvHeaderRow(
    modifier: Modifier = Modifier,
    title: @Composable () -> Unit,
    actions: @Composable () -> Unit,
) {
    Layout(content = { Box { title() }; Box { actions() } }, modifier = modifier) { measurables, constraints ->
        val maxWidth = constraints.maxWidth
        val titleMeasurable = measurables[0]
        val actions = measurables[1].measure(Constraints(maxWidth = maxWidth))
        val stacked = TvScreenRules.headerStacked(
            availableWidth = maxWidth,
            actionsWidth = actions.width,
            titleNaturalWidth = titleMeasurable.maxIntrinsicWidth(Constraints.Infinity),
            minTitleWidth = TvScreenRules.HEADER_MIN_TITLE_DP.dp.roundToPx(),
        )
        if (!stacked) {
            val title = titleMeasurable.measure(Constraints.fixedWidth(maxWidth - actions.width))
            val height = maxOf(title.height, actions.height)
            layout(maxWidth, height) {
                title.place(0, (height - title.height) / 2)
                actions.place(maxWidth - actions.width, (height - actions.height) / 2)
            }
        } else {
            val title = titleMeasurable.measure(Constraints.fixedWidth(maxWidth))
            val gap = 8.dp.roundToPx()
            layout(maxWidth, title.height + gap + actions.height) {
                title.place(0, 0)
                actions.place(maxWidth - actions.width, title.height + gap)
            }
        }
    }
}
