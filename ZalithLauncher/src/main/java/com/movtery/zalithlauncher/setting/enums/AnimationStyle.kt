/*
 * Plag Launcher - unofficial modified version of Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors (Zalith Launcher 2)
 * Modifications Copyright (C) 2026 Plag Launcher contributors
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

package com.movtery.zalithlauncher.setting.enums

import com.movtery.zalithlauncher.R

/**
 * Plag Launcher: how the items of a screen show up when the screen opens
 * (Settings > Launcher > Animations). [durationScale] makes the styles that need time to be seen
 * (bounce, jelly...) last longer than the plain slide.
 */
enum class AnimationStyle(val textRes: Int, val durationScale: Float) {
    /** The original slide + fade of Zalith Launcher 2 */
    DEFAULT(R.string.plag_anim_style_default, 1f),

    /** Pops up like a soap bubble: grows with a little overshoot, floats up and wobbles to the sides */
    BUBBLES(R.string.plag_anim_style_bubbles, 1.8f),

    /** Falls from above and bounces on the floor */
    BOUNCE(R.string.plag_anim_style_bounce, 2.4f),

    /** Comes forward: grows a bit while rising */
    FRONT(R.string.plag_anim_style_front, 1.3f),

    /** Steps back: starts a bit big and settles while going down */
    BACK(R.string.plag_anim_style_back, 1.3f),

    /** Comes from far behind, tilted like it was standing up */
    FROM_BEHIND(R.string.plag_anim_style_from_behind, 1.5f),

    /** Flies from the screen into its place, tilted like it was coming from the player */
    FROM_FRONT(R.string.plag_anim_style_from_front, 1.5f),

    /** Starts blurred and gets sharp */
    BLUR(R.string.plag_anim_style_blur, 1.4f),

    /** Squashes and stretches like a jelly until it stops */
    JELLY(R.string.plag_anim_style_jelly, 2.4f),

    /** Turns around like a card */
    FLIP(R.string.plag_anim_style_flip, 1.6f)
}
