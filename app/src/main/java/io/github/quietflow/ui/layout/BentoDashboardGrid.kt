package io.github.quietflow.ui.layout

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.quietflow.util.HapticHelper

private sealed interface BentoRowEntry {
    val stableKey: String

    data class Single(val placement: ModulePlacement) : BentoRowEntry {
        override val stableKey: String = "single_${placement.id.name}"
    }

    data class PairRow(
        val left: ModulePlacement,
        val right: ModulePlacement?,
    ) : BentoRowEntry {
        override val stableKey: String = if (right != null) {
            "pair_${left.id.name}_${right.id.name}"
        } else {
            "pair_${left.id.name}_empty"
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.bentoDashboardItems(
    tabIndex: Int,
    modules: List<ModulePlacement>,
    editMode: Boolean,
    isModuleAvailable: (DashboardModuleId) -> Boolean,
    onMoveModule: (DashboardModuleId, Int) -> Unit,
    onCycleSize: (DashboardModuleId) -> Unit,
    onToggleVisible: (DashboardModuleId) -> Unit,
    onTransferMediaTab: (() -> Unit)? = null,
    renderModule: @Composable (ModulePlacement) -> Unit,
) {
    val activeModules = modules.filter { it.visible && isModuleAvailable(it.id) }
    val hiddenModules = modules.filter { !it.visible && isModuleAvailable(it.id) }

    if (editMode) {
        item(key = "edit_hint_banner") {
            Text(
                text = "长按卡片或拖动手柄排序，点右上角切换尺寸",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .animateItem(
                        fadeInSpec = tween(160),
                        fadeOutSpec = tween(120),
                        placementSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    )
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
    }

    val rows = buildList {
        var idx = 0
        while (idx < activeModules.size) {
            val first = activeModules[idx]
            if (first.size.span == 1) {
                val second = activeModules.getOrNull(idx + 1)?.takeIf { it.size.span == 1 }
                add(BentoRowEntry.PairRow(first, second))
                idx += if (second != null) 2 else 1
            } else {
                add(BentoRowEntry.Single(first))
                idx += 1
            }
        }
    }

    rows.forEach { rowEntry ->
        when (rowEntry) {
            is BentoRowEntry.Single -> {
                val placement = rowEntry.placement
                val posIdx = activeModules.indexOfFirst { it.id == placement.id }
                item(key = rowEntry.stableKey) {
                    EditableModuleOverlayCard(
                        tabIndex = tabIndex,
                        placement = placement,
                        editMode = editMode,
                        canMoveUp = posIdx > 0,
                        canMoveDown = posIdx < activeModules.lastIndex,
                        onMoveModule = onMoveModule,
                        onCycleSize = onCycleSize,
                        onToggleVisible = onToggleVisible,
                        onTransferMediaTab = onTransferMediaTab,
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(
                                fadeInSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                fadeOutSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                placementSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            ),
                    ) {
                        renderModule(placement)
                    }
                }
            }

            is BentoRowEntry.PairRow -> {
                val left = rowEntry.left
                val right = rowEntry.right
                val leftIdx = activeModules.indexOfFirst { it.id == left.id }
                val rightIdx = right?.let { r -> activeModules.indexOfFirst { it.id == r.id } } ?: -1
                item(key = rowEntry.stableKey) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(
                                fadeInSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                fadeOutSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                placementSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        EditableModuleOverlayCard(
                            tabIndex = tabIndex,
                            placement = left,
                            editMode = editMode,
                            canMoveUp = leftIdx > 0,
                            canMoveDown = leftIdx < activeModules.lastIndex,
                            onMoveModule = onMoveModule,
                            onCycleSize = onCycleSize,
                            onToggleVisible = onToggleVisible,
                            onTransferMediaTab = onTransferMediaTab,
                            modifier = Modifier.weight(1f),
                        ) {
                            renderModule(left)
                        }
                        if (right != null) {
                            EditableModuleOverlayCard(
                                tabIndex = tabIndex,
                                placement = right,
                                editMode = editMode,
                                canMoveUp = rightIdx > 0,
                                canMoveDown = rightIdx < activeModules.lastIndex,
                                onMoveModule = onMoveModule,
                                onCycleSize = onCycleSize,
                                onToggleVisible = onToggleVisible,
                                onTransferMediaTab = onTransferMediaTab,
                                modifier = Modifier.weight(1f),
                            ) {
                                renderModule(right)
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    if (editMode && hiddenModules.isNotEmpty()) {
        item(key = "hidden_modules_tray") {
            val context = LocalContext.current
            val view = LocalView.current
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem(
                        fadeInSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        fadeOutSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        placementSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    ),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "可添加的模块",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        hiddenModules.forEach { hidden ->
                            AssistChip(
                                onClick = {
                                    HapticHelper.click(context, view)
                                    onToggleVisible(hidden.id)
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                label = { Text(hidden.id.title) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditableModuleOverlayCard(
    tabIndex: Int,
    placement: ModulePlacement,
    editMode: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveModule: (DashboardModuleId, Int) -> Unit,
    onCycleSize: (DashboardModuleId) -> Unit,
    onToggleVisible: (DashboardModuleId) -> Unit,
    onTransferMediaTab: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val latestCanUp by rememberUpdatedState(canMoveUp)
    val latestCanDown by rememberUpdatedState(canMoveDown)
    val latestOnMove by rememberUpdatedState(onMoveModule)

    var isDragging by remember { mutableStateOf(false) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    val scale by animateFloatAsState(
        targetValue = when {
            editMode && isDragging -> 1.03f
            editMode -> 0.965f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = 0.85f,
            stiffness = 420f,
        ),
        label = "editCardScale",
    )
    val animatedDragY by animateFloatAsState(
        targetValue = if (editMode && isDragging) dragOffsetY else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = if (isDragging) 1400f else 520f,
        ),
        label = "editCardDragY",
    )
    val elevation by animateDpAsState(
        targetValue = if (editMode && isDragging) 12.dp else 0.dp,
        animationSpec = spring(stiffness = 420f),
        label = "editCardElev",
    )

    val cardShape = RoundedCornerShape(26.dp)
    val swapThresholdPx = 88f

    // Keep content() inside the exact same Box node at all times so toggling editMode
    // never unmounts/remounts cards or receivers (zero hitch on Done).
    Box(
        modifier = modifier
            .zIndex(if (editMode && isDragging) 10f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = animatedDragY
                shadowElevation = elevation.toPx()
                shape = cardShape
            },
    ) {
        content()

        AnimatedVisibility(
            visible = editMode,
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.94f, animationSpec = tween(180)),
            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.94f, animationSpec = tween(140)),
            modifier = Modifier.matchParentSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Surface(
                    color = if (isDragging) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                    } else {
                        Color.Transparent
                    },
                    shape = cardShape,
                    border = BorderStroke(
                        width = if (isDragging) 2.dp else 1.25.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = if (isDragging) 0.9f else 0.42f),
                    ),
                    modifier = Modifier
                        .matchParentSize()
                        .pointerInput(placement.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    isDragging = true
                                    dragOffsetY = 0f
                                    HapticHelper.heavyClick(context, view)
                                },
                                onDragCancel = {
                                    isDragging = false
                                    dragOffsetY = 0f
                                },
                                onDragEnd = {
                                    isDragging = false
                                    dragOffsetY = 0f
                                },
                            ) { change, dragAmount ->
                                change.consume()
                                dragOffsetY = (dragOffsetY + dragAmount.y).coerceIn(-160f, 160f)
                                if (dragOffsetY > swapThresholdPx && latestCanDown) {
                                    dragOffsetY -= swapThresholdPx
                                    HapticHelper.tick(context, view)
                                    latestOnMove(placement.id, 1)
                                } else if (dragOffsetY < -swapThresholdPx && latestCanUp) {
                                    dragOffsetY += swapThresholdPx
                                    HapticHelper.tick(context, view)
                                    latestOnMove(placement.id, -1)
                                }
                            }
                        },
                ) {
                    Box(modifier = Modifier.fillMaxSize())
                }

                // Top-start minimal drag grip (immediate drag)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
                    shape = CircleShape,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .size(26.dp)
                        .pointerInput(placement.id) {
                            detectDragGestures(
                                onDragStart = {
                                    isDragging = true
                                    dragOffsetY = 0f
                                    HapticHelper.heavyClick(context, view)
                                },
                                onDragCancel = {
                                    isDragging = false
                                    dragOffsetY = 0f
                                },
                                onDragEnd = {
                                    isDragging = false
                                    dragOffsetY = 0f
                                },
                            ) { change, dragAmount ->
                                change.consume()
                                dragOffsetY = (dragOffsetY + dragAmount.y).coerceIn(-160f, 160f)
                                if (dragOffsetY > swapThresholdPx && latestCanDown) {
                                    dragOffsetY -= swapThresholdPx
                                    HapticHelper.tick(context, view)
                                    latestOnMove(placement.id, 1)
                                } else if (dragOffsetY < -swapThresholdPx && latestCanUp) {
                                    dragOffsetY += swapThresholdPx
                                    HapticHelper.tick(context, view)
                                    latestOnMove(placement.id, -1)
                                }
                            }
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.DragHandle,
                            contentDescription = "拖动排序",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }

                // Top-end compact floating pill: [Size] [Tab-transfer?] [Hide]
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(50),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (placement.id.supportedSizes.size > 1) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable {
                                        HapticHelper.click(context, view)
                                        onCycleSize(placement.id)
                                    },
                            ) {
                                Text(
                                    text = placement.size.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }

                        if (placement.id == DashboardModuleId.MEDIA_CONTROL && onTransferMediaTab != null) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        HapticHelper.click(context, view)
                                        onTransferMediaTab()
                                    },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = if (tabIndex == 0) "移至设备页" else "移至音频页",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .clickable {
                                    HapticHelper.tick(context, view)
                                    onToggleVisible(placement.id)
                                },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "隐藏",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
