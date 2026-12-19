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
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.platform.LocalView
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
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.jakewharton.processphoenix.ProcessPhoenix
import com.movtery.inputmap.keycodes.LwjglGlfwKeycode
import com.movtery.zalithlauncher.BuildKeys
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.bridge.CURSOR_DISABLED
import com.movtery.zalithlauncher.bridge.FliteTts
import com.movtery.zalithlauncher.bridge.LoggerBridge
import com.movtery.zalithlauncher.bridge.ZLBridge
import com.movtery.zalithlauncher.bridge.ZLBridgeStates
import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.input.AWTCharSender
import com.movtery.zalithlauncher.game.input.CharacterSenderStrategy
import com.movtery.zalithlauncher.game.input.LWJGLCharSender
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
import com.movtery.zalithlauncher.game.multirt.RuntimesManager
import com.movtery.zalithlauncher.game.plugin.PluginLoader
import com.movtery.zalithlauncher.game.renderer.Renderers
import com.movtery.zalithlauncher.game.sdl.SdlBridge
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.note_weaver.ui.NoteWeaverPanel
import com.movtery.zalithlauncher.setting.ControlSettings
import com.movtery.zalithlauncher.setting.GameUiSettings
import com.movtery.zalithlauncher.setting.MiscSettings
import com.movtery.zalithlauncher.setting.RendererSettings
import com.movtery.zalithlauncher.setting.enums.ResolutionRule
import com.movtery.zalithlauncher.terracotta.TerracottaVPNService
import com.movtery.zalithlauncher.ui.base.BaseAppCompatActivity
import com.movtery.zalithlauncher.ui.base.ObserveFullScreenSetting
import com.movtery.zalithlauncher.ui.components.rememberBoxSize
import com.movtery.zalithlauncher.ui.control.input.HidableInputLayout
import com.movtery.zalithlauncher.ui.control.input.InputMagnifier
import com.movtery.zalithlauncher.ui.control.input.InputMagnifierState
import com.movtery.zalithlauncher.ui.control.input.TextInputMode
import com.movtery.zalithlauncher.ui.control.mouse.LocalMouseCapture
import com.movtery.zalithlauncher.ui.control.mouse.MouseCaptureController
import com.movtery.zalithlauncher.ui.control.mouse.isMouseSource
import com.movtery.zalithlauncher.ui.control.mouse.rememberTextInputActive
import com.movtery.zalithlauncher.ui.screens.EmptyLoadingScreen
import com.movtery.zalithlauncher.ui.screens.game.elements.OpenFolderLayer
import com.movtery.zalithlauncher.ui.screens.game.elements.OpenFolderOperation
import com.movtery.zalithlauncher.ui.theme.ZalithLauncherTheme
import com.movtery.zalithlauncher.ui.theme.backgroundColor
import com.movtery.zalithlauncher.ui.toAndroidString
import com.movtery.zalithlauncher.utils.computeGameDisplayLayout
import com.movtery.zalithlauncher.utils.computeGameRenderSize
import com.movtery.zalithlauncher.utils.getDisplayFriendlyRes
import com.movtery.zalithlauncher.utils.getParcelableSafely
import com.movtery.zalithlauncher.utils.rememberGameRenderSize
import com.movtery.zalithlauncher.viewmodel.ErrorViewModel
import com.movtery.zalithlauncher.viewmodel.EventViewModel
import com.movtery.zalithlauncher.viewmodel.GamepadViewModel
import com.movtery.zalithlauncher.viewmodel.NoteWeaverOperation
import com.movtery.zalithlauncher.viewmodel.NoteWeaverViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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

/** 初始化状态操作流程 */
sealed interface VMOperation {
    /** 初始化数据中 */
    data object Loading : VMOperation
    /** 初始化完成，进入布局阶段 */
    data class Layout(val session: LaunchSession) : VMOperation
}

/** 串行化进程内的重型初始化，覆盖 Activity 重建和多实例并发。 */
private val vmInitializationMutex = Mutex()

/**
 * 一些关键状态须在此存放
 */
class VMViewModel : ViewModel() {
    var isRunning = false

    /**
     * 是否允许VMActivity处理按键
     */
    var keyHandle by mutableStateOf(true)

    private val _screenSize = MutableStateFlow(IntSize.Zero)
    /** 屏幕大小 */
    val screenSize = _screenSize.asStateFlow()

    fun updateScreenSize(value: IntSize) {
        _screenSize.value = value
    }

    suspend fun awaitValidScreenSize(): IntSize {
        return screenSize.first { it.width > 0 && it.height > 0 }
    }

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

    private val _operation = MutableStateFlow<VMOperation>(VMOperation.Loading)
    val operation = _operation.asStateFlow()

    val currentLayout: VMOperation.Layout?
        get() = operation.value as? VMOperation.Layout

    /**
     * 在后台构建 Session
     *
     * 只有所有启动前置条件完成后，才能通过 [publishSession] 发布
     */
    suspend fun createSession(
        activity: VMActivity,
        bundle: Bundle,
        errorViewModel: ErrorViewModel,
        eventViewModel: EventViewModel,
        gamepadViewModel: GamepadViewModel,
        exitListener: (Int, Boolean) -> Unit,
    ): LaunchSession {
        return when {
            bundle.getBoolean(INTENT_RUN_GAME) -> {
                val config: LaunchConfig = bundle.getParcelableSafely(INTENT_GAME_CONFIG, LaunchConfig::class.java)
                    ?: throw IllegalStateException("No launch config has been set.")

                val launcher = GameLauncher(
                    activity = activity,
                    config = config,
                    onExit = { code, isSignal ->
                        if (code == 0) {
                            val finishedCount = MiscSettings.finishedGame.getValue()
                            if (finishedCount < Int.MAX_VALUE)  {
                                MiscSettings.finishedGame.save(finishedCount + 1)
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
                // 初始化渲染器设置
                launcher.initRendererConfig()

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

    /** 在主线程原子发布已完全初始化的 [LaunchSession] */
    fun publishSession(session: LaunchSession): VMOperation.Layout {
        currentLayout?.let { return it } // 已经初始化完成了，拒绝本次发布
        return VMOperation.Layout(session).also { layout ->
            _operation.value = layout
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

class VMActivity : BaseAppCompatActivity(), SurfaceTextureListener {
    override fun isIgnoreNotch(): Boolean = RendererSettings.gameFullScreen.getValue()

    private val errorViewModel: ErrorViewModel by viewModels()

    private val eventViewModel: EventViewModel by viewModels()
    /**
     * 手柄状态存储 ViewModel
     */
    private val gamepadViewModel: GamepadViewModel by viewModels()

    private val vmViewModel: VMViewModel by viewModels()

    private val noteWeaverViewModel: NoteWeaverViewModel by viewModels()

    /** View used to locate the layout hosting SDL's text input bridge. */
    private var gameTextureView: TextureView? = null
    private var mouseCapture: MouseCaptureController? = null

    // 当前可用的 SurfaceTexture 及其代次，用于取消尚未执行的旧启动尝试
    private var availableSurfaceTexture: SurfaceTexture? = null
    private var surfaceGeneration = 0L
    private var surfaceLaunchJob: Job? = null


    // Loading 期间仅记录窗口状态，CallbackBridge 就绪后再统一同步
    private var nativeWindowFocused = 0
    private var nativeWindowHovered = 0


    private var magnifierBitmap: Bitmap? = null
    private var magnifierFrame by mutableStateOf<ImageBitmap?>(null)
    private var magnifierFrameVersion by mutableLongStateOf(0L)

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
        noteWeaverViewModel.attach(this)

        //启动前台服务，防止后台网络中断
        runCatching {
            //应用处于后台等受限状态时系统会拒绝启动，此时无需保活，忽略即可
            startService(Intent(this, GameService::class.java))
        }

        window?.apply {
            setBackgroundDrawable(NativeColor.BLACK.toDrawable())
            if (RendererSettings.sustainedPerformance.getValue()) {
                setSustainedPerformanceMode(true)
            }
            addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) // 防止系统息屏
        }

        getSystemService(DisplayManager::class.java)?.registerDisplayListener(displayListener, null)
        applyMaxRefreshRatePolicy()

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
                    is EventViewModel.Event.Game.OpenNoteWeaver -> {
                        noteWeaverViewModel.openPlayer()
                    }
                    is EventViewModel.Event.Game.SwitchIme -> {
                        vmViewModel.textInputMode = event.mode ?: vmViewModel.textInputMode.switch()
                    }
                    is EventViewModel.Event.Game.KeyHandle -> {
                        vmViewModel.keyHandle = event.handle
                        if (!event.handle) mouseCapture?.setGameEnabled(false)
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
                // 真实游戏布局尚未挂载，不能发送或缓存无人接收的返回事件
                if (vmViewModel.currentLayout == null) return
                if (!vmViewModel.keyHandle) return

                eventViewModel.sendEvent(EventViewModel.Event.Game.OnBack)
            }
        })

        //关闭菜单之后，每次启动游戏都提醒，防止部分人误触了不知道怎么解决 >:(
        if (!GameUiSettings.showMenuBall.getValue()) {
            Toast.makeText(
                this@VMActivity,
                getString(R.string.game_menu_option_show_menu_hided),
                Toast.LENGTH_LONG
            ).show()
        }

        setContent {
            ZalithLauncherTheme {
                ObserveFullScreenSetting(RendererSettings.gameFullScreen.state)
                //游戏内菜单切换“请求最高刷新率”后自动重应用策略
                LaunchedEffect(RendererSettings.requestMaxRefreshRate.state) {
                    applyMaxRefreshRatePolicy()
                }

                val operation by vmViewModel.operation.collectAsStateWithLifecycle()
                Screen(operation = operation) { layout ->
                    val view = LocalView.current
                    val capture = remember(view) { MouseCaptureController(view) }
                    val folder by vmViewModel.openFolderOperation.collectAsStateWithLifecycle()
                    val textInputActive = rememberTextInputActive()
                    val allowMouse = vmViewModel.keyHandle && !textInputActive &&
                        vmViewModel.textInputMode == TextInputMode.DISABLE &&
                        noteWeaverViewModel.operation == NoteWeaverOperation.None &&
                        folder == OpenFolderOperation.None
                    DisposableEffect(capture) {
                        mouseCapture = capture
                        onDispose { mouseCapture = null }
                    }
                    SideEffect { capture.setGameEnabled(allowMouse) }
                    CompositionLocalProvider(LocalMouseCapture provides capture) {
                        layout.session.handler.ComposableLayout(vmViewModel.textInputMode)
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

                    OpenFolderLayer(
                        modifier = Modifier.fillMaxSize(),
                        operation = folder,
                        requestClose = {
                            vmViewModel.clearFolder()
                        },
                        lifecycleScope = lifecycleScope
                    )
                }

                NoteWeaverPanel(viewModel = noteWeaverViewModel)
            }
        }

        startInitialization()
    }

    private fun startInitialization() {
        vmViewModel.currentLayout?.let { layout ->
            // 已有操作状态即表示初始化均已完成
            // Activity 重建时只恢复当前实例的回调与 UI
            configureSessionCallbacks(layout.session)
            onSessionReady(layout)
            return // 拒绝再次初始化
        }

        lifecycleScope.launch {
            val (session, logFile) = withContext(Dispatchers.IO) {
                val bundle = intent.extras ?: throw IllegalStateException("Unknown VM launch state!")
                vmInitializationMutex.withLock {
                    // 以下顺序存在依赖，不能并行或提前发布 Session
                    // 加载渲染器
                    Renderers.init()
                    // 加载插件
                    PluginLoader.loadAllPlugins(this@VMActivity, false)
                    refreshData()

                    val session = vmViewModel.createSession(
                        activity = this@VMActivity,
                        bundle = bundle,
                        errorViewModel = errorViewModel,
                        eventViewModel = eventViewModel,
                        gamepadViewModel = gamepadViewModel,
                        exitListener = ::onLauncherExit
                    )

                    val logFile = session.launcher.getLogFile()
                    logFile.parentFile?.mkdirs() // 换过一次日志文件路径，此处创建父目录是必要的
                    if (!logFile.exists() && !logFile.createNewFile()) {
                        throw IOException("Failed to create a new log file")
                    }

                    // 首次触碰 CallbackBridge 会加载 native 库并创建手柄缓冲区，须在后台完成
                    configureSessionCallbacks(session)
                    session to logFile
                }
            }

            ensureActive()

            // LoggerBridge 的初始化必须保持在主线程
            withContext(Dispatchers.Main) {
                LoggerBridge.start(logFile.absolutePath)
            }

            val layout = vmViewModel.publishSession(session)
            onSessionReady(layout)
        }
    }

    private fun configureSessionCallbacks(session: LaunchSession) {
        CallbackBridge.setGraphicOutputListener {
            session.handler.onGraphicOutput()
        }
        CallbackBridge.setDirectGamepadEnableHandler {
            lifecycleScope.launch(Dispatchers.Main) {
                LoggerBridge.append("${BuildKeys.LAUNCHER_IDENTIFIER}: Direct gamepad handler enabled")
            }
        }
    }

    private fun onSessionReady(layout: VMOperation.Layout) {
        refreshTaskDescription()
        applyNativeWindowState()
        //首次 onResume 可能发生在 Loading 期间，此时需要补齐 Handler 的恢复回调
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            layout.session.handler.onResume()
        }
        tryStartGame()
    }

    private fun applyNativeWindowState() {
        if (vmViewModel.currentLayout == null) return
        CallbackBridge.nativeSetWindowAttrib(LwjglGlfwKeycode.GLFW_FOCUSED, nativeWindowFocused)
        CallbackBridge.nativeSetWindowAttrib(LwjglGlfwKeycode.GLFW_HOVERED, nativeWindowHovered)
    }

    private fun onLauncherExit(exitCode: Int, isSignal: Boolean) {
        stopAllService()
        if (exitCode != 0) {
            val session = vmViewModel.currentLayout?.session
                ?: error("LaunchSession not initialized")
            showExitMessage(
                this@VMActivity,
                exitCode,
                isSignal,
                session.launcher.getLogFile().absolutePath
            )
        } else {
            //重启启动器
            ProcessPhoenix.triggerRebirth(this@VMActivity)
        }
    }

    override fun getTaskDescriptionTitle(): String? {
        return vmViewModel.currentLayout?.session?.activityTitle
    }

    override fun onResume() {
        super.onResume()
        nativeWindowFocused = 1
        nativeWindowHovered = 1
        vmViewModel.currentLayout?.session?.handler?.onResume()
        applyNativeWindowState()
        tryStartGame()
    }

    override fun onPause() {
        super.onPause()
        cancelPendingSurfaceLaunch()
        nativeWindowFocused = 0
        nativeWindowHovered = 0
        vmViewModel.currentLayout?.session?.handler?.onPause()
        if (vmViewModel.currentLayout != null) {
            CallbackBridge.resetInputState()
        }
        applyNativeWindowState()
    }

    override fun onStart() {
        super.onStart()
        nativeWindowHovered = 1
        applyNativeWindowState()
    }

    override fun onStop() {
        super.onStop()
        nativeWindowHovered = 0
        applyNativeWindowState()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        nativeWindowFocused = if (hasFocus) 1 else 0
        if (!hasFocus && vmViewModel.currentLayout != null) {
            mouseCapture?.onWindowFocusChanged(false)
            CallbackBridge.resetInputState()
        }
        applyNativeWindowState()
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
            requestRefreshWindowSize(screenSize = vmViewModel.screenSize.value)
        }
    }

    /**
     * 尺寸刷新的参照屏幕尺寸
     * 自定义分辨率下游戏 Surface 不再铺满全屏，其视图尺寸不能作为参照，此时优先使用全屏布局尺寸
     */
    private fun referenceScreenSize(fallback: IntSize): IntSize {
        return vmViewModel.screenSize.value.takeIf { it.width > 0 && it.height > 0 } ?: fallback
    }

    private fun cancelPendingSurfaceLaunch() {
        if (vmViewModel.isRunning) return
        surfaceLaunchJob?.cancel()
        surfaceLaunchJob = null
    }

    /**
     * 汇合 Session、Surface、首次有效尺寸和前台状态，确保首次启动只执行一次。
     */
    private fun tryStartGame() {
        if (vmViewModel.isRunning || surfaceLaunchJob?.isActive == true) return
        val layout = vmViewModel.currentLayout ?: return
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        val surfaceTexture = availableSurfaceTexture ?: return
        val generation = surfaceGeneration

        surfaceLaunchJob = lifecycleScope.launch {
            // 开始启动前获取到有效的屏幕大小
            val screenSize = vmViewModel.awaitValidScreenSize()
            if (!canStartGame(layout, surfaceTexture, generation)) return@launch

            val currentSize = refreshWindowSize(
                screenSize = screenSize,
                handler = layout.session.handler
            )
            if (!canStartGame(layout, surfaceTexture, generation)) return@launch

            // 在确认仍满足条件后，将启动视为已开始
            // 后续 Surface 重建走复用路径
            vmViewModel.isRunning = true
            val surface = Surface(surfaceTexture)
            lifecycleScope.launch(Dispatchers.Default) {
                layout.session.handler.execute(
                    surface = surface,
                    screenSize = currentSize,
                    scope = lifecycleScope
                )
            }
        }
    }

    private fun canStartGame(
        layout: VMOperation.Layout,
        surfaceTexture: SurfaceTexture,
        generation: Long
    ): Boolean {
        return !vmViewModel.isRunning &&
                vmViewModel.currentLayout === layout &&
                availableSurfaceTexture === surfaceTexture &&
                surfaceGeneration == generation &&
                lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
    }

    private var lastWindowSize: IntSize? = null
    private var refreshSizeJob: Job? = null
    private var pendingRefreshSize: IntSize? = null
    /**
     * 事件驱动的窗口尺寸刷新入口
     */
    private fun requestRefreshWindowSize(screenSize: IntSize) {
        if (screenSize.width <= 0 || screenSize.height <= 0) return
        if (!vmViewModel.isRunning || vmViewModel.currentLayout == null) return

        pendingRefreshSize = screenSize
        refreshSizeJob?.cancel()
        refreshSizeJob = lifecycleScope.launch {
            delay(50L.milliseconds)
            val size = pendingRefreshSize ?: return@launch
            val layout = vmViewModel.currentLayout ?: return@launch
            pendingRefreshSize = null
            refreshWindowSize(
                screenSize = size,
                handler = layout.session.handler
            )
        }
    }

    private suspend fun refreshWindowSize(
        screenSize: IntSize,
        handler: AbstractHandler,
    ): IntSize = withContext(Dispatchers.Main) {
        val newSize = when (handler.type) {
            HandlerType.GAME -> computeGameRenderSize(screenSize)
            HandlerType.JVM -> IntSize(
                getDisplayFriendlyRes(screenSize.width, 0.8f),
                getDisplayFriendlyRes(screenSize.height, 0.8f)
            )
        }
        lastWindowSize = newSize

        gameTextureView?.surfaceTexture?.setDefaultBufferSize(newSize.width, newSize.height)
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
        cancelPendingSurfaceLaunch()
        availableSurfaceTexture = null
        surfaceGeneration++
        getSystemService(DisplayManager::class.java)?.unregisterDisplayListener(displayListener)
        stopAllService()
        vmViewModel.currentLayout?.session?.handler?.onDestroy()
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

    override fun onPointerCaptureChanged(hasCapture: Boolean) {
        super.onPointerCaptureChanged(hasCapture)
        mouseCapture?.onCaptureChanged(hasCapture)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val input = mouseCapture?.activeGameInput ?: return super.dispatchTouchEvent(event)
        return input.dispatchWindowTouch(event) { super.dispatchTouchEvent(event) }
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (mouseCapture?.activeGameInput?.onGenericMotion(event) == true) return true
        return super.dispatchGenericMotionEvent(event)
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val layout = vmViewModel.currentLayout ?: return super.dispatchKeyEvent(event)
        if (noteWeaverViewModel.operation != NoteWeaverOperation.None || !vmViewModel.keyHandle) {
            return super.dispatchKeyEvent(event)
        }

        if (mouseCapture?.activeGameInput?.onKey(event) == true) return true

        val isPressed = event.action == KeyEvent.ACTION_DOWN
        val code = ControlSettings.physicalKeyImeCode.flow.value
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
        val handler = layout.session.handler
        if (handler is JVMHandler && event.source.isMouseSource() &&
            event.keyCode == KeyEvent.KEYCODE_BACK && event.device != null
        ) {
            handler.sendMouseRight(isPressed)
            return false
        }
        if (handler.shouldIgnoreKeyEvent(event)) {
            return super.dispatchKeyEvent(event)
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

    /**
     * 已请求的目标刷新率，0 表示未请求
     * DisplayListener 据此判断当前刷新率是否低于请求档位
     */
    private var requestedRefreshRate = 0f

    /** 显示模式变化且当前刷新率低于请求档位时重新选档（如切换分辨率后，同分辨率的最高档位变了） */
    private val displayListener = object : DisplayManager.DisplayListener {
        private var lastRequestAt = 0L

        override fun onDisplayAdded(displayId: Int) {}

        override fun onDisplayRemoved(displayId: Int) {}

        override fun onDisplayChanged(displayId: Int) {
            if (SystemClock.uptimeMillis() - lastRequestAt < 1000L) return // 1 秒冷却防御部分 ROM 频繁回调
            val display = currentDisplay() ?: return
            if (
                display.displayId != displayId ||
                requestedRefreshRate <= 0f ||
                display.mode.refreshRate >= requestedRefreshRate - 0.1f
            ) return
            lastRequestAt = SystemClock.uptimeMillis()
            applyMaxRefreshRatePolicy()
        }
    }

    /** 应用“请求最高刷新率”策略 */
    fun applyMaxRefreshRatePolicy() {
        val display = currentDisplay() ?: return
        if (!RendererSettings.requestMaxRefreshRate.getValue()) {
            requestedRefreshRate = 0f
            setPreferredDisplayModeId(0)
            return
        }
        val best = maxRefreshRateMode(display)
        requestedRefreshRate = best.refreshRate
        setPreferredDisplayModeId(best.modeId)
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

    /** modeId 传 0 表示清除窗口的显示模式偏好 */
    private fun setPreferredDisplayModeId(modeId: Int) {
        val attributes = window.attributes
        if (attributes.preferredDisplayModeId == modeId) return
        attributes.preferredDisplayModeId = modeId
        window.attributes = attributes
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        surfaceGeneration++
        availableSurfaceTexture = surface

        val nativeSurface = Surface(surface)
        SdlBridge.prepareSurface(this, nativeSurface, gameTextureView?.parent as? ViewGroup, surface)

        val layout = vmViewModel.currentLayout
        if (vmViewModel.isRunning) {
            val runningLayout = layout ?: error("Running game without a launch session")
            ZLBridge.setupBridgeWindow(nativeSurface)
            // surface 重建后新 SurfaceTexture 的渲染 buffer 回落视图尺寸，须重新恢复渲染状态；
            // 复用分支若不重置销毁标记，后续尺寸回调会被持续阻塞，错位状态将无法自愈
            runningLayout.session.handler.mIsSurfaceDestroyed = false
            requestRefreshWindowSize(screenSize = referenceScreenSize(fallback = IntSize(width, height)))
            return
        }

        layout?.session?.handler?.mIsSurfaceDestroyed = false
        tryStartGame()
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        val handler = vmViewModel.currentLayout?.session?.handler ?: return
        if (handler.mIsSurfaceDestroyed || !vmViewModel.isRunning) return
        requestRefreshWindowSize(screenSize = referenceScreenSize(fallback = IntSize(width, height)))
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        surfaceGeneration++
        if (availableSurfaceTexture === surface) availableSurfaceTexture = null
        cancelPendingSurfaceLaunch()

        val nativeSurface = SDLSurface.getNativeSurface()
        if (SdlBridge.beginSurfaceDestroy(surface, nativeSurface)) {
            if (SdlBridge.sdlEnabled) {
                SDLActivity.getSDLSurface()?.surfaceDestroyed()
            }
            SdlBridge.unregisterSurface(nativeSurface)
        }
        vmViewModel.currentLayout?.session?.handler?.mIsSurfaceDestroyed = true
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
        captureMagnifierFrame()
    }

    @Composable
    private fun Screen(
        operation: VMOperation,
        content: @Composable (VMOperation.Layout) -> Unit
    ) {
        val imeInsets = WindowInsets.ime
        val layout = operation as? VMOperation.Layout
        val inputArea = layout?.session?.handler?.inputArea?.collectAsStateWithLifecycle()?.value
        val density = LocalDensity.current

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            val screenSize = rememberBoxSize()

            val changed by vmViewModel.onConfigurationChanged.collectAsStateWithLifecycle()
            LaunchedEffect(screenSize, changed) {
                vmViewModel.updateScreenSize(screenSize)
                if (changed) {
                    requestRefreshWindowSize(screenSize = screenSize)
                    vmViewModel.onConfigurationChanged(false)
                }
            }

            //游戏模式下使用自定义分辨率时，游戏画面等比缩放居中显示（黑边）
            val letterboxed = layout?.session?.handler?.type == HandlerType.GAME &&
                    RendererSettings.resolutionRule.state == ResolutionRule.CUSTOM
            val renderSize = rememberGameRenderSize(screenSize)
            val displaySize = if (letterboxed) computeGameDisplayLayout(screenSize, renderSize).displaySize else screenSize

            AndroidView(
                modifier = Modifier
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
                    },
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
                    }.also { texture ->
                        gameTextureView = texture
                    }
                }
            )

            when (operation) {
                VMOperation.Loading -> {
                    EmptyLoadingScreen(
                        modifier = Modifier.background(backgroundColor())
                    )
                }
                is VMOperation.Layout -> {
                    content(operation)
                }
            }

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
                                    checked = ControlSettings.imeMagnifierAutoShow.state,
                                    onCheckedChange = {
                                        ControlSettings.imeMagnifierAutoShow.save(
                                            !ControlSettings.imeMagnifierAutoShow.flow.value
                                        )
                                    }
                                )
                            }
                        },
                        onClick = {
                            ControlSettings.imeMagnifierAutoShow.save(
                                !ControlSettings.imeMagnifierAutoShow.flow.value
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
