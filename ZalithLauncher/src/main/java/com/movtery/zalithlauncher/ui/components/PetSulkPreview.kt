/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.movtery.petlib.ArmModel
import com.movtery.petlib.PetAnimation
import com.movtery.petlib.PetTapReaction
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.ui.theme.NorxTokens
import com.movtery.zalithlauncher.ui.theme.norxCardBorder
import com.movtery.zalithlauncher.ui.theme.norxPanelColor
import com.movtery.zalithlauncher.ui.theme.onCardColor
import kotlinx.coroutines.delay
import kotlin.math.PI

/** 生气动画持续时长，到点自动消气 */
private const val SulkDurationMs = 2400L

/**
 * 带“生气”反应的 3D 皮肤预览
 *
 * 点按命中模型后：抖一下、转身背对玩家、切到走路动画并冒出气泡文本，
 * [SulkDurationMs] 后自动恢复。
 */
@Composable
fun PetSulkPreview(
    modifier: Modifier = Modifier,
    skin: ByteArray? = null,
    cape: ByteArray? = null,
    arm: ArmModel? = null,
    yaw: Float = 0f,
    idleAnimation: PetAnimation = PetAnimation.Idle,
    animationSpeed: Float = 1f,
    dragYaw: Boolean = false,
    gazeEnabled: Boolean = true
) {
    var sulkCount by remember { mutableIntStateOf(0) }
    var sulking by remember { mutableStateOf(false) }

    LaunchedEffect(sulkCount) {
        if (sulkCount == 0) return@LaunchedEffect
        sulking = true
        delay(SulkDurationMs)
        sulking = false
    }

    val sulkLines = listOf(
        stringResource(R.string.skin_sulk_1),
        stringResource(R.string.skin_sulk_2),
        stringResource(R.string.skin_sulk_3),
        stringResource(R.string.skin_sulk_4)
    )
    val sulkLine = sulkLines[(sulkCount - 1).mod(sulkLines.size)]

    // 生气时把背转过去，等气消了再转回来
    val animatedYaw by animateFloatAsState(
        targetValue = if (sulking) yaw + PI.toFloat() else yaw,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "PetSulkYaw"
    )

    val shake = remember { Animatable(0f) }
    LaunchedEffect(sulkCount) {
        if (sulkCount == 0) return@LaunchedEffect
        shake.snapTo(0f)
        shake.animateTo(
            targetValue = 0f,
            animationSpec = keyframes {
                durationMillis = 420
                -12f at 70
                12f at 150
                -7f at 230
                4f at 310
            }
        )
    }

    Box(modifier = modifier) {
        PetModelView(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = shake.value },
            skin = skin,
            cape = cape,
            arm = arm,
            yaw = animatedYaw,
            animation = if (sulking) PetAnimation.Walking else idleAnimation,
            animationSpeed = if (sulking) animationSpeed * 1.6f else animationSpeed,
            tapReaction = PetTapReaction.Interact,
            dragYaw = dragYaw,
            gazeEnabled = gazeEnabled,
            onTap = { sulkCount++ }
        )

        AnimatedVisibility(
            visible = sulking,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp),
            enter = fadeIn(animationSpec = tween(160)) +
                scaleIn(
                    animationSpec = spring(
                        dampingRatio = 0.6f,
                        stiffness = Spring.StiffnessMedium
                    ),
                    initialScale = 0.7f
                ),
            exit = fadeOut(animationSpec = tween(180))
        ) {
            Surface(
                shape = RoundedCornerShape(NorxTokens.ChipCorner),
                color = norxPanelColor(elevated = true),
                contentColor = onCardColor(),
                border = norxCardBorder()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "\uD83D\uDE24",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = sulkLine,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 2
                    )
                }
            }
        }
    }
}
