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

package com.movtery.zalithlauncher.ui.activities

import android.view.MotionEvent
import com.movtery.zalithlauncher.tokito.TokitoAdpf
import com.movtery.zalithlauncher.tokito.TokitoThreadBoost
import com.movtery.zalithlauncher.tokito.TokitoStats
import com.movtery.zalithlauncher.tokito.TokitoVoiceBridge
import com.movtery.zalithlauncher.tokito.TokitoPerf
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.Display
import android.view.InputDevice
import android.view.KeyEvent
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.TextureView
import android.view.TextureView.SurfaceTextureListener
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.annotation.Keep
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.PopupProperties
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.jakewharton.processphoenix.ProcessPhoenix
import com.movtery.inputmap.keycodes.LwjglGlfwKeycode
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.bridge.CURSOR_DISABLED
import com.movtery.zalithlauncher.bridge.FliteTts
import com.movtery.zalithlauncher.bridge.LoggerBridge
import com.movtery.zalithlauncher.tokito.TokitoBoot
import com.movtery.zalithlauncher.tokito.TokitoLogHub
import com.movtery.zalithlauncher.tokito.TokitoRestart
import com.movtery.zalithlauncher.bridge.ZLBridge
import com.movtery.zalithlauncher.bridge.ZLBridgeStates
import com.movtery.zalithlauncher.coroutine.DataBridge
import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.input.AWTCharSender
import com.movtery.zalithlauncher.game.input.CharacterSenderStrategy
import com.movtery.zalithlauncher.game.input.LWJGLCharSender
import com.movtery.zalithlauncher.game.launch.DisplayRates
import com.movtery.zalithlauncher.game.launch.FpsGovernor
import com.movtery.zalithlauncher.game.launch.GameLauncher
import com.movtery.zalithlauncher.game.launch.GameService
import com.movtery.zalithlauncher.game.launch.JvmLaunchInfo
import com.movtery.zalithlauncher.game.launch.JvmLauncher
import com.movtery.zalithlauncher.game.launch.LaunchConfig
import com.movtery.zalithlauncher.game.launch.Launcher
import com.movtery.zalithlauncher.game.launch.handler.AbstractHandler
import com.movtery.zalithlauncher.game.launch.handler.GameHandler
import com.movtery.zalithlauncher.game.launch.handler.HandlerType
import com.movtery.zalithlauncher.game.launch.handler.JVMHandler
import com.movtery.zalithlauncher.game.launch.OptimizationProfile
import com.movtery.zalithlauncher.game.multirt.RuntimesManager
import com.movtery.zalithlauncher.game.plugin.PluginLoader
import com.movtery.zalithlauncher.game.renderer.Renderers
import com.movtery.zalithlauncher.game.sdl.SdlBridge
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.setting.enums.ResolutionRule
import com.movtery.zalithlauncher.terracotta.TerracottaVPNService
import com.movtery.zalithlauncher.ui.base.BaseAppCompatActivity
import com.movtery.zalithlauncher.ui.base.ObserveFullScreenSetting
import com.movtery.zalithlauncher.ui.components.rememberBoxSize
import com.movtery.zalithlauncher.ui.control.input.HidableInputLayout
import com.movtery.zalithlauncher.ui.control.input.InputMagnifier
import com.movtery.zalithlauncher.ui.control.input.InputMagnifierState
import com.movtery.zalithlauncher.ui.control.input.TextInputMode
import com.movtery.zalithlauncher.ui.screens.game.elements.OpenFolderLayer
import com.movtery.zalithlauncher.ui.screens.game.elements.OpenFolderOperation
import com.movtery.zalithlauncher.ui.theme.ZalithLauncherTheme
import com.movtery.zalithlauncher.ui.toAndroidString
import com.movtery.zalithlauncher.utils.computeGameDisplayLayout
import com.movtery.zalithlauncher.utils.computeGameRenderSize
import com.movtery.zalithlauncher.utils.device.PhysicalMouseChecker
import com.movtery.zalithlauncher.utils.getDisplayFriendlyRes
import com.movtery.zalithlauncher.utils.getParcelableSafely
import com.movtery.zalithlauncher.utils.rememberGameRenderSize
import com.movtery.zalithlauncher.viewmodel.ErrorViewModel
import com.movtery.zalithlauncher.viewmodel.EventViewModel
import com.movtery.zalithlauncher.viewmodel.GamepadViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import org.libsdl.app.SDLActivity
import org.libsdl.app.SDLSurface
import org.lwjgl.glfw.CallbackBridge
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds
import android.graphics.Color as NativeColor
import android.view.WindowInsets as AndroidWindowInsets


private const val INTENT_RUN_GAME = "BUNDLE_RUN_GAME"
private const val INTENT_RUN_JAR = "INTENT_RUN_JAR"
private const val INTENT_GAME_CONFIG = "INTENT_GAME_CONFIG"
private const val INTENT_JAR_INFO = "INTENT_JAR_INFO"

data class LaunchSession(
    val activityTitle: String,
    val launcher: Launcher,
    val handler: AbstractHandler,
    val inputSender: CharacterSenderStrategy
)

/**
 * 一些关键状态须在此存放
 */
class VMViewModel : ViewModel() {
    var isRunning = false

    /**
     * 是否允许VMActivity处理按键
     */
    var keyHandle = true

    val screenSizeBridge = DataBridge<IntSize>()
    var screenSize: IntSize = IntSize.Zero

    private val _onConfigurationChanged = MutableStateFlow(false)
    val onConfigurationChanged = _onConfigurationChanged.asStateFlow()

    fun onConfigurationChanged(value: Boolean = true) {
        _onConfigurationChanged.update { value }
    }

    var sender: CharacterSenderStrategy = LWJGLCharSender
        private set

    private val _openFolderOperation = MutableStateFlow<OpenFolderOperation>(OpenFolderOperation.None)
    /** 启动器内浏览目录（将文件导入该目录） */
    val openFolderOperation = _openFolderOperation.asStateFlow()

    /** 关闭浏览目录 */
    fun clearFolder() {
        _openFolderOperation.update {
            OpenFolderOperation.None
        }
    }

    private var _session: LaunchSession? = null
    val session: LaunchSession
        get() = _session ?: error("LaunchSession not initialized")

    fun initSession(
        activity: VMActivity,
        bundle: Bundle,
        errorViewModel: ErrorViewModel,
        eventViewModel: EventViewModel,
        gamepadViewModel: GamepadViewModel,
        exitListener: (Int, Boolean) -> Unit,
    ) {
        if (_session != null) return

        _session = when {
            bundle.getBoolean(INTENT_RUN_GAME) -> {
                val config: LaunchConfig = bundle.getParcelableSafely(INTENT_GAME_CONFIG, LaunchConfig::class.java)
                    ?: throw IllegalStateException("No launch config has been set.")

                val launcher = GameLauncher(
                    activity = activity,
                    config = config,
                    onExit = { code, isSignal ->
                        if (code == 0) {
                            val finishedCount = AllSettings.finishedGame.getValue()
                            if (finishedCount < Int.MAX_VALUE)  {
                                AllSettings.finishedGame.save(finishedCount + 1)
                            }
                        }
                        exitListener(code, isSignal)
                    },
                    openPath = { folder ->
                        _openFolderOperation.update {
                            OpenFolderOperation.OpenFolder(folder)
                        }
                    }
                )

                sender = LWJGLCharSender

                LaunchSession(
                    activityTitle = config.version.getVersionName(),
                    launcher = launcher,
                    handler = GameHandler(
                        activity = activity,
                        config = config,
                        errorViewModel = errorViewModel,
                        eventViewModel = eventViewModel,
                        gamepadViewModel = gamepadViewModel,
                        gameLauncher = launcher
                    ) { code ->
                        exitListener(code, false)
                    },
                    inputSender = LWJGLCharSender
                )
            }
            bundle.getBoolean(INTENT_RUN_JAR) -> {
                val jvmLaunchInfo: JvmLaunchInfo = bundle.getParcelableSafely(INTENT_JAR_INFO, JvmLaunchInfo::class.java)
                    ?: throw IllegalStateException("No launch jar info has been set.")

                val launcher = JvmLauncher(
                    context = activity,
                    jvmLaunchInfo = jvmLaunchInfo,
                    onExit = exitListener,
                    openPath = { folder ->
                        _openFolderOperation.update {
                            OpenFolderOperation.OpenFolder(folder)
                        }
                    }
                )

                sender = AWTCharSender

                LaunchSession(
                    activityTitle = activity.getString(R.string.execute_jar_title),
                    launcher = launcher,
                    handler = JVMHandler(
                        jvmLauncher = launcher,
                        errorViewModel = errorViewModel,
                        eventViewModel = eventViewModel,
                    ) { code ->
                        exitListener(code, false)
                    },
                    inputSender = AWTCharSender
                )
            }
            else -> error("Unknown VM launch mode")
        }
    }

    /**
     * 当前输入法开启状态
     */
    var textInputMode by mutableStateOf(TextInputMode.DISABLE)

    val inputMagnifierState = InputMagnifierState()

    fun disableInputMode() {
        if (textInputMode == TextInputMode.ENABLE) textInputMode = TextInputMode.DISABLE
    }


    /**
     * 直接发送文本到游戏
     */
    private fun String.sendText() {
        forEach { char ->
            sender.sendChar(char)
        }
    }

    fun sendInputText(text: String) {
        text.sendText()
    }

    fun sendBackspace() {
        sender.sendBackspace()
    }

    fun sendEnder() {
        sender.sendEnter()
    }

    /**
     * 仅处理特殊按键
     */
    fun handleSpecialKey(keyEvent: KeyEvent) {
        when (keyEvent.keyCode) {
            KeyEvent.KEYCODE_DEL, KeyEvent.KEYCODE_ENTER -> {
                //忽略掉删除事件，避免状态不同步
            }

            KeyEvent.KEYCODE_DPAD_LEFT -> sender.sendLeft()
            KeyEvent.KEYCODE_DPAD_RIGHT -> sender.sendRight()
            KeyEvent.KEYCODE_DPAD_UP -> sender.sendUp()
            KeyEvent.KEYCODE_DPAD_DOWN -> sender.sendDown()

            KeyEvent.KEYCODE_TAB -> sender.sendTab()

            else -> {
                val isSoftKeyboard = (keyEvent.flags and KeyEvent.FLAG_SOFT_KEYBOARD) != 0
                val isTextInput = SDLActivity.isTextInputEvent(keyEvent)
                when {
                    shouldConsumeSdlTextInput(keyEvent) -> sender.sendChar(keyEvent.unicodeChar.toChar())
                    !isSoftKeyboard && !isTextInput -> sender.sendOther(keyEvent)
                }
            }
        }
    }

    /**
     * SDL 渲染路径没有输入代理的文本回调，物理字符键需直接发送文本并消费按键事件
     */
    fun shouldConsumeSdlTextInput(keyEvent: KeyEvent): Boolean {
        return SdlBridge.sdlEnabled && SdlBridge.isSdlRenderActive() &&
                (keyEvent.flags and KeyEvent.FLAG_SOFT_KEYBOARD) == 0 &&
                SDLActivity.isTextInputEvent(keyEvent)
    }

    /**
     * IME 可能清除后续按键的 Meta 状态，Ctrl 本身必须直接同步到 SDL
     */
    fun shouldConsumeSdlModifierKey(keyEvent: KeyEvent): Boolean {
        return SdlBridge.sdlEnabled && SdlBridge.isSdlRenderActive() &&
                (keyEvent.keyCode == KeyEvent.KEYCODE_CTRL_LEFT ||
                        keyEvent.keyCode == KeyEvent.KEYCODE_CTRL_RIGHT)
    }

    /**
     * 返回这个按键事件是否允许被处理
     */
    fun keyCanHandle(keyEvent: KeyEvent): Boolean {
        val keyCode = keyEvent.keyCode
        //因为输入法选区时会发出Shift键的事件，但同步为游戏内的文本进行选区会比较复杂
        //比如选区时没法拿到当前输入框选择了哪些文本，极容易导致输入框与游戏内的文本出现状态差异
        //这类比较打破预期的情况应该尽量避免，所以应该忽略Shift
        val isShift = keyCode == KeyEvent.KEYCODE_SHIFT_LEFT || keyCode == KeyEvent.KEYCODE_SHIFT_RIGHT
        //避免处理Ctrl，大部分输入法不支持处理这个，而在游戏内可能会影响到指针位置
        val isCtrl = keyCode == KeyEvent.KEYCODE_CTRL_LEFT || keyCode == KeyEvent.KEYCODE_CTRL_RIGHT
        return !isShift && !isCtrl
    }
}

class VMActivity : BaseAppCompatActivity(), SurfaceTextureListener, SurfaceHolder.Callback {
    override fun isIgnoreNotch(): Boolean = AllSettings.gameFullScreen.getValue()

    private val errorViewModel: ErrorViewModel by viewModels()

    private val eventViewModel: EventViewModel by viewModels()
    /**
     * 手柄状态存储 ViewModel
     */
    private val gamepadViewModel: GamepadViewModel by viewModels()

    private val vmViewModel: VMViewModel by viewModels()

    /** View used to locate the layout hosting SDL's text input bridge. */
    private var gameTextureView: TextureView? = null
    private var gameSurfaceView: SurfaceView? = null
    private var useSurfaceView = false

    private var magnifierBitmap: Bitmap? = null
    private var magnifierFrame by mutableStateOf<ImageBitmap?>(null)
    private var magnifierFrameVersion by mutableLongStateOf(0L)

    private inline fun <T> withHandler(block: AbstractHandler.() -> T): T {
        return vmViewModel.session.handler.block()
    }

    private inline fun <T> withLauncher(block: Launcher.() -> T): T {
        return vmViewModel.session.launcher.block()
    }

    private fun captureMagnifierFrame() {
        if (!vmViewModel.inputMagnifierState.isVisible) return
        val textureView = gameTextureView ?: return
        val width = textureView.width
        val height = textureView.height
        if (!textureView.isAvailable || width <= 0 || height <= 0) return

        val bitmap = magnifierBitmap
            ?.takeIf { it.width == width && it.height == height }
            ?: createBitmap(width, height).also {
                magnifierBitmap = it
                magnifierFrame = it.asImageBitmap()
            }
        val captured = runCatching {
            textureView.getBitmap(bitmap)
        }.getOrNull() ?: return

        if (magnifierFrame == null) magnifierFrame = captured.asImageBitmap()
        magnifierFrameVersion++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        useSurfaceView = AllSettings.perfSurfaceView.getValue()
        //加载渲染器
        Renderers.init()
        //加载插件
        PluginLoader.loadAllPlugins(this, false)
        refreshData()

        //初始化物理鼠标连接检查器
        PhysicalMouseChecker.initChecker(this)

        //启动前台服务，防止后台网络中断
        runCatching {
            //应用处于后台等受限状态时系统会拒绝启动，此时无需保活，忽略即可
            startService(Intent(this, GameService::class.java))
        }

        val bundle = intent.extras ?: throw IllegalStateException("Unknown VM launch state!")

        vmViewModel.initSession(
            activity = this,
            bundle = bundle,
            errorViewModel = errorViewModel,
            eventViewModel = eventViewModel,
            gamepadViewModel = gamepadViewModel,
            exitListener = { exitCode: Int, isSignal: Boolean ->
                stopAllService()
                if (TokitoRestart.closing) {
                    //Tokito Launcher: the game was closed on purpose, to open it again
                    TokitoRestart.restartNow(this@VMActivity)
                } else if (exitCode != 0) {
                    val logPath = withLauncher {
                        getLogFile().absolutePath
                    }
                    showExitMessage(this@VMActivity, exitCode, isSignal, logPath)
                } else {
                    //重启启动器
                    ProcessPhoenix.triggerRebirth(this@VMActivity)
                }
            }
        )

        //设置画面渲染输出回调
        CallbackBridge.setGraphicOutputListener {
            withHandler { onGraphicOutput() }
            //Tokito Launcher: the game drew its first frame, the FPS governor of the optimization mode can start
            runOnUiThread { startFpsGovernor() }
        }

        window?.apply {
            setBackgroundDrawable(NativeColor.BLACK.toDrawable())
            if (AllSettings.sustainedPerformance.getValue() || OptimizationProfile.wantsSustainedPerformance()) {
                setSustainedPerformanceMode(true)
            }
            addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) // 防止系统息屏
        }

        getSystemService(DisplayManager::class.java)?.registerDisplayListener(displayListener, null)
        applyMaxRefreshRatePolicy()

        val logFile = withLauncher { getLogFile() }
        logFile.parentFile?.mkdirs() // 换过一次日志文件路径，此处创建父目录是必要的
        if (!logFile.exists() && !logFile.createNewFile()) throw IOException("Failed to create a new log file")
        LoggerBridge.start(logFile.absolutePath)

        //Tokito Launcher: the lines of the game go to the log window and to the loading screen
        TokitoLogHub.install()
        if (intent.getBooleanExtra(INTENT_RUN_GAME, false)) {
            TokitoBoot.begin(intent.getLongExtra(TokitoBoot.INTENT_PRESS_MS, 0L))
        }

        //错误信息展示
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                errorViewModel.errorEvents.collect { tm ->
                    errorViewModel.showErrorDialog(
                        context = this@VMActivity,
                        tm = tm
                    )
                }
            }
        }

        lifecycleScope.launch {
            //开始接收事件
            eventViewModel.events.collect { event ->
                when (event) {
                    is EventViewModel.Event.Game.RefreshSize -> {
                        vmViewModel.onConfigurationChanged()
                    }
                    is EventViewModel.Event.Game.SwitchIme -> {
                        vmViewModel.textInputMode = event.mode ?: vmViewModel.textInputMode.switch()
                    }
                    is EventViewModel.Event.Game.KeyHandle -> {
                        vmViewModel.keyHandle = event.handle
                    }
                    is EventViewModel.Event.ShowToast -> {
                        Toast.makeText(
                            this@VMActivity,
                            event.text.toAndroidString(this@VMActivity),
                            event.duration
                        ).show()
                    }
                    else -> { /* Ignore */ }
                }
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (vmViewModel.textInputMode == TextInputMode.ENABLE) {
                    //那应该是想退出输入框了
                    vmViewModel.disableInputMode()
                    return
                }
                if (!vmViewModel.keyHandle) return

                eventViewModel.sendEvent(EventViewModel.Event.Game.OnBack)
            }
        })

        //关闭菜单之后，每次启动游戏都提醒，防止部分人误触了不知道怎么解决 >:(
        if (!AllSettings.showMenuBall.getValue()) {
            Toast.makeText(
                this@VMActivity,
                getString(R.string.game_menu_option_show_menu_hided),
                Toast.LENGTH_LONG
            ).show()
        }

        setContent {
            ZalithLauncherTheme {
                ObserveFullScreenSetting(AllSettings.gameFullScreen.state)
                //游戏内菜单切换“请求最高刷新率”后自动重应用策略
                LaunchedEffect(AllSettings.requestMaxRefreshRate.state) {
                    applyMaxRefreshRatePolicy()
                }
                Screen {
                    withHandler {
                        ComposableLayout(vmViewModel.textInputMode)
                    }

                    if (vmViewModel.textInputMode == TextInputMode.ENABLE) {
                        //输入栏控制区域
                        HidableInputLayout(
                            onSend = { text ->
                                vmViewModel.sendInputText(text)
                            },
                            onBackspace = {
                                vmViewModel.sendBackspace()
                            },
                            onEnter = {
                                vmViewModel.sendEnder()
                            },
                            onClose = {
                                vmViewModel.textInputMode = TextInputMode.DISABLE
                            }
                        )
                    }

                    //鼠标变更为抓获模式时，应该关闭输入框
                    val cursorMode by ZLBridgeStates.cursorMode.collectAsStateWithLifecycle()
                    LaunchedEffect(cursorMode) {
                        if (cursorMode == CURSOR_DISABLED) vmViewModel.disableInputMode()
                    }

                    val operation by vmViewModel.openFolderOperation.collectAsStateWithLifecycle()
                    OpenFolderLayer(
                        modifier = Modifier.fillMaxSize(),
                        operation = operation,
                        requestClose = {
                            vmViewModel.clearFolder()
                        },
                        lifecycleScope = lifecycleScope
                    )
                }
            }
        }
    }

    override fun getTaskDescriptionTitle(): String? {
        return runCatching {
            vmViewModel.session.activityTitle
        }.getOrNull()
    }

    override fun onResume() {
        super.onResume()
        fpsGovernor?.setBackground(false)
        TokitoStats.setForeground(true)
        //the microphone permission may have been given while the game was paused
        voiceBridge?.update()
        withHandler { onResume() }
        CallbackBridge.nativeSetWindowAttrib(LwjglGlfwKeycode.GLFW_FOCUSED, 1)
        CallbackBridge.nativeSetWindowAttrib(LwjglGlfwKeycode.GLFW_HOVERED, 1)
    }

    override fun onPause() {
        super.onPause()
        fpsGovernor?.setBackground(true)
        TokitoStats.setForeground(false)
        withHandler { onPause() }
        CallbackBridge.resetInputState()
        CallbackBridge.nativeSetWindowAttrib(LwjglGlfwKeycode.GLFW_FOCUSED, 0)
        CallbackBridge.nativeSetWindowAttrib(LwjglGlfwKeycode.GLFW_HOVERED, 0)
    }

    override fun onStart() {
        super.onStart()
        CallbackBridge.nativeSetWindowAttrib(LwjglGlfwKeycode.GLFW_HOVERED, 1)
    }

    override fun onStop() {
        super.onStop()
        CallbackBridge.nativeSetWindowAttrib(LwjglGlfwKeycode.GLFW_HOVERED, 0)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) {
            CallbackBridge.resetInputState()
        }
        CallbackBridge.nativeSetWindowAttrib(LwjglGlfwKeycode.GLFW_FOCUSED, if (hasFocus) 1 else 0)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        vmViewModel.onConfigurationChanged()
    }

    /**
     * SDL 会在窗口创建等时机按窗口宽高动态请求方向，导致有可能被设置为竖屏,
     * 在此处重写强制锁定为 sensorLandscape 即可
     */
    override fun setRequestedOrientation(requestedOrientation: Int) {
        super.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)
    }

    override fun onPostResume() {
        super.onPostResume()
        if (vmViewModel.isRunning) {
            requestRefreshWindowSize(screenSize = vmViewModel.screenSize)
        }
    }

    /**
     * 尺寸刷新的参照屏幕尺寸
     * 自定义分辨率下游戏 Surface 不再铺满全屏，其视图尺寸不能作为参照，此时优先使用全屏布局尺寸
     */
    private fun referenceScreenSize(fallback: IntSize): IntSize {
        return vmViewModel.screenSize.takeIf { it.width > 0 && it.height > 0 } ?: fallback
    }

    private var lastWindowSize: IntSize? = null
    private var refreshSizeJob: Job? = null
    private var pendingRefreshSize: IntSize? = null
    /**
     * 事件驱动的窗口尺寸刷新入口
     */
    private fun requestRefreshWindowSize(screenSize: IntSize) {
        if (screenSize.width <= 0 || screenSize.height <= 0) return
        pendingRefreshSize = screenSize
        refreshSizeJob?.cancel()
        refreshSizeJob = lifecycleScope.launch {
            delay(50L.milliseconds)
            val size = pendingRefreshSize ?: return@launch
            pendingRefreshSize = null
            refreshWindowSize(screenSize = size)
        }
    }

    private suspend fun refreshWindowSize(
        screenSize: IntSize
    ): IntSize = withContext(Dispatchers.Main) {
        val newSize = withHandler {
            when (type) {
                HandlerType.GAME -> computeGameRenderSize(screenSize)
                HandlerType.JVM -> IntSize(
                    getDisplayFriendlyRes(screenSize.width, 0.8f),
                    getDisplayFriendlyRes(screenSize.height, 0.8f)
                )
            }
        }
        lastWindowSize = newSize

        gameTextureView?.surfaceTexture?.setDefaultBufferSize(newSize.width, newSize.height)
        gameSurfaceView?.holder?.setFixedSize(newSize.width, newSize.height)
        ZLBridgeStates.onWindowChange()
        CallbackBridge.sendUpdateWindowSize(newSize.width, newSize.height)
        if (SdlBridge.sdlEnabled) {
            SDLActivity.getSDLSurface()?.let { surface ->
                surface.surfaceChanged()
                surface.nativeResize(newSize.width, newSize.height)
            }
        }

        newSize
    }

    override fun onDestroy() {
        TokitoStats.flush()
        fpsGovernor?.stop()
        fpsGovernor = null
        adpfJob?.cancel()
        adpf?.close()
        adpf = null
        threadBoostJob?.cancel()
        threadBoostJob = null
        voiceBridge?.stop()
        voiceBridge = null
        getSystemService(DisplayManager::class.java)?.unregisterDisplayListener(displayListener)
        stopAllService()
        withHandler { onDestroy() }
        gameSurfaceView?.holder?.removeCallback(this)
        gameSurfaceView = null
        gameTextureView?.surfaceTextureListener = null
        gameTextureView = null
        gameSurface = null
        SdlBridge.reset()
        FliteTts.shutdown()
        super.onDestroy()
    }

    private fun stopAllService() {
        stopService(Intent(this, GameService::class.java))
        if (TerracottaVPNService.isRunning()) {
            //停止指令必须用 stopService 下发
            stopService(Intent(this, TerracottaVPNService::class.java))
        }
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!vmViewModel.keyHandle) return super.dispatchKeyEvent(event)

        val isPressed = event.action == KeyEvent.ACTION_DOWN

        val code = AllSettings.physicalKeyImeCode.state
        if (isPressed && code != null && event.keyCode == code) {
            //用户按下了绑定呼出输入法的按键
            //开启或关闭输入法
            vmViewModel.textInputMode = vmViewModel.textInputMode.switch()
            return true
        }
        if (vmViewModel.textInputMode == TextInputMode.ENABLE) {
            if (vmViewModel.shouldConsumeSdlModifierKey(event)) {
                vmViewModel.handleSpecialKey(event)
                return true
            }
            if (isPressed && !vmViewModel.keyCanHandle(event)) {
                return super.dispatchKeyEvent(event)
            }

            if (isPressed) {
                vmViewModel.handleSpecialKey(event)
            }
            if (vmViewModel.shouldConsumeSdlTextInput(event)) {
                return true
            }

            if (event.keyCode == KeyEvent.KEYCODE_TAB) {
                //对于Tab键，为了避免选中其他的组件，这里应该直接拦截
                return true
            }
            //在输入文本的时候，应该避免继续处理按键事件
            //否则输入法的一些功能键会失效
            return super.dispatchKeyEvent(event)
        }
        event.device?.let {
            val source = event.source
            if (source and InputDevice.SOURCE_MOUSE_RELATIVE == InputDevice.SOURCE_MOUSE_RELATIVE ||
                source and InputDevice.SOURCE_MOUSE == InputDevice.SOURCE_MOUSE) {

                if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                    //一些系统会将鼠标右键当成KEYCODE_BACK来处理，需要在这里进行拦截
                    //然后发送真实的鼠标右键
                    withHandler { sendMouseRight(isPressed) }
                    return false
                }
            }
        }
        withHandler {
            if (shouldIgnoreKeyEvent(event)) {
                return super.dispatchKeyEvent(event)
            }
        }
        return true
    }

    @Keep
    fun messageboxShowMessageBox(
        flags: Int,
        title: String?,
        message: String?,
        buttonFlags: IntArray,
        buttonIds: IntArray,
        buttonTexts: Array<String?>,
        colors: IntArray?
    ): Int = SDLActivity.messageboxShowMessageBox(
        this, flags, title, message, buttonFlags, buttonIds, buttonTexts, colors
    )

    /** 游戏渲染用的 native Surface，保留引用供系统降档后重新发起刷新率请求 */
    private var gameSurface: Surface? = null

    /** 已请求的目标刷新率，0 表示未请求；DisplayListener 据此判断系统是否中途降档 */
    private var requestedRefreshRate = 0f

    /** 系统中途降档（智能刷新率/省电策略）后重新发起请求；1 秒冷却防御部分 ROM 频繁回调 */
    private val displayListener = object : DisplayManager.DisplayListener {
        private var lastRequestAt = 0L

        override fun onDisplayAdded(displayId: Int) {}

        override fun onDisplayRemoved(displayId: Int) {}

        override fun onDisplayChanged(displayId: Int) {
            if (SystemClock.uptimeMillis() - lastRequestAt < 1000L) return
            val display = currentDisplay() ?: return
            if (display.displayId != displayId ||
                requestedRefreshRate <= 0f ||
                display.mode.refreshRate >= requestedRefreshRate - 0.1f
            ) return
            lastRequestAt = SystemClock.uptimeMillis()
            applyMaxRefreshRatePolicy()
        }
    }

    /**
     * 应用“请求最高刷新率”策略（设置开关，默认开）：
     * 窗口级 preferredDisplayModeId 硬请求同分辨率下的最高刷新率档位，
     * surface 级 setFrameRate 投票（CHANGE_FRAME_RATE_ALWAYS，非无缝切档的机型也生效）。
     * 关闭时清除两类请求，回落系统自适应刷新。
     */
    fun applyMaxRefreshRatePolicy() {
        val display = currentDisplay() ?: return
        //Plag Launcher: the refresh rate chosen in the Performance category (or by the Battery / Max FPS mode)
        val chosenHz = TokitoPerf.effectiveHz()
        if (chosenHz > 0) {
            val fit = DisplayRates.bestModeFor(display, chosenHz)
            requestedRefreshRate = fit.refreshRate
            setPreferredDisplayModeId(fit.modeId)
            voteDisplayRefreshRate(chosenHz.toFloat())
            return
        }
        //Plag Launcher: the screen stays at its highest refresh rate while the game runs (the FPS governor only moves
        //the FPS limit, to an even rate when it can: the screen does not follow the FPS any more)
        if (!AllSettings.requestMaxRefreshRate.getValue() && !OptimizationProfile.currentMode().limitsFps) {
            requestedRefreshRate = 0f
            setPreferredDisplayModeId(0)
            clearSurfaceFrameRate()
            return
        }
        val best = maxRefreshRateMode(display)
        requestedRefreshRate = best.refreshRate
        setPreferredDisplayModeId(best.modeId)
        voteMaxDisplayRefreshRate()
    }

    /** 当前关联的 Display；API 30 前走已废弃的 getDefaultDisplay */
    private fun currentDisplay(): Display? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display
        else @Suppress("DEPRECATION") windowManager.defaultDisplay
    }

    /** 在与当前模式同分辨率的档位中取最高刷新率档（只比同分辨率，避免选到低分辨率高刷档） */
    private fun maxRefreshRateMode(display: Display): Display.Mode {
        val current = display.mode
        return display.supportedModes.fold(current) { best, mode ->
            if (mode.physicalWidth == current.physicalWidth &&
                mode.physicalHeight == current.physicalHeight &&
                mode.refreshRate > best.refreshRate
            ) mode else best
        }
    }

    /** surface 级投票：请求系统将屏幕切换到设备支持的最高刷新率，避免游戏帧率被系统限制在自选的较低刷新档位 */
    private fun voteMaxDisplayRefreshRate() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val display = currentDisplay() ?: return
        voteDisplayRefreshRate(maxRefreshRateMode(display).refreshRate)
    }

    /** Tokito Launcher: tells the system which frame rate the game surface draws, so the screen can match it */
    private fun voteDisplayRefreshRate(rate: Float) {
        val surface = gameSurface ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            surface.setFrameRate(
                rate,
                Surface.FRAME_RATE_COMPATIBILITY_DEFAULT,
                Surface.CHANGE_FRAME_RATE_ALWAYS
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            surface.setFrameRate(rate, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
        }
    }

    /** Tokito Launcher: FPS governor of the optimization mode (null while the mode is off or before the first frame) */
    private var fpsGovernor: FpsGovernor? = null

    /** FPS limit that the governor asked for (the screen refresh rate follows it); 0 = none yet */
    private var governorFps = 0

    private fun startFpsGovernor() {
        if (fpsGovernor != null) return
        val governor = FpsGovernor(
            context = this,
            scope = lifecycleScope,
            currentDisplayHz = { currentDisplay()?.mode?.refreshRate?.roundToInt() ?: 0 },
            applyRefresh = { fps ->
                governorFps = fps
                applyMaxRefreshRatePolicy()
            },
            onDanger = {
                runOnUiThread {
                    Toast.makeText(this, R.string.tokito_danger_toast, Toast.LENGTH_LONG).show()
                }
            }
        )
        fpsGovernor = governor
        governor.start()

        //the mode can be changed from the game menu while the game runs
        lifecycleScope.launch {
            snapshotFlow { AllSettings.launcherOptimizationMode.state }
                .drop(1)
                .collect {
                    fpsGovernor?.restart()
                    applyMaxRefreshRatePolicy()
                }
        }
        //Plag Launcher: the options of the Performance category can be changed from the game menu while the game runs
        lifecycleScope.launch {
            snapshotFlow {
                listOf(
                    AllSettings.perfDisplayHz.state,
                    AllSettings.perfBatteryMode.state,
                    AllSettings.perfMaxFpsMode.state,
                    AllSettings.requestMaxRefreshRate.state
                )
            }
                .drop(1)
                .collect {
                    fpsGovernor?.restart()
                    applyMaxRefreshRatePolicy()
                }
        }
        //Plag Launcher: ADPF hints (Android 12+), once a second; it stops by itself when the switch is off
        adpf = TokitoAdpf(this).also { hints ->
            adpfJob = hints.launchIn(lifecycleScope) { currentDisplay()?.mode?.refreshRate?.roundToInt() ?: 60 }
        }
        //Plag Launcher: "light and fluid chunks" = priority of the threads of the game (no JVM argument), only while the option is on
        threadBoostJob = TokitoThreadBoost.launchIn(lifecycleScope)
        //Plag Launcher: "My voice in the live" (headphones needed; it follows the switch and the voice mode)
        voiceBridge = TokitoVoiceBridge(this).also { it.start() }
        //Plag Launcher: the statistics of the player (time played, times opened, FPS): real numbers, kept on this phone
        TokitoStats.gameStarted(runCatching { vmViewModel.session.activityTitle }.getOrNull())
        lifecycleScope.launch {
            var tick = 0
            while (isActive) {
                delay(5000L)
                TokitoStats.sampleFps(CallbackBridge.getCurrentFps())
                tick += 1
                if (tick % 6 == 0) TokitoStats.flush()
            }
        }
        lifecycleScope.launch {
            snapshotFlow { AllSettings.liveVoiceBridge.state to AllSettings.liveVoiceMode.state }
                .drop(1)
                .collect { voiceBridge?.update() }
        }
    }

    /** Plag Launcher: the microphone played again as game sound */
    private var voiceBridge: TokitoVoiceBridge? = null

    /** Plag Launcher: ADPF hints of the Performance category */
    private var adpf: TokitoAdpf? = null
    private var adpfJob: Job? = null
    private var threadBoostJob: Job? = null

    /**
     * Plag Launcher: "Zero-Latency Touch". On the first touch of a gesture the window asks Android to deliver the
     * next events as soon as they come, not grouped with the screen frames.
     */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN && TokitoPerf.zeroLatencyTouch()) {
            runCatching { window.decorView.requestUnbufferedDispatch(ev) }
        }
        return super.dispatchTouchEvent(ev)
    }

    /** modeId 传 0 表示清除窗口的显示模式偏好 */
    private fun setPreferredDisplayModeId(modeId: Int) {
        val attributes = window.attributes
        if (attributes.preferredDisplayModeId == modeId) return
        attributes.preferredDisplayModeId = modeId
        window.attributes = attributes
    }

    private fun clearSurfaceFrameRate() {
        gameSurface?.let { surface ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                surface.clearFrameRate()
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                surface.setFrameRate(0f, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
            }
        }
    }

    private fun onGameSurfaceAvailable(
        nativeSurface: Surface,
        source: Any,
        parent: ViewGroup?,
        width: Int,
        height: Int
    ) {
        gameSurface = nativeSurface
        applyMaxRefreshRatePolicy()
        SdlBridge.prepareSurface(this, nativeSurface, parent, source)
        CallbackBridge.setDirectGamepadEnableHandler {
            LoggerBridge.append("ZalithLauncher: Direct gamepad handler enabled")
        }
        if (vmViewModel.isRunning) {
            ZLBridge.setupBridgeWindow(nativeSurface)
            withHandler { mIsSurfaceDestroyed = false }
            requestRefreshWindowSize(screenSize = referenceScreenSize(fallback = IntSize(width, height)))
            return
        }
        vmViewModel.isRunning = true
        withHandler { mIsSurfaceDestroyed = false }
        lifecycleScope.launch(Dispatchers.Default) {
            val screenSize = vmViewModel.screenSizeBridge.awaitData()
            val currentSize = refreshWindowSize(screenSize = screenSize)
            withHandler {
                execute(surface = nativeSurface, screenSize = currentSize, scope = lifecycleScope)
            }
        }
    }

    private fun onGameSurfaceDestroyed(source: Any) {
        gameSurface = null
        val nativeSurface = SDLSurface.getNativeSurface()
        if (SdlBridge.beginSurfaceDestroy(source, nativeSurface)) {
            if (SdlBridge.sdlEnabled) SDLActivity.getSDLSurface()?.surfaceDestroyed()
            SdlBridge.unregisterSurface(nativeSurface)
        }
        withHandler { mIsSurfaceDestroyed = true }
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        onGameSurfaceAvailable(
            nativeSurface = Surface(surface),
            source = surface,
            parent = gameTextureView?.parent as? ViewGroup,
            width = width,
            height = height
        )
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        if (withHandler { mIsSurfaceDestroyed }) return
        requestRefreshWindowSize(screenSize = referenceScreenSize(fallback = IntSize(width, height)))
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        onGameSurfaceDestroyed(surface)
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
        captureMagnifierFrame()
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        val view = gameSurfaceView ?: return
        val frame = holder.surfaceFrame
        val width = frame.width().takeIf { it > 0 } ?: view.width
        val height = frame.height().takeIf { it > 0 } ?: view.height
        if (width <= 0 || height <= 0) return
        onGameSurfaceAvailable(
            nativeSurface = holder.surface,
            source = holder,
            parent = view.parent as? ViewGroup,
            width = width,
            height = height
        )
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        if (gameSurface == null && holder.surface.isValid && width > 0 && height > 0) {
            val view = gameSurfaceView ?: return
            onGameSurfaceAvailable(
                nativeSurface = holder.surface,
                source = holder,
                parent = view.parent as? ViewGroup,
                width = width,
                height = height
            )
            return
        }
        if (withHandler { mIsSurfaceDestroyed }) return
        requestRefreshWindowSize(screenSize = referenceScreenSize(fallback = IntSize(width, height)))
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        onGameSurfaceDestroyed(holder)
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
        captureMagnifierFrame()
    }

    @Composable
    private fun Screen(
        content: @Composable () -> Unit = {}
    ) {
        val imeInsets = WindowInsets.ime
        val inputArea by withHandler { inputArea }.collectAsStateWithLifecycle()
        val density = LocalDensity.current

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            val screenSize = rememberBoxSize()

            val changed by vmViewModel.onConfigurationChanged.collectAsStateWithLifecycle()
            LaunchedEffect(screenSize, changed) {
                vmViewModel.screenSize = screenSize
                vmViewModel.screenSizeBridge.provideData(screenSize)
                if (changed) {
                    requestRefreshWindowSize(screenSize = screenSize)
                    vmViewModel.onConfigurationChanged(false)
                }
            }

            //游戏模式下使用自定义分辨率时，游戏画面等比缩放居中显示（黑边）
            val letterboxed = withHandler { type } == HandlerType.GAME &&
                    AllSettings.resolutionRule.state == ResolutionRule.CUSTOM
            val renderSize = rememberGameRenderSize(screenSize)
            val displaySize = if (letterboxed) computeGameDisplayLayout(screenSize, renderSize).displaySize else screenSize

            val gameSurfaceModifier = Modifier
                .then(
                    if (displaySize == screenSize) Modifier.fillMaxSize()
                    else Modifier
                        .align(Alignment.Center)
                        .size(
                            width = with(density) { displaySize.width.toDp() },
                            height = with(density) { displaySize.height.toDp() }
                        )
                )
                .absoluteOffset {
                    val area = inputArea ?: return@absoluteOffset IntOffset.Zero
                    val imeHeight = imeInsets.getBottom(this@absoluteOffset)
                    val bottomDistance = screenSize.height - area.bottom
                    val bottomPadding = (imeHeight - bottomDistance).coerceAtLeast(0)
                    IntOffset(0, -bottomPadding)
                }

            if (useSurfaceView) {
                AndroidView(
                    modifier = gameSurfaceModifier,
                    factory = { context ->
                        SurfaceView(context).apply {
                            holder.addCallback(this@VMActivity)
                            setOnApplyWindowInsetsListener { v, insets ->
                                if (SdlBridge.sdlEnabled && Build.VERSION.SDK_INT >= 30) {
                                    SDLActivity.notifyImeVisibilityChanged(
                                        insets.isVisible(AndroidWindowInsets.Type.ime())
                                    )
                                }
                                v.onApplyWindowInsets(insets)
                            }
                        }.also { view -> gameSurfaceView = view }
                    }
                )
            } else {
                AndroidView(
                    modifier = gameSurfaceModifier,
                    factory = { context ->
                        TextureView(context).apply {
                            isOpaque = true
                            alpha = 1.0f
                            surfaceTextureListener = this@VMActivity
                            setOnApplyWindowInsetsListener { v, insets ->
                                if (SdlBridge.sdlEnabled && Build.VERSION.SDK_INT >= 30) {
                                    SDLActivity.notifyImeVisibilityChanged(
                                        insets.isVisible(AndroidWindowInsets.Type.ime())
                                    )
                                }
                                v.onApplyWindowInsets(insets)
                            }
                        }.also { texture -> gameTextureView = texture }
                    }
                )
            }

            content()

            InputMagnifier(
                inputEnabled = vmViewModel.textInputMode == TextInputMode.ENABLE,
                state = vmViewModel.inputMagnifierState,
                frame = { magnifierFrame },
                frameVersion = { magnifierFrameVersion },
                floatingContent = {
                    InputMagnifierContent(
                        modifier = Modifier
                            .padding(all = 8.dp)
                            .align(Alignment.TopEnd),
                        onClose = { vmViewModel.inputMagnifierState.close() }
                    )
                }
            )
            LaunchedEffect(vmViewModel.inputMagnifierState.isVisible) {
                if (vmViewModel.inputMagnifierState.isVisible) captureMagnifierFrame()
            }
        }
    }
}

@Composable
private fun InputMagnifierContent(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = Color.Black.copy(alpha = 0.65f),
        contentColor = Color.White
    ) {
        Row {
            Box {
                IconButton(
                    modifier = Modifier
                        .size(40.dp)
                        .focusProperties { canFocus = false },
                    onClick = { menuExpanded = true }
                ) {
                    Icon(
                        modifier = Modifier.size(18.dp),
                        painter = painterResource(R.drawable.ic_more_vert),
                        contentDescription = stringResource(R.string.generic_more)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    shape = MaterialTheme.shapes.large,
                    properties = PopupProperties(focusable = false)
                ) {
                    DropdownMenuItem(
                        modifier = Modifier.focusProperties { canFocus = false },
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.game_menu_option_ime_magnifier_auto_show)
                                )
                                Checkbox(
                                    modifier = Modifier.focusProperties { canFocus = false },
                                    checked = AllSettings.imeMagnifierAutoShow.state,
                                    onCheckedChange = {
                                        AllSettings.imeMagnifierAutoShow.save(
                                            !AllSettings.imeMagnifierAutoShow.state
                                        )
                                    }
                                )
                            }
                        },
                        onClick = {
                            AllSettings.imeMagnifierAutoShow.save(
                                !AllSettings.imeMagnifierAutoShow.state
                            )
                        }
                    )
                }
            }
            IconButton(
                modifier = Modifier
                    .size(40.dp)
                    .focusProperties { canFocus = false },
                onClick = onClose,
            ) {
                Icon(
                    modifier = Modifier.size(18.dp),
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.generic_close)
                )
            }
        }
    }
}

/**
 * 让VMActivity进入运行游戏模式
 * @param version 指定版本
 */
fun runGame(
    context: Context,
    version: Version,
    account: Account,
) {
    startGameService(context)
    val intent = Intent(context, VMActivity::class.java).apply {
        putExtra(INTENT_RUN_GAME, true)
        putExtra(INTENT_GAME_CONFIG, LaunchConfig(version, account))
        //Tokito Launcher: when the player tapped PLAY (the loading screen counts the time from it)
        putExtra(TokitoBoot.INTENT_PRESS_MS, TokitoBoot.pressMs)
    }
    context.startActivity(intent)
}

/**
 * 让VMActivity进入运行Jar模式
 * @param jarFile 指定 jar 文件
 * @param jreName 指定使用的 Java 环境，null 则为自动选择
 * @param customArgs 指定 jvm 参数
 */
fun runJar(
    context: Context,
    jarFile: File,
    jreName: String? = null,
    customArgs: String? = null
) {
    RuntimesManager.getExactJreName(8) ?: run {
        Toast.makeText(context, R.string.multirt_no_java_8, Toast.LENGTH_SHORT).show()
        return
    }

    val jvmArgsPrefix = customArgs?.let { "$it " } ?: ""
    val jvmArgs = "$jvmArgsPrefix-jar ${jarFile.absolutePath}"

    val jvmLaunchInfo = JvmLaunchInfo(
        jvmArgs = jvmArgs,
        jreName = jreName
    )

    startGameService(context)

    val intent = Intent(context, VMActivity::class.java).apply {
        putExtra(INTENT_RUN_JAR, true)
        putExtra(INTENT_JAR_INFO, jvmLaunchInfo)
    }
    context.startActivity(intent)
}

private fun startGameService(context: Context) {
    runCatching {
        //应用处于后台等受限状态时系统会拒绝启动，此时无需保活，忽略即可
        context.startService(Intent(context, GameService::class.java))
    }
}
