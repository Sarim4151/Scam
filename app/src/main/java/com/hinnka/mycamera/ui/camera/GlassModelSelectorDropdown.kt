package com.hinnka.mycamera.ui.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Sleek frosted-glass viewfinder dropdown replacing the old Auto Scene pill.
 * Lets users switch Depth, Object ID, and Segmentation models directly over the live
 * preview with clear explanations of what each model does — zero trip to Settings needed.
 */
@Composable
fun GlassModelSelectorDropdown(
    visible: Boolean,
    accentColor: Color,
    depthLabel: String,
    objectIdLabel: String,
    segmentationLabel: String,
    universalDepthEnabled: Boolean,
    onCycleDepth: () -> Unit,
    onCycleObjectId: () -> Unit,
    onCycleSegmentation: () -> Unit,
    onToggleUniversalDepth: () -> Unit,
    onOpenModelCatalog: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
        exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 260.dp, max = 330.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xA60E1015))
                .border(0.9.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "AI Models",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Close ✕",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.14f), thickness = 0.6.dp)

            GlassModelRow(
                title = "Depth & 3D Normals",
                value = depthLabel,
                description = "Drives 3D surface normals, tight object wireframe mesh & portrait bokeh.",
                accentColor = accentColor,
                onClick = onCycleDepth,
            )
            GlassModelRow(
                title = "Object ID / Detector",
                value = objectIdLabel,
                description = "Detects people, mugs, pets & products to anchor Studio Lighting.",
                accentColor = accentColor,
                onClick = onCycleObjectId,
            )
            GlassModelRow(
                title = "Live Segmentation",
                value = segmentationLabel,
                description = "Cuts out foreground subjects & hair cleanly from the background.",
                accentColor = accentColor,
                onClick = onCycleSegmentation,
            )
            GlassModelRow(
                title = "Depth in All Modes & Video",
                value = if (universalDepthEnabled) "ON" else "OFF",
                description = "Runs the active depth model across Normal, Pro, Modes & Video.",
                accentColor = accentColor,
                onClick = onToggleUniversalDepth,
            )

            Spacer(modifier = Modifier.height(2.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.14f), thickness = 0.6.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentColor.copy(alpha = 0.18f))
                    .border(0.8.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenModelCatalog)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Download / Manage All Models (★ Best Tags) →",
                    color = accentColor,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun GlassModelRow(
    title: String,
    value: String,
    description: String,
    accentColor: Color,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.6.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "$value ↻",
                color = accentColor,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = description,
            color = Color.White.copy(alpha = 0.68f),
            fontSize = 9.5.sp,
            lineHeight = 12.sp,
        )
    }
}
