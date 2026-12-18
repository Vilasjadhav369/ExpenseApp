package com.example.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.domain.MoneyFormatter
import com.example.domain.MonthlyTrendPoint
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberBottom
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberStart
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.fill
import com.patrykandpatrick.vico.core.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.core.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.core.cartesian.data.columnSeries
import com.patrykandpatrick.vico.core.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.core.common.shape.CorneredShape

/**
 * 6-Month Spending Trend powered by Vico Compose Material 3.
 * Passes whole-rupee integer values (paise / 100L) to Vico strictly for visual charting.
 */
@Composable
fun SixMonthTrendChart(
    points: List<MonthlyTrendPoint>,
    modifier: Modifier = Modifier
) {
    val modelProducer = remember { CartesianChartModelProducer() }
    val primaryColor = MaterialTheme.colorScheme.primary

    LaunchedEffect(points) {
        if (points.isNotEmpty()) {
            val rupeeSeries = points.map { (it.spentPaise / 100L).coerceAtLeast(0L) }
            modelProducer.runTransaction {
                columnSeries {
                    series(rupeeSeries)
                }
            }
        }
    }

    val bottomFormatter = remember(points) {
        CartesianValueFormatter { _, value, _ ->
            val idx = value.toInt()
            points.getOrNull(idx)?.shortLabel ?: ""
        }
    }

    val startFormatter = remember {
        CartesianValueFormatter { _, value, _ ->
            val rupees = value.toLong()
            MoneyFormatter.formatCompactRupees(rupees * 100L)
        }
    }

    val columnComponent = rememberLineComponent(
        fill = fill(primaryColor),
        thickness = 20.dp,
        shape = CorneredShape.rounded(topLeftPercent = 30, topRightPercent = 30)
    )

    CartesianChartHost(
        chart = rememberCartesianChart(
            rememberColumnCartesianLayer(
                columnProvider = ColumnCartesianLayer.ColumnProvider.series(columnComponent)
            ),
            startAxis = VerticalAxis.rememberStart(
                valueFormatter = startFormatter
            ),
            bottomAxis = HorizontalAxis.rememberBottom(
                valueFormatter = bottomFormatter
            )
        ),
        modelProducer = modelProducer,
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
    )
}
