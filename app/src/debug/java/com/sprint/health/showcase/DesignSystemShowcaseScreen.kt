package com.sprint.health.showcase

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sprint.health.ui.components.SprintDivider
import com.sprint.health.ui.components.SprintScreenContainer
import com.sprint.health.ui.components.SprintSectionHeader
import com.sprint.health.ui.components.SprintSurface
import com.sprint.health.ui.theme.SprintTheme

/**
 * Debug-only showcase screen for inspecting Sprint's native design tokens.
 * Displays real colors, typography, tabular numbers, spacing, shapes, and category accents.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesignSystemShowcaseScreen() {
    val scrollState = rememberScrollState()

    SprintScreenContainer {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = SprintTheme.spacing.screenHorizontal)
                .padding(top = SprintTheme.spacing.space24, bottom = SprintTheme.spacing.space48)
        ) {
            // 1. Heading
            Text(
                text = "Sprint Design System",
                style = SprintTheme.typography.screenTitle,
                color = SprintTheme.colors.textPrimary
            )
            Spacer(modifier = Modifier.height(SprintTheme.spacing.space4))
            Text(
                text = "Apple × Motorsport Native Tokens [Debug Showcase]",
                style = SprintTheme.typography.supportingLabel,
                color = SprintTheme.colors.textActionAccent
            )

            Spacer(modifier = Modifier.height(SprintTheme.spacing.sectionSpacing))

            // 0. Athletic Typography Evolution
            AthleticTypographyComparisonSection()

            Spacer(modifier = Modifier.height(SprintTheme.spacing.sectionSpacing))

            // 2. Inter Typography Samples
            SprintSectionHeader(title = "1. Inter Interface Typography")
            Spacer(modifier = Modifier.height(SprintTheme.spacing.space12))
            SprintSurface {
                Column(verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space12)) {
                    TypographySampleRow("screenTitle (34sp ExtraBold)", "Sprint Today", SprintTheme.typography.screenTitle)
                    SprintDivider()
                    TypographySampleRow("sectionHeading (22sp Bold)", "Health Highlights", SprintTheme.typography.sectionHeading)
                    SprintDivider()
                    TypographySampleRow("componentTitle (16sp SemiBold)", "Resting Heart Rate", SprintTheme.typography.componentTitle)
                    SprintDivider()
                    TypographySampleRow("body (15sp Regular)", "Your daily movement goal is calibrated for recovery.", SprintTheme.typography.body)
                    SprintDivider()
                    TypographySampleRow("button (15sp Bold)", "Log Hydration", SprintTheme.typography.button)
                    SprintDivider()
                    TypographySampleRow("supportingLabel (13sp Medium)", "Updated 4 minutes ago", SprintTheme.typography.supportingLabel)
                    SprintDivider()
                    TypographySampleRow("caption (11sp Medium)", "ESTIMATED METRIC", SprintTheme.typography.caption)
                }
            }

            Spacer(modifier = Modifier.height(SprintTheme.spacing.sectionSpacing))

            // 3. Health Metric Typography Samples
            SprintSectionHeader(title = "2. Metric Typography (Inter tnum)")
            Spacer(modifier = Modifier.height(SprintTheme.spacing.space12))
            SprintSurface {
                Column(verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space16)) {
                    Column {
                        Text(
                            text = "heroActivityNumber (60sp Black)",
                            style = SprintTheme.typography.caption,
                            color = SprintTheme.colors.textSecondary
                        )
                        FlowRow() {
                            Text(
                                text = "8,432",
                                style = SprintTheme.typography.heroActivityNumber,
                                color = SprintTheme.colors.textPrimary
                            )
                            Spacer(modifier = Modifier.width(SprintTheme.spacing.space8))
                            Text(
                                text = "steps",
                                style = SprintTheme.typography.supportingLabel,
                                color = SprintTheme.colors.textSecondary,
                                modifier = Modifier.padding(bottom = 10.dp)
                            )
                        }
                    }

                    SprintDivider()

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "largeMetric (38sp ExtraBold)",
                                style = SprintTheme.typography.caption,
                                color = SprintTheme.colors.textSecondary
                            )
                            FlowRow() {
                                Text(
                                    text = "62",
                                    style = SprintTheme.typography.largeMetric,
                                    color = SprintTheme.colors.categoryHeart
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "bpm",
                                    style = SprintTheme.typography.caption,
                                    color = SprintTheme.colors.textSecondary,
                                    modifier = Modifier.padding(bottom = 6.dp)
                                )
                            }
                        }

                        Column {
                            Text(
                                text = "secondaryMetric (26sp Bold)",
                                style = SprintTheme.typography.caption,
                                color = SprintTheme.colors.textSecondary
                            )
                            FlowRow() {
                                Text(
                                    text = "420",
                                    style = SprintTheme.typography.secondaryMetric,
                                    color = SprintTheme.colors.textPrimary
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "kcal",
                                    style = SprintTheme.typography.caption,
                                    color = SprintTheme.colors.textSecondary,
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(SprintTheme.spacing.sectionSpacing))

            // 4. Tabular Numeral Alignment Test
            SprintSectionHeader(title = "3. Tabular Numeral Alignment (tnum)")
            Spacer(modifier = Modifier.height(SprintTheme.spacing.space12))
            SprintSurface {
                Column(verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space8)) {
                    Text(
                        text = "Monospace digit alignment eliminates layout jitter during real-time tracking:",
                        style = SprintTheme.typography.body,
                        color = SprintTheme.colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(SprintTheme.spacing.space4))
                    Text(
                        text = "88,888 STEPS  100%  12:34:56",
                        style = SprintTheme.typography.secondaryMetric,
                        color = SprintTheme.colors.textPrimary
                    )
                    Text(
                        text = "11,111 STEPS  011%  01:11:11",
                        style = SprintTheme.typography.secondaryMetric,
                        color = SprintTheme.colors.textPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(SprintTheme.spacing.sectionSpacing))

            // 5. Barlow Condensed Athletic Workout Timer
            SprintSectionHeader(title = "4. Athletic Telemetry (Barlow Condensed)")
            Spacer(modifier = Modifier.height(SprintTheme.spacing.space12))
            SprintSurface(
                backgroundColor = SprintTheme.colors.surfaceElevated
            ) {
                Column {
                    Text(
                        text = "WORKOUT HUD ELAPSED TIMER (76sp Bold)",
                        style = SprintTheme.typography.caption,
                        color = SprintTheme.colors.textActionAccent
                    )
                    Spacer(modifier = Modifier.height(SprintTheme.spacing.space4))
                    Text(
                        text = "01:24:35.8",
                        style = SprintTheme.typography.workoutTimer,
                        color = SprintTheme.colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(SprintTheme.spacing.space8))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "PACE: 4'32\" /km",
                            style = SprintTheme.typography.button.copy(
                                fontFamily = com.sprint.health.ui.theme.BarlowCondensedFontFamily,
                                fontSize = 18.sp
                            ),
                            color = SprintTheme.colors.textSecondary
                        )
                        Text(
                            text = "HEART: 158 BPM",
                            style = SprintTheme.typography.button.copy(
                                fontFamily = com.sprint.health.ui.theme.BarlowCondensedFontFamily,
                                fontSize = 18.sp
                            ),
                            color = SprintTheme.colors.categoryHeart
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(SprintTheme.spacing.sectionSpacing))

            // 6. Semantic Color Palette Swatches
            SprintSectionHeader(title = "5. Semantic Surfaces & Neutrals")
            Spacer(modifier = Modifier.height(SprintTheme.spacing.space12))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space12),
                verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space12)
            ) {
                ColorSwatch("Background", SprintTheme.colors.background)
                ColorSwatch("Surface", SprintTheme.colors.surface)
                ColorSwatch("Elevated", SprintTheme.colors.surfaceElevated)
                ColorSwatch("Brand Accent", SprintTheme.colors.brandAccent)
                ColorSwatch("Progress Accent", SprintTheme.colors.progressAccent)
                ColorSwatch("Divider", SprintTheme.colors.divider)
            }

            Spacer(modifier = Modifier.height(SprintTheme.spacing.sectionSpacing))

            // 7. Health Category Accent Swatches
            SprintSectionHeader(title = "6. Health Category Accents")
            Spacer(modifier = Modifier.height(SprintTheme.spacing.space12))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space12),
                verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space12)
            ) {
                ColorSwatch("Activity", SprintTheme.colors.categoryActivity)
                ColorSwatch("Sleep", SprintTheme.colors.categorySleep)
                ColorSwatch("Heart", SprintTheme.colors.categoryHeart)
                ColorSwatch("Hydration", SprintTheme.colors.categoryHydration)
                ColorSwatch("Nutrition", SprintTheme.colors.categoryNutrition)
                ColorSwatch("Recovery", SprintTheme.colors.categoryRecovery)
            }

            Spacer(modifier = Modifier.height(SprintTheme.spacing.sectionSpacing))

            // 8. Reusable Shapes Hierarchy
            SprintSectionHeader(title = "7. Shape Geometry Hierarchy")
            Spacer(modifier = Modifier.height(SprintTheme.spacing.space12))
            Column(verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space12)) {
                ShapeDisplayCard("Hero Panel (24dp)", SprintTheme.shapes.panelHero)
                ShapeDisplayCard("Standard Panel (20dp)", SprintTheme.shapes.panelStandard)
                ShapeDisplayCard("Primary Button (16dp)", SprintTheme.shapes.button)
                ShapeDisplayCard("Small Control (10dp)", SprintTheme.shapes.controlSmall)
                ShapeDisplayCard("Pill / Circular", CircleShape)
            }

            Spacer(modifier = Modifier.height(SprintTheme.spacing.sectionSpacing))

            // 9. Standard 48dp Touch Target Sample
            SprintSectionHeader(title = "8. Touch Target Compliance (≥ 48dp)")
            Spacer(modifier = Modifier.height(SprintTheme.spacing.space12))
            SprintSurface {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Interactive Action Target",
                        style = SprintTheme.typography.body,
                        color = SprintTheme.colors.textPrimary
                    )

                    Box(
                        modifier = Modifier
                            .heightIn(min = SprintTheme.spacing.minimumTouchTarget)
                            .padding(horizontal = 12.dp)
                            .clip(SprintTheme.shapes.button)
                            .background(SprintTheme.colors.brandAccent),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "48dp Tap",
                            style = SprintTheme.typography.button,
                            color = SprintTheme.colors.onBrandAccent
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TypographySampleRow(
    label: String,
    sampleText: String,
    style: androidx.compose.ui.text.TextStyle
) {
    Column {
        Text(
            text = label,
            style = SprintTheme.typography.caption,
            color = SprintTheme.colors.textSecondary
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = sampleText,
            style = style,
            color = SprintTheme.colors.textPrimary
        )
    }
}

@Composable
private fun ColorSwatch(
    name: String,
    color: Color
) {
    Box(
        modifier = Modifier
            .width(112.dp)
            .heightIn(min = 72.dp)
            .clip(SprintTheme.shapes.controlSmall)
            .background(SprintTheme.colors.surfaceElevated)
            .border(1.dp, SprintTheme.colors.divider, SprintTheme.shapes.controlSmall)
            .padding(8.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(0.5.dp, Color.White.copy(alpha = 0.2f), CircleShape)
            )
            Text(
                text = name,
                style = SprintTheme.typography.caption,
                color = SprintTheme.colors.textPrimary
            )
        }
    }
}

@Composable
private fun ShapeDisplayCard(
    name: String,
    shape: Shape
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(shape)
            .background(SprintTheme.colors.surfaceElevated)
            .border(1.dp, SprintTheme.colors.divider, shape)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = name,
            style = SprintTheme.typography.bodyMedium,
            color = SprintTheme.colors.textPrimary
        )
    }
}

@Preview(name = "Dark Showcase", showBackground = true)
@Composable
private fun DesignSystemShowcaseDarkPreview() {
    SprintTheme(darkTheme = true) {
        DesignSystemShowcaseScreen()
    }
}

@Preview(name = "Light Showcase", showBackground = true)
@Composable
private fun DesignSystemShowcaseLightPreview() {
    SprintTheme(darkTheme = false) {
        DesignSystemShowcaseScreen()
    }
}
