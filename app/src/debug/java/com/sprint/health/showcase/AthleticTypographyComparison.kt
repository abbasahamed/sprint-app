package com.sprint.health.showcase

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sprint.health.R
import com.sprint.health.ui.components.SprintPanel
import com.sprint.health.ui.components.SprintScreenContainer
import com.sprint.health.ui.components.SprintSectionHeader
import com.sprint.health.ui.theme.SprintTheme

@Composable
fun AthleticTypographyComparisonScreen() {
    val scrollState = rememberScrollState()
    SprintScreenContainer {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = SprintTheme.spacing.screenHorizontal)
                .padding(top = SprintTheme.spacing.space24, bottom = SprintTheme.spacing.space48),
            verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space20)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space4)) {
                Text(
                    text = "Typography Evolution",
                    style = SprintTheme.typography.screenTitle,
                    color = SprintTheme.colors.textPrimary
                )
                Text(
                    text = "SemiBold 600 → Bold 700 → ExtraBold 800 → Black 900",
                    style = SprintTheme.typography.supportingLabel,
                    color = SprintTheme.colors.brandAccent
                )
            }

            AthleticTypographyComparisonSection()
        }
    }
}

@Composable
fun AthleticTypographyComparisonSection() {
    val weights = listOf(
        Triple("SemiBold 600 (Legacy)", FontFamily(Font(R.font.inter_semibold, FontWeight.SemiBold)), FontWeight.SemiBold),
        Triple("Bold 700", FontFamily(Font(R.font.inter_bold, FontWeight.Bold)), FontWeight.Bold),
        Triple("ExtraBold 800", FontFamily(Font(R.font.inter_extrabold, FontWeight.ExtraBold)), FontWeight.ExtraBold),
        Triple("Black 900 (Sprint Target)", FontFamily(Font(R.font.inter_black, FontWeight.Black)), FontWeight.Black)
    )

    Column(verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space16)) {
        SprintSectionHeader("Hero Numerals (60sp, -1.0sp tracking)")
        weights.forEach { (label, family, weight) ->
            val style = TextStyle(
                fontFamily = family,
                fontWeight = weight,
                fontSize = 56.sp,
                lineHeight = 60.sp,
                letterSpacing = (-1.0).sp,
                fontFeatureSettings = "tnum"
            )
            SprintPanel(hero = weight == FontWeight.Black) {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space12)
                ) {
                    Text(
                        label,
                        style = SprintTheme.typography.supportingLabel,
                        color = if (weight == FontWeight.Black) SprintTheme.colors.brandAccent else SprintTheme.colors.textSecondary
                    )
                    listOf("4,412", "8,432", "10,000").forEach { num ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Text(
                                num,
                                style = style,
                                color = SprintTheme.colors.textPrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                "steps",
                                style = SprintTheme.typography.supportingLabel,
                                color = SprintTheme.colors.textSecondary,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        SprintSectionHeader("Health Metrics (38sp & 26sp)")
        weights.forEach { (label, family, weight) ->
            val largeStyle = TextStyle(
                fontFamily = family,
                fontWeight = weight,
                fontSize = 38.sp,
                lineHeight = 44.sp,
                letterSpacing = (-0.6).sp,
                fontFeatureSettings = "tnum"
            )
            SprintPanel {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space12)
                ) {
                    Text(
                        label,
                        style = SprintTheme.typography.supportingLabel,
                        color = if (weight == FontWeight.ExtraBold || weight == FontWeight.Black) SprintTheme.colors.brandAccent else SprintTheme.colors.textSecondary
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("58", style = largeStyle, color = SprintTheme.colors.categoryHeart, maxLines = 1, softWrap = false)
                            Text("bpm", style = SprintTheme.typography.supportingLabel, color = SprintTheme.colors.textSecondary, modifier = Modifier.padding(bottom = 6.dp))
                        }
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("7h 42m", style = largeStyle, color = SprintTheme.colors.categorySleep, maxLines = 1, softWrap = false)
                            Text("sleep", style = SprintTheme.typography.supportingLabel, color = SprintTheme.colors.textSecondary, modifier = Modifier.padding(bottom = 6.dp))
                        }
                    }
                }
            }
        }
    }
}

