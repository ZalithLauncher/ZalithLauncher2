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

package com.movtery.zalithlauncher.setting

import android.os.Build
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.materialkolor.PaletteStyle
import com.movtery.layer_controller.utils.snap.SnapMode
import com.movtery.zalithlauncher.BuildKeys
import com.movtery.zalithlauncher.game.download.addon.platform.Platform
import com.movtery.zalithlauncher.game.path.GamePathManager
import com.movtery.zalithlauncher.game.version.installed.GraphicsApi
import com.movtery.zalithlauncher.setting.enums.ActionMenuSide
import com.movtery.zalithlauncher.setting.enums.AnimationStyle
import com.movtery.zalithlauncher.setting.enums.AppLanguage
import com.movtery.zalithlauncher.setting.enums.BackgroundBlur
import com.movtery.zalithlauncher.setting.enums.DarkMode
import com.movtery.zalithlauncher.setting.enums.FpsDisplayMode
import com.movtery.zalithlauncher.setting.enums.LoadingTheme
import com.movtery.zalithlauncher.setting.enums.GamepadInputMode
import com.movtery.zalithlauncher.setting.enums.GestureActionType
import com.movtery.zalithlauncher.setting.enums.MirrorSourceType
import com.movtery.zalithlauncher.setting.enums.MouseControlMode
import com.movtery.zalithlauncher.setting.enums.MouseTouchBlockMode
import com.movtery.zalithlauncher.setting.enums.OptimizationMode
import com.movtery.zalithlauncher.setting.enums.ResolutionRule
import com.movtery.zalithlauncher.ui.control.HotbarRule
import com.movtery.zalithlauncher.ui.control.gamepad.JoystickMode
import com.movtery.zalithlauncher.ui.control.mouse.CENTER_HOTSPOT
import com.movtery.zalithlauncher.ui.control.mouse.CursorHotspot
import com.movtery.zalithlauncher.ui.control.mouse.LEFT_TOP_HOTSPOT
import com.movtery.zalithlauncher.tokito.Brand
import com.movtery.zalithlauncher.ui.theme.ColorThemeType
import com.movtery.zalithlauncher.ui.theme.GlassMode
import com.movtery.zalithlauncher.ui.theme.LauncherStyle


object AllSettings : SettingsRegistry() {
    //Renderer
    /**
     * 全局渲染器
     */
    val renderer = stringSetting("renderer", "")

    /**
     * 为渲染器插件叠加 SFPEW 兼容层
     */
    val sfpewPluginLayer = boolSetting("sfpewPluginLayer", false)

    /**
     * SFPEW 宽松上下文模式
     */
    val sfpewRelaxedContext = boolSetting("sfpewRelaxedContext", false)

    /**
     * Vulkan 驱动器
     */
    val vulkanDriver = stringSetting("vulkanDriver", "default turnip")

    /**
     * 图形 API（Minecraft 26.2+）
     */
    val graphicsApi = enumSetting("graphicsApi", GraphicsApi.DEFAULT_OPENGL)

    /**
     * 分辨率
     */
    val resolutionRatio = intSetting("resolutionRatio", 100, 25..300)

    /**
     * 分辨率规则
     */
    val resolutionRule = enumSetting("resolutionRule", ResolutionRule.PERCENTAGE)

    /**
     * 自定义分辨率宽度，0 表示尚未初始化
     */
    val customResolutionWidth = intSetting("customResolutionWidth", 0)

    /**
     * 自定义分辨率高度，0 表示尚未初始化
     */
    val customResolutionHeight = intSetting("customResolutionHeight", 0)

    /**
     * 游戏页面全屏化
     */
    val gameFullScreen = boolSetting("gameFullScreen", true)

    /**
     * 持续性能模式
     */
    val sustainedPerformance = boolSetting("sustainedPerformance", false)

    /**
     * 游戏运行时请求系统切换到同分辨率最高刷新率档位（关闭则回落系统自适应刷新）
     */
    val requestMaxRefreshRate = boolSetting("requestMaxRefreshRate", true)

    /**
     * 使用系统的 Vulkan 驱动
     */
    val zinkPreferSystemDriver = boolSetting("zinkPreferSystemDriver", false)

    /**
     * 启用着色器日志输出
     */
    val dumpShaders = boolSetting("dumpShaders", false)

    //Game
    /**
     * 版本隔离
     */
    val versionIsolation = boolSetting("versionIsolation", true)

    /**
     * 不检查游戏完整性
     */
    val skipGameIntegrityCheck = boolSetting("skipGameIntegrityCheck", false)

    /**
     * 版本自定义信息
     */
    val versionCustomInfo = stringSetting("versionCustomInfo", "${BuildKeys.LAUNCHER_IDENTIFIER}[zl_version]")

    /**
     * 启动器的Java环境
     */
    val javaRuntime = stringSetting("javaRuntime", "")

    /**
     * 自动选择Java环境
     */
    val autoPickJavaRuntime = boolSetting("autoPickJavaRuntime", true)

    /**
     * 游戏内存分配大小
     */
    val ramAllocation = intSetting("ramAllocation", null, min = 256)

    /**
     * 自定义Jvm启动参数
     */
    val jvmArgs = stringSetting("jvmArgs", "")

    /**
     * 已禁用的原生库插件列表
     */
    val disableNativeLibPlugins = stringListSetting("nativeLibPlugins", emptyList())

    /**
     * 启动游戏时自动展示日志，直到游戏开始渲染
     */
    val showLogAutomatic = boolSetting("showLogAutomatic", false)

    /**
     * 日志字体大小
     */
    val logTextSize = intSetting("logTextSize", 15, 5..20)

    /**
     * 日志缓冲区刷新时间
     */
    val logBufferFlushInterval = intSetting("logBufferFlushInterval", 200, 100..1000)

    //Control
    /**
     * 实体鼠标控制
     */
    val physicalMouseMode = boolSetting("physicalMouseMode", true)

    /**
     * 按键键值，按下按键呼出输入法
     */
    val physicalKeyImeCode = intSetting("physicalKeyImeCode", null)

    /**
     * 隐藏虚拟鼠标
     */
    val hideMouse = boolSetting("hideMouse", false)

    /**
     * 虚拟鼠标大小（Dp）
     */
    val mouseSize = intSetting("mouseSize", 24, 5..50)

    /**
     * 虚拟鼠标箭头热点坐标
     */
    val arrowMouseHotspot = parcelableSetting("arrowMouseHotspot", LEFT_TOP_HOTSPOT)

    /**
     * 虚拟鼠标链接选择热点坐标
     */
    val linkMouseHotspot = parcelableSetting("linkMouseHotspot", CursorHotspot(xPercent = 23, yPercent = 0))

    /**
     * 虚拟鼠标输入选择热点坐标
     */
    val iBeamMouseHotspot = parcelableSetting("iBeamMouseHotspot", CENTER_HOTSPOT)

    /**
     * 虚拟鼠标十字热点坐标
     */
    val crossHairMouseHotspot = parcelableSetting("crossHairMouseHotspot", CENTER_HOTSPOT)

    /**
     * 虚拟鼠标调整大小（上下）热点坐标
     */
    val resizeNSMouseHotspot = parcelableSetting("resizeNSMouseHotspot", CENTER_HOTSPOT)

    /**
     * 虚拟鼠标调整大小（左右）热点坐标
     */
    val resizeEWMouseHotspot = parcelableSetting("resizeEWMouseHotspot", CENTER_HOTSPOT)

    /**
     * 虚拟鼠标调整大小（全部方向）热点坐标
     */
    val resizeAllMouseHotspot = parcelableSetting("resizeAllMouseHotspot", CENTER_HOTSPOT)

    /**
     * 虚拟鼠标禁止/无效操作热点坐标
     */
    val notAllowedMouseHotspot = parcelableSetting("notAllowedMouseHotspot", CENTER_HOTSPOT)

    /**
     * 虚拟鼠标灵敏度
     */
    val cursorSensitivity = intSetting("cursorSensitivity", 100, 25..300)

    /**
     * 被抓获指针移动灵敏度
     */
    val mouseCaptureSensitivity = intSetting("mouseCaptureSensitivity", 100, 25..300)

    /**
     * 虚拟鼠标控制模式
     */
    val mouseControlMode = enumSetting("mouseControlMode", MouseControlMode.SLIDE)

    /**
     * 阻止半屏触摸虚拟鼠标
     */
    val mouseTouchBlockMode = enumSetting("mouseTouchBlockMode", MouseTouchBlockMode.NONE)

    /**
     * 鼠标控制长按延迟
     */
    val mouseLongPressDelay = intSetting("mouseLongPressDelay", 300, 100..1000)

    /**
     * 是否开启虚拟鼠标点击操作
     */
    val enableMouseClick = boolSetting("enableMouseClick", true)

    /**
     * 是否启用手柄控制
     */
    val gamepadControl = boolSetting("gamepadControl", true)

    /**
     * SDL 下是否允许自动唤起输入法
     */
    val sdlAutoShowIme = boolSetting("sdlAutoShowIme", true)

    /**
     * 输入时是否默认弹出游戏画面放大镜
     */
    val imeMagnifierAutoShow = boolSetting("imeMagnifierAutoShow", true)

    /**
     * 手柄输入模式（映射虚拟按键 / SDL 直通）
     */
    val gamepadInputMode = enumSetting("gamepadInputMode", GamepadInputMode.Mapped)

    /**
     * 是否已完成手柄输入模式的选择询问
     */
    val gamepadInputModePrompted = boolSetting("gamepadInputModePrompted", false)

    /**
     * 摇杆死区缩放
     */
    val gamepadDeadZoneScale = intSetting("gamepadDeadZoneScale", 100, 50..200)

    /**
     * 手柄映射配置
     */
    val gamepadMappingConfig = stringSetting("gamepadMappingConfig", "default")

    /**
     * 摇杆控制模式
     */
    val joystickControlMode = enumSetting("joystickControlMode", JoystickMode.LeftMovement)

    /**
     * 手柄摇杆控制鼠标指针时的灵敏度
     */
    val gamepadCursorSensitivity = intSetting("gamepadCursorSensitivity", 100, 25..300)

    /**
     * 手柄摇杆控制游戏视角时的灵敏度
     */
    val gamepadCameraSensitivity = intSetting("gamepadCameraSensitivity", 100, 25..300)

    /**
     * 手势控制
     */
    val gestureControl = boolSetting("gestureControl", false)

    /**
     * 手势控制点击时触发的鼠标按钮
     */
    val gestureTapMouseAction = enumSetting("gestureTapMouseAction", GestureActionType.MOUSE_RIGHT)

    /**
     * 手势控制长按时触发的鼠标按钮
     */
    val gestureLongPressMouseAction = enumSetting("gestureLongPressMouseAction", GestureActionType.MOUSE_LEFT)

    /**
     * 手势控制长按延迟
     */
    val gestureLongPressDelay = intSetting("gestureLongPressDelay", 300, 100..1000)

    /**
     * 陀螺仪控制
     */
    val gyroscopeControl = boolSetting("gyroscopeControl", false)

    /**
     * 陀螺仪控制灵敏度
     */
    val gyroscopeSensitivity = intSetting("gyroscopeSensitivity", 100, 25..300)

    /**
     * 陀螺仪采样率
     */
    val gyroscopeSampleRate = intSetting("gyroscopeSampleRate", 16, 5..50)

    /**
     * 陀螺仪数值平滑
     */
    val gyroscopeSmoothing = boolSetting("gyroscopeSmoothing", true)

    /**
     * 陀螺仪平滑处理的窗口大小
     */
    val gyroscopeSmoothingWindow = intSetting("gyroscopeSmoothingWindow", 4, 2..10)

    /**
     * 反转 X 轴
     */
    val gyroscopeInvertX = boolSetting("gyroscopeInvertX", false)

    /**
     * 反转 Y 轴
     */
    val gyroscopeInvertY = boolSetting("gyroscopeInvertY", false)

    //Launcher
    /**
     * 颜色主题色
     * Android 12+ 默认动态主题色
     */
    val launcherColorTheme = enumSetting(
        "launcherColorTheme",
        //Tokito Launcher: plum/pink/purple theme by default on every Android version; Plag Launcher: black, white and gray
        if (Brand.isPlag) ColorThemeType.PLAG else ColorThemeType.TOKITO
    )

    /**
     * Tokito Launcher: visual style of the launcher
     * (Tokito, Liquid Glass, Transparent, Neon, Minecraft or Zalith)
     */
    val launcherStyle = enumSetting("launcherStyle", if (Brand.isPlag) LauncherStyle.LIQUID_GLASS else LauncherStyle.TOKITO)

    /**
     * Plag Launcher: the font of the launcher. "launcher" (the own look of the launcher; the Minecraft font comes by itself
     * with the Minecraft layout), "system", "sans", "minecraft", "lilita" or "custom:<file name>" (a font that the player imported).
     */
    val launcherFont = stringSetting("launcherFont", "launcher")

    /**
     * Tokito Launcher: the old on/off PVP switch of 0.11.3. Only kept so the choice is moved to
     * [launcherOptimizationMode] the first time 0.11.4 starts (see `SettingsInitializer`).
     */
    val launcherPvpMode = boolSetting("launcherPvpMode", false)

    /**
     * Tokito Launcher: optimization mode (Off, PVP, Survival, Brutal or Live)
     */
    val launcherOptimizationMode = enumSetting("launcherOptimizationMode", OptimizationMode.OFF)

    /**
     * Plag Launcher r0.0.2: the strong optimization was already turned on once for this install (after that the switch
     * of the Performance page is the choice of the player).
     */
    val plagStrongOptimizationSet = boolSetting("plagStrongOptimizationSet", false)

    /**
     * Tokito Launcher: the optimization mode that was on before the Stream panel turned the Live mode on
     * (it comes back when the Live mode is turned off)
     */
    val tokitoStreamPrevMode = enumSetting("tokitoStreamPrevMode", OptimizationMode.PVP)

    /**
     * Plag Launcher: "light and fluid chunks" = priority of the threads of the game (the thread that draws goes before the
     * ones that build chunks). Also part of the strong optimization. No JVM argument is involved any more.
     */
    val tokitoLightChunks = boolSetting("tokitoLightChunks", false)

    /**
     * Tokito Launcher: highest FPS that the benchmark of the device found it can hold (0 = benchmark not run yet)
     */
    val tokitoBenchmarkFps = intSetting("tokitoBenchmarkFps", 0)

    /**
     * Tokito Launcher: tier found by the benchmark (-1 = not run, 0 = weak, 1 = medium, 2 = strong)
     */
    val tokitoBenchmarkTier = intSetting("tokitoBenchmarkTier", -1)

    /**
     * Tokito Launcher: FPS that the device really held in the last games (learned while playing; 0 = unknown)
     */
    val tokitoCalibratedFps = intSetting("tokitoCalibratedFps", 0)

    /**
     * Tokito Launcher: FPS of the last benchmark test (0 = not run yet)
     */
    val tokitoBenchmarkScore = intSetting("tokitoBenchmarkScore", 0)

    /**
     * Tokito Launcher: how much the FPS fell in the last benchmark when everything ran together (percent)
     */
    val tokitoBenchmarkThrottle = intSetting("tokitoBenchmarkThrottle", 0)

    /**
     * Tokito Launcher: fast boot. The check of the game files is skipped when the same version was checked in the
     * last days, and the JVM does not verify the bytecode of the game again. The goal is to open in 35 seconds.
     */
    val tokitoFastBoot = boolSetting("tokitoFastBoot", true)

    /**
     * Tokito Launcher: the CurseForge API key typed by the player. It is used only when the build itself has no key
     * (a fork without the CURSEFORGE_API_KEY secret). Free keys: https://console.curseforge.com/
     */
    val tokitoCurseForgeKey = stringSetting("tokitoCurseForgeKey", "")

    /**
     * Tokito Launcher: the player already went through the Discord invite of the launcher
     * (the invite screen is not shown again). Discord cannot tell the launcher who joined, so this is a soft gate.
     */
    val tokitoDiscordDone = boolSetting("tokitoDiscordDone", false)

    /**
     * Tokito Launcher: items of the "Principais coisas" panel on the home screen, in order.
     * An id with a "!" in front is hidden. Empty means the default panel.
     */
    val tokitoMainItems = stringListSetting("tokitoMainItems", emptyList())

    /**
     * Tokito Launcher: version code of the last launcher version whose "What's new" window was shown
     */
    val tokitoLastSeenVersion = intSetting("tokitoLastSeenVersion", 0)

    /**
     * Tokito Launcher: id of the last announcement (from the repository) that was shown
     */
    val tokitoLastNoticeId = intSetting("tokitoLastNoticeId", 0)

    /**
     * Tokito Launcher: time of the last check for an announcement
     */
    val tokitoLastNoticeCheck = longSetting("tokitoLastNoticeCheck", 0L)

    /**
     * Plag Launcher: the maintenance mode (the switch is in the notice file of the repository). The launcher remembers the last
     * answer, so it stays closed even before the internet answers (and without internet, for a few days).
     */
    val maintenanceOn = boolSetting("maintenanceOn", false)

    /** Plag Launcher: the title of the maintenance screen (from the notice file) */
    val maintenanceTitle = stringSetting("maintenanceTitle", "")

    /** Plag Launcher: the message of the maintenance screen (from the notice file) */
    val maintenanceMessage = stringSetting("maintenanceMessage", "")

    /** Plag Launcher: the link of the maintenance screen (from the notice file, empty when there is none) */
    val maintenanceUrl = stringSetting("maintenanceUrl", "")

    /** Plag Launcher: when the repository last confirmed the maintenance mode */
    val maintenanceStamp = longSetting("maintenanceStamp", 0L)

    /** Plag Launcher: the maintenance mode is for the launcher versions up to this version code (0: for all versions) */
    val maintenanceUpTo = intSetting("maintenanceUpTo", 0)

    /**
     * Tokito Launcher: the pop-up photos and videos are shown on the home screen
     */
    val tokitoPopupsEnabled = boolSetting("tokitoPopupsEnabled", true)

    /**
     * Tokito Launcher: the in-game on-screen controls use the colors of the launcher style
     */
    val controlsFollowLauncherStyle = boolSetting("controlsFollowLauncherStyle", true)

    /**
     * Tokito Launcher: id of the mini wallpaper used as the launcher background
     * (empty when there is no background or the user picked their own file)
     */
    val launcherWallpaper = stringSetting("launcherWallpaper", "")

    /**
     * Tokito Launcher: the background was picked by hand (a mini wallpaper or an image from a ZIP pack),
     * so changing the style never replaces it
     */
    val launcherWallpaperManual = boolSetting("launcherWallpaperManual", false)

    /**
     * Plag Launcher: the first start already put the default video background (done only once)
     */
    val plagDefaultsApplied = boolSetting("plagDefaultsApplied", false)

    /**
     * Tokito Launcher: colors of the Liquid Glass style (Normal, Leve or Frio)
     */
    val liquidGlassMode = enumSetting("liquidGlassMode", if (Brand.isPlag) GlassMode.MONO else GlassMode.NORMAL)

    /**
     * Tokito Launcher: the grid of the home screen moves. Turn it off for a calmer, lighter home screen.
     */
    val homeAnimations = boolSetting("homeAnimations", true)

    /**
     * Tokito Launcher: width of the small card of the home screen (PLAY + 3D character), in pixels of the screen
     */
    val homeHeroWidthPx = intSetting("homeHeroWidthPx", 490, 300, 900)

    /**
     * Tokito Launcher: what is behind the character on the home screen: "" (the Minecraft-style default),
     * "photo" or "video" (the file is [homeHeroBackdropFile])
     */
    val homeHeroBackdrop = stringSetting("homeHeroBackdrop", "")

    /**
     * Tokito Launcher: name of the photo or video (inside the Tokito home folder) behind the character
     */
    val homeHeroBackdropFile = stringSetting("homeHeroBackdropFile", "")

    /**
     * Tokito Launcher: the Mini Wallpaper (one still photo near the middle of the home screen) is shown
     */
    val homeMiniWallpaperOn = boolSetting("homeMiniWallpaperOn", true)

    /**
     * Tokito Launcher: id of the ready-made picture of the Mini Wallpaper (empty: the default one)
     */
    val homeMiniWallpaper = stringSetting("homeMiniWallpaper", "")

    /**
     * Tokito Launcher: name of the photo (inside the Tokito home folder) that the player chose for the
     * Mini Wallpaper. When it is not empty it is used instead of the ready-made picture.
     */
    val homeMiniWallpaperFile = stringSetting("homeMiniWallpaperFile", "")

    /**
     * Tokito Launcher: the flower blows bubbles until the Mini Wallpaper forms (once each time the app opens)
     */
    val homeMiniWallpaperIntro = boolSetting("homeMiniWallpaperIntro", true)

    /**
     * Tokito Launcher: the second Mini Wallpaper, the vertical (tall) one, is shown next to the horizontal one
     */
    val homeMiniWallpaperTallOn = boolSetting("homeMiniWallpaperTallOn", true)

    /**
     * Tokito Launcher: id of the ready-made picture of the vertical Mini Wallpaper (empty: the default one)
     */
    val homeMiniWallpaperTall = stringSetting("homeMiniWallpaperTall", "")

    /**
     * Tokito Launcher: name of the photo, GIF or video that the player chose for the vertical Mini Wallpaper
     */
    val homeMiniWallpaperTallFile = stringSetting("homeMiniWallpaperTallFile", "")

    /**
     * Tokito Launcher: the menu music (original songs made for the launcher) plays in the launcher and in the game menu
     */
    val menuMusicEnabled = boolSetting("menuMusicEnabled", true)

    /**
     * Tokito Launcher: volume of the menu music
     */
    val menuMusicVolume = intSetting("menuMusicVolume", 55, 0..100)

    /**
     * Tokito Launcher: the game menu starts the music by itself when it opens (off: only the play button starts it)
     */
    val menuMusicInGame = boolSetting("menuMusicInGame", false)

    /**
     * Tokito Launcher: the music keeps playing after the game menu is closed (it only stops when the player pauses it)
     */
    val menuMusicKeepPlaying = boolSetting("menuMusicKeepPlaying", true)

    /**
     * Tokito Launcher: music player, shuffle
     */
    val menuMusicShuffle = boolSetting("menuMusicShuffle", false)

    /**
     * Tokito Launcher: music player, repeat (0 off, 1 all, 2 the same song)
     */
    val menuMusicRepeat = intSetting("menuMusicRepeat", 1, 0..2)

    /**
     * Plag Launcher: the songs that the player imported (one per line: address, name and artist, with a tab between them)
     */
    val menuMusicImported = stringSetting("menuMusicImported", "")

    /**
     * Plag Launcher: the floating island of the music (a small neon pill on the top of the screen while a song is loaded)
     */
    val musicIslandEnabled = boolSetting("musicIslandEnabled", true)

    /**
     * Plag Launcher: what the island shows when it is closed (0 the rhythm animation, 1 the lyrics, 2 the name of the song)
     */
    val musicIslandMode = intSetting("musicIslandMode", 0, 0..2)

    /**
     * Plag Launcher: the look of the rhythm animation (0 bars, 1 wave, 2 dots)
     */
    val musicIslandStyle = intSetting("musicIslandStyle", 0, 0..2)

    /**
     * Plag Launcher: the equalizer of the music is on
     */
    val musicEqEnabled = boolSetting("musicEqEnabled", false)

    /**
     * Plag Launcher: the preset of the equalizer (-1 the player moved the bands by hand)
     */
    val musicEqPreset = intSetting("musicEqPreset", 0, -1..6)

    /**
     * Plag Launcher: the bands of the equalizer, in percent from -100 to 100 (separated by commas, from the lowest sound to the highest)
     */
    val musicEqBands = stringSetting("musicEqBands", "0,0,0,0,0")

    /**
     * Tokito Launcher: the Mini Wallpaper greets the player ("Bem-vindo", the time of the day and a warrior phrase)
     */
    val homeGreeting = boolSetting("homeGreeting", true)

    /**
     * Tokito Launcher: the greeting is also read out loud by the voice of the phone (off by default)
     */
    val homeGreetingVoice = boolSetting("homeGreetingVoice", false)

    /**
     * Tokito Launcher: the keys of the Stream panel the way the player customized them
     * ("ID:LETTER:1" or "ID:LETTER:0" separated by commas, in the order they are shown). Empty: the default keys
     */
    val tokitoStreamKeys = stringSetting("tokitoStreamKeys", "")

    /**
     * Tokito Launcher: color of the black screen of the Stream panel (0 black, 1 purple, 2 blue, 3 green, 4 wine, 5 gray)
     */
    val tokitoBlackColor = intSetting("tokitoBlackColor", 0, 0, 5)

    /**
     * Tokito Launcher: the black screen shows a clock that moves around now and then (so no pixel stays lit)
     */
    val tokitoBlackClock = boolSetting("tokitoBlackClock", true)

    /**
     * Tokito Launcher: a short message on the black screen (empty: none)
     */
    val tokitoBlackText = stringSetting("tokitoBlackText", "")

    /**
     * Tokito Launcher: brightness of the black screen, in percent of the maximum (1 to 40)
     */
    val tokitoBlackBrightness = intSetting("tokitoBlackBrightness", 1, 1, 40)

    /**
     * 自定义颜色主题色
     */
    val launcherCustomColor = intSetting("launcherCustomColor", Color.Blue.toArgb())

    /**
     * 自定义颜色配色风格
     */
    val launcherCustomPaletteStyle = enumSetting("launcherCustomPaletteStyle", PaletteStyle.TonalSpot)

    /**
     * 启动器UI深色主题
     */
    val launcherDarkMode = enumSetting("launcherDarkMode", DarkMode.Enable)

    /**
     * 启动器语言
     */
    val launcherLanguage = enumSetting("launcherLanguage", AppLanguage.FOLLOW_SYSTEM)

    /**
     * 启动器部分屏幕全屏
     */
    val launcherFullScreen = boolSetting("launcherFullScreen", true)

    /**
     * 持续型节日彩蛋效果
     */
    val launcherFestivalEffects = boolSetting("launcherFestivalEffects", true)

    /**
     * 启用页面切换动画
     */
    val launcherSwapAnimEnabled = boolSetting("launcherSwapAnimEnabled", true)

    /**
     * 动画速度
     */
    val launcherAnimateSpeedLevel = intSetting("launcherAnimateSpeedLevel", 10, 1..30)

    /**
     * Plag Launcher: the style of the animation of the items when a screen opens
     * (the default one is the original slide)
     */
    val launcherAnimationStyle = enumSetting("launcherAnimationStyle", AnimationStyle.DEFAULT)

    /**
     * Plag Launcher: the opening video ("Plag Launcher Studios") plays when the launcher opens (a tap skips it)
     */
    val plagIntroVideo = boolSetting("plagIntroVideo", true)

    /**
     * Plag Launcher: the opening video has sound (off = it plays muted)
     */
    val plagIntroSound = boolSetting("plagIntroSound", true)

    /**
     * Plag Launcher: the ID (Application / client ID) of the app registered with Microsoft that the player pasted for the
     * Microsoft login. Empty = use the one that was built into this version (see MicrosoftClientId).
     */
    val microsoftClientId = stringSetting("microsoftClientId", "")

    /**
     * 主界面操作菜单的停泊侧
     */
    val launcherActionMenuSide = enumSetting("launcherActionMenuSide", ActionMenuSide.END)

    /**
     * 启动器背景元素不透明度
     */
    val launcherBackgroundOpacity = intSetting("launcherBackgroundOpacity", if (Brand.isPlag) 34 else 80, 20..100)

    /**
     * 启动器视频背景音量
     */
    val videoBackgroundVolume = intSetting("videoBackgroundVolume", 0, 0..100)

    /**
     * 启动器背景模糊效果
     */
    val backgroundBlur = intSetting("backgroundBlur", if (Brand.isPlag) 20 else 0, 0..40)

    /**
     * 启动器背景模糊效果类型
     */
    val backgroundBlurType = enumSetting("backgroundBlurType", if (Brand.isPlag) BackgroundBlur.Foreground else BackgroundBlur.Background)

    /**
     * 启动器上次检查更新时，用户选择忽略的版本号
     */
    val lastIgnoredVersion = intSetting("lastIgnoredVersion", null)

    /**
     * 启动器日志保留天数
     */
    val launcherLogRetentionDays = intSetting("launcherLogRetentionDays", 7, 1..14)

    /**
     * 游戏内容下载源
     */
    val gameDownloadSource = enumSetting(
        "gameDownloadSource",
        MirrorSourceType.AUTO,
        MirrorSourceType.LEGACY_NAMES
    )

    /**
     * 资源平台下载源
     */
    val addonPlatformSource = enumSetting(
        //历史遗留键名，保留原值以兼容旧版本数据
        "assetPlatformSource",
        MirrorSourceType.AUTO,
        MirrorSourceType.LEGACY_NAMES
    )

    //Control
    /**
     * 全局默认控制布局文件名
     */
    val controlLayout = stringSetting("controlLayout", "")

    //Other
    /**
     * 当前选择的账号
     */
    val currentAccount = stringSetting("currentAccount", "")

    /**
     * 当前选择的游戏目录id
     */
    val currentGamePathId = stringSetting("currentGamePathId", GamePathManager.DEFAULT_ID)

    /**
     * 启动器任务菜单是否展开
     */
    val launcherTaskMenuExpanded = boolSetting("launcherTaskMenuExpanded", true)

    /**
     * 在游戏菜单悬浮窗上显示帧率
     */
    val showFPS = boolSetting("showFPS", true)

    /**
     * 游戏内帧率的展示模式
     */
    val fpsDisplayMode = enumSetting("fpsDisplayMode", FpsDisplayMode.NUMBER)

    /**
     * 在游戏菜单悬浮窗上显示内存
     */
    val showMemory = boolSetting("showMemory", false)

    /**
     * 在游戏画面上展示菜单悬浮窗
     */
    val showMenuBall = boolSetting("showMenuBall", true)

    /**
     * 游戏菜单悬浮窗位置
     */
    val menuBallPos = offsetSetting("menuBallPos", Offset.Zero)

    /**
     * 游戏菜单悬浮窗不透明度
     */
    val menuBallOpacity = intSetting("menuBallOpacity", 100, 20..100)

    /**
     * Plag Launcher: the place of the bubble of the FPS (it is its own bubble, apart from the menu ball)
     */
    val fpsBallPos = offsetSetting("fpsBallPos", Offset.Zero)

    /**
     * Plag Launcher: the side panel over the game with RAM, battery, CPU, GPU and temperature (each one can be turned off)
     */
    val showStatsPanel = boolSetting("showStatsPanel", true)
    val statsPanelPos = offsetSetting("statsPanelPos", Offset.Zero)
    val statsRam = boolSetting("statsRam", true)
    val statsBattery = boolSetting("statsBattery", true)
    val statsCpu = boolSetting("statsCpu", true)
    val statsGpu = boolSetting("statsGpu", true)
    val statsTemp = boolSetting("statsTemp", true)

    /**
     * Plag Launcher: how much of the width of the screen the game menu takes (the categories are on both sides of it)
     */
    val gameMenuSize = intSetting("gameMenuSize", 56, 40..80)

    /**
     * 快捷栏判定箱计算规则
     */
    val hotbarRule = enumSetting("hotbarRule", HotbarRule.Auto)

    /**
     * 快捷栏宽度百分比
     */
    val hotbarWidth = intSetting("hotbarWidth", 500, 0..1000)

    /**
     * 快捷栏高度百分比
     */
    val hotbarHeight = intSetting("hotbarHeight", 100, 0..1000)

    /**
     * 快捷栏双击与副手交换物品
     */
    val hotbarDoubleClick = boolSetting("hotbarDoubleClick", true)

    /**
     * 快捷栏长按丢弃所选物品
     */
    val hotbarLongClick = boolSetting("hotbarLongClick", true)

    /**
     * 快捷栏长按快捷栏触发延迟
     */
    val hotbarLongClickDelay = intSetting("hotbarLongClickDelay", 300, 100..1000)

    /**
     * 游戏内控制布局的整体不透明度
     */
    val controlsOpacity = intSetting("controlsOpacity", 100, 0..100)

    /**
     * 控制布局编辑器：是否开启控件吸附功能
     */
    val editorEnableWidgetSnap = boolSetting("editorEnableWidgetSnap", true)

    /**
     * 控制布局编辑器：是否在所有控件层范围内吸附
     */
    val editorSnapInAllLayers = boolSetting("editorSnapInAllLayers", false)

    /**
     * 控制布局编辑器：控件吸附模式
     */
    val editorWidgetSnapMode = enumSetting("editorWidgetSnapMode", SnapMode.FullScreen)

    /**
     * 是否启用陶瓦联机
     */
    val enableTerracotta = boolSetting("enableTerracotta", false)

    /**
     * 是否使用自定义 EasyTier 服务器节点
     */
    val enableTerracottaNodes = boolSetting("enableTerracottaNodes", false)

    /**
     * 陶瓦联机：自定义 EasyTier 服务器节点
     */
    val terracottaNodes = stringSetting("terracottaNodes", "")

    /**
     * 陶瓦联机公告版本号
     */
    val terracottaNoticeVer = intSetting("terracottaNoticeVer", -1)

    /**
     * 上次检查更新的时间戳
     */
    val lastUpgradeCheck = longSetting("lastUpgradeCheck", 0L)

    /**
     * 玩家结束运行游戏的次数
     */
    val finishedGame = intSetting("finishedGame", 0)

    /**
     * 是否在打开启动器时，根据特定的运行游戏次数，显示赞助支持弹窗
     */
    val showSponsorship = boolSetting("showSponsorship", true)

    /**
     * 上次已展示结算报告的上月赞助者月份标识
     */
    val lastSponsorReportMonth = stringSetting("lastSponsorReportMonth", "")

    /**
     * 搜索模组的初始搜索平台
     */
    val searchModPlatform = enumSetting("searchModPlatform", Platform.CURSEFORGE)

    /**
     * 搜索整合包的初始搜索平台
     */
    val searchModpackPlatform = enumSetting("searchModpackPlatform", Platform.CURSEFORGE)

    /**
     * 搜索资源包的初始搜索平台
     */
    val searchResourcePackPlatform = enumSetting("searchResourcePackPlatform", Platform.CURSEFORGE)

    /**
     * 搜索光影的初始搜索平台
     */
    val searchShadersPlatform = enumSetting("searchShadersPlatform", Platform.CURSEFORGE)

    // ------------------------------------------------------------------------------------ Plag Launcher r0.0.1

    /**
     * Plag Launcher: the icon of the app follows the season (the Christmas picture from December 1 to January 6)
     */
    val seasonIcon = boolSetting("seasonIcon", true)

    /**
     * Plag Launcher: run the Plag Booster by itself right before the game starts
     */
    val plagBoosterAuto = boolSetting("plagBoosterAuto", false)

    /**
     * Plag Launcher: the last time the Plag Booster ran (milliseconds, 0 = never)
     */
    val plagBoosterLast = longSetting("plagBoosterLast", 0L)

    /**
     * Plag Launcher: how much memory the last Plag Booster run freed, in MB
     */
    val plagBoosterFreedMb = intSetting("plagBoosterFreedMb", 0, 0, 100000)

    /**
     * Plag Launcher: what the last Plag Booster run changed ("key=oldValue" lines), so "Undo" can put it back
     */
    val plagBoosterUndo = stringSetting("plagBoosterUndo", "")

    /**
     * Plag Launcher: the launcher runs at the highest refresh rate of the screen and lightens its own effects (blur,
     * flowing borders, flames, the moving background) by itself while a frame takes too long. It comes back by itself
     * when the phone is calm again (see [com.movtery.zalithlauncher.tokito.PlagFluid]).
     */
    val plagAdaptiveUi = boolSetting("plagAdaptiveUi", true)

    /**
     * Plag Launcher: sharpness of the picture of the game when it is drawn smaller than the screen (the scale of the
     * resolution is under 100%), in percent (0 = off). See [com.movtery.zalithlauncher.tokito.TokitoSharpen].
     */
    val perfSharpness = intSetting("perfSharpness", 40, 0, 100)

    /**
     * Plag Launcher: colors of the moving and still backgrounds of the launcher. Saturation and contrast are in percent
     * (100 = as the file is), brightness goes from -50 to 50 (0 = as the file is).
     */
    val backgroundSaturation = intSetting("backgroundSaturation", 100, 0..200)
    val backgroundBrightness = intSetting("backgroundBrightness", 0, -50..50)
    val backgroundContrast = intSetting("backgroundContrast", 100, 50..150)

    // ------------------------------------------------------------------------------------------- Plag Colors (paid)

    /**
     * Plag Launcher: the kind of Plag Colors in use. 0 = off, 1 = rainbow, 2 = gradient, 3 = graphite.
     * It only applies when the colors are unlocked (see [com.movtery.zalithlauncher.tokito.PlagColors]).
     */
    val plagColorsMode = intSetting("plagColorsMode", 0, 0, 3)

    /** Plag Launcher: the three colors of the Gradient kind (ARGB) */
    val plagColorA = intSetting("plagColorA", 0xFFFF5C8A.toInt())
    val plagColorB = intSetting("plagColorB", 0xFF7C4DFF.toInt())
    val plagColorC = intSetting("plagColorC", 0xFF00E5FF.toInt())

    /** Plag Launcher: direction of the gradient, in degrees */
    val plagColorAngle = intSetting("plagColorAngle", 45, 0, 360)

    /** Plag Launcher: how fast the colors move. 0 = still, 1 = slow, 2 = normal, 3 = fast */
    val plagColorSpeed = intSetting("plagColorSpeed", 2, 0, 3)

    /** Plag Launcher: the Rainbow keeps moving (off = the Rainbow stays still, the other kinds follow the speed) */
    val plagRainbowAnim = boolSetting("plagRainbowAnim", true)

    /** Plag Launcher: a trail of flames in the chosen colors spreads over the screen when the colors change */
    val plagColorFlame = boolSetting("plagColorFlame", true)

    /** Plag Launcher: the buttons, switches, sliders and highlights of the whole app take the colors */
    val plagColorAccent = boolSetting("plagColorAccent", true)

    /** Plag Launcher: the cards get an animated outline of the colors */
    val plagColorOutline = boolSetting("plagColorOutline", true)

    /** Plag Launcher: the backgrounds of the app are painted by the colors too */
    val plagColorSurfaces = boolSetting("plagColorSurfaces", false)

    /** Plag Launcher: the hue of the whole theme turns slowly (costs a little more battery) */
    val plagColorShift = boolSetting("plagColorShift", false)

    /**
     * Plag Launcher: the home screen panel ("Menu Principal") can be dragged down to show the background
     */
    val homePanelDrag = boolSetting("homePanelDrag", true)

    /**
     * Plag Launcher: address of the chat server of TokiAuth (the Base44 app of the launcher)
     */
    val chatBaseUrl = stringSetting("chatBaseUrl", "https://tokitolauncher.base44.app")

    /**
     * Plag Launcher: the last message id of each chat that the player has read ("room:id" separated by commas)
     */
    val chatReadMarks = stringSetting("chatReadMarks", "")

    /**
     * Plag Launcher: relay server (TURN) for the voice chat, typed by the player ("turn:host:3478|user|password").
     * Empty: only the public STUN server is used and a few networks cannot connect.
     */
    val chatTurnServer = stringSetting("chatTurnServer", "")

    /**
     * Plag Launcher: the microphone of the voice chat is muted when the player enters a voice room
     */
    val chatVoiceMuted = boolSetting("chatVoiceMuted", false)

    /**
     * Plag Launcher: what the player uses to talk while live (0 = only the sound of the game,
     * 1 = the Simple Voice Chat mod, 2 = a Discord call)
     */
    val liveVoiceMode = intSetting("liveVoiceMode", 0, 0, 2)

    /**
     * Plag Launcher: "My voice in the live". The microphone is played back inside the sound of the game (with headphones),
     * so a live that records only the game sound carries the voice of the player too.
     */
    val liveVoiceBridge = boolSetting("liveVoiceBridge", false)

    // ------------------------------------------------------------------------------------ Plag: Performance category

    /**
     * Plag Launcher (Performance): the highest FPS the game may reach, in FPS (0 = no ceiling)
     */
    val perfFpsCeiling = intSetting("perfFpsCeiling", 0, 0, 1000)

    /**
     * Plag Launcher (Performance): the refresh rate that the launcher asks the screen for, in Hz.
     * 0 = the launcher chooses (the highest the screen shows, or what the optimization mode needs).
     */
    val perfDisplayHz = intSetting("perfDisplayHz", 0, 0, 240)

    /** Experimental rendering path: use Android SurfaceView instead of TextureView for the game surface. */
    val perfSurfaceView = boolSetting("perfSurfaceView", false)

    /**
     * Plag Launcher (Performance): vertical sync. It is applied when the game starts
     * (the swap interval of the screen and the `enableVsync` option of the game).
     */
    val perfVsync = boolSetting("perfVsync", false)

    /**
     * Plag Launcher: cloud rendering written to the options of the game when it starts
     * (0 = the game decides, 1 = off, 2 = fast, 3 = fancy)
     */
    val perfClouds = intSetting("perfClouds", 0, 0, 3)

    /**
     * Plag Launcher: render distance in chunks, written to the options of the game when it starts
     * (0 = the game decides and the launcher does not touch it)
     */
    val perfRenderDistance = intSetting("perfRenderDistance", 0, 0, 32)

    // ---------------------------------------------------------------------------------- Plag: statistics (see TokitoStats)

    /** Plag Launcher: how many times the game was opened */
    val statsLaunches = intSetting("statsLaunches", 0, 0, Int.MAX_VALUE)

    /** Plag Launcher: the time played, in milliseconds (only while the game is drawing on the screen) */
    val statsPlayedMs = longSetting("statsPlayedMs", 0L, 0L, Long.MAX_VALUE)

    /** Plag Launcher: the longest session, in milliseconds */
    val statsLongestMs = longSetting("statsLongestMs", 0L, 0L, Long.MAX_VALUE)

    /** Plag Launcher: the first time the game was opened (0 = never) and the last time it was on the screen */
    val statsFirstMs = longSetting("statsFirstMs", 0L, 0L, Long.MAX_VALUE)
    val statsLastMs = longSetting("statsLastMs", 0L, 0L, Long.MAX_VALUE)

    /** Plag Launcher: the name of the last version that was played */
    val statsLastVersion = stringSetting("statsLastVersion", "")

    /** Plag Launcher: the sum and the number of the FPS measures (for the average) and the best FPS */
    val statsFpsSum = longSetting("statsFpsSum", 0L, 0L, Long.MAX_VALUE)
    val statsFpsCount = longSetting("statsFpsCount", 0L, 0L, Long.MAX_VALUE)
    val statsBestFps = intSetting("statsBestFps", 0, 0, 100000)

    /**
     * Plag Launcher (Performance): the launcher wrote `enableVsync:true` in the options of the game at the last start
     * (so it can write `false` again when the switch is turned off)
     */
    val perfVsyncApplied = boolSetting("perfVsyncApplied", false)

    /**
     * Plag Launcher (Performance): "Super Performance Mode", the video options of the game that cost the most
     * go to the lightest value (particles, graphics, clouds, ambient occlusion, shadows). Turning it off puts them back.
     */
    val perfSuperMode = boolSetting("perfSuperMode", false)

    /**
     * Plag Launcher (Performance): "Battery Performance Mode", 60 FPS with vertical sync and less work in the background
     */
    val perfBatteryMode = boolSetting("perfBatteryMode", false)

    /**
     * Plag Launcher (Performance): "Max FPS Mode", no FPS ceiling, no vertical sync and the highest refresh rate
     */
    val perfMaxFpsMode = boolSetting("perfMaxFpsMode", false)

    /**
     * Plag Launcher (Performance): the touches reach the game without being grouped with the screen frames
     * (unbuffered input dispatch of Android)
     */
    val perfZeroLatencyTouch = boolSetting("perfZeroLatencyTouch", true)

    /**
     * Plag Launcher (Performance): sends the frame work of the game to the Android scheduler (ADPF, Android 12+)
     */
    val perfAdpf = boolSetting("perfAdpf", true)

    /**
     * Plag Launcher (Chat): the servers of the friends chat that this phone is in, as a JSON list
     * (code of the server, name that only this phone shows, channels). The messages are not saved.
     */
    val chatRooms = stringSetting("chatRooms", "[]")

    /** Plag Launcher (Chat): who this install is (random), so that the chat knows which messages are mine */
    val chatUserId = stringSetting("chatUserId", "")

    /** Plag Launcher: the look of the loading screen of the game (see [LoadingTheme]) */
    val loadingTheme = enumSetting("loadingTheme", LoadingTheme.GLASS)

    /**
     * Plag Launcher: name of the GPU and version of the graphics driver of the phone. The launcher asks the driver
     * once, every time it opens; the game process only reads them (it does not open another graphics context while
     * the game starts).
     */
    val deviceGpuName = stringSetting("deviceGpuName", "")
    val deviceGlVersion = stringSetting("deviceGlVersion", "")
}
