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

package com.movtery.zalithlauncher.ui.screens.content

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.entryProvider
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.context.COPY_LABEL_ACCOUNT_UUID
import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.account.AccountsManager
import com.movtery.zalithlauncher.game.account.auth_server.data.AuthServer
import com.movtery.zalithlauncher.game.account.isMicrosoftAccount
import com.movtery.zalithlauncher.game.account.isMicrosoftLogging
import com.movtery.zalithlauncher.game.account.wardrobe.cape.AccountCapeStore
import com.movtery.zalithlauncher.game.account.wardrobe.skin.AccountSkinStore
import com.movtery.zalithlauncher.game.account.wardrobe.skin.ResolvedAccountSkin
import com.movtery.zalithlauncher.game.account.wardrobe.skin.toArmModel
import com.movtery.zalithlauncher.game.download.addon.platform.Platform
import com.movtery.zalithlauncher.game.download.addon.platform.PlatformClasses
import com.movtery.zalithlauncher.ui.AndroidStringText
import com.movtery.zalithlauncher.ui.androidText
import com.movtery.zalithlauncher.ui.base.BaseScreen
import com.movtery.zalithlauncher.ui.components.AnimatedDirection
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.components.PetModelView
import com.movtery.zalithlauncher.ui.components.ScalingActionButton
import com.movtery.zalithlauncher.ui.components.SimpleAlertDialog
import com.movtery.zalithlauncher.ui.components.SimpleEditDialog
import com.movtery.zalithlauncher.ui.components.SimpleListDialog
import com.movtery.zalithlauncher.ui.components.SimpleListItem
import com.movtery.zalithlauncher.ui.components.animated
import com.movtery.zalithlauncher.ui.components.rememberAnimatedContext
import com.movtery.zalithlauncher.ui.screens.NestedNavDisplay
import com.movtery.zalithlauncher.ui.screens.NestedNavKey
import com.movtery.zalithlauncher.ui.screens.NormalNavKey
import com.movtery.zalithlauncher.ui.screens.TitledNavKey
import com.movtery.zalithlauncher.ui.screens.content.account.AccountList
import com.movtery.zalithlauncher.ui.screens.content.account.WardrobeCabinet
import com.movtery.zalithlauncher.ui.screens.content.account.WardrobeCapeUiState
import com.movtery.zalithlauncher.ui.screens.content.account.WardrobeContent
import com.movtery.zalithlauncher.ui.screens.content.account.WardrobeShellUiState
import com.movtery.zalithlauncher.ui.screens.content.account.WardrobeSkinUiState
import com.movtery.zalithlauncher.ui.screens.content.elements.AccountOperation
import com.movtery.zalithlauncher.ui.screens.content.elements.LocalLoginDialog
import com.movtery.zalithlauncher.ui.screens.content.elements.LocalLoginOperation
import com.movtery.zalithlauncher.ui.screens.content.elements.LoginMenuDialog
import com.movtery.zalithlauncher.ui.screens.content.elements.LoginMenuOperation
import com.movtery.zalithlauncher.ui.screens.content.elements.MicrosoftLoginMethodDialog
import com.movtery.zalithlauncher.ui.screens.content.elements.MicrosoftLoginOperation
import com.movtery.zalithlauncher.ui.screens.content.elements.MicrosoftLoginTipDialog
import com.movtery.zalithlauncher.ui.screens.content.elements.MicrosoftReloginDialog
import com.movtery.zalithlauncher.ui.screens.content.elements.OtherAccountReloginDialog
import com.movtery.zalithlauncher.ui.screens.content.elements.OtherLoginOperation
import com.movtery.zalithlauncher.ui.screens.content.elements.OtherServerLoginDialog
import com.movtery.zalithlauncher.ui.screens.content.elements.ServerOperation
import com.movtery.zalithlauncher.ui.screens.navigateTo
import com.movtery.zalithlauncher.ui.screens.onBack
import com.movtery.zalithlauncher.ui.screens.rememberTransitionSpec
import com.movtery.zalithlauncher.utils.copyText
import com.movtery.zalithlauncher.utils.logging.Logger
import com.movtery.zalithlauncher.viewmodel.AccountManageIntent
import com.movtery.zalithlauncher.viewmodel.AccountManageViewModel
import com.movtery.zalithlauncher.viewmodel.ErrorViewModel
import com.movtery.zalithlauncher.viewmodel.EventViewModel
import com.movtery.zalithlauncher.viewmodel.ScreenBackStackViewModel
import com.movtery.zalithlauncher.viewmodel.WardrobeEvent
import com.movtery.zalithlauncher.viewmodel.WardrobeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "AccountManageScreen"

/**
 * 封装账号界面 UI 交互的回调函数
 * 
 * @property onIntent 发送 MVI Intent 到 ViewModel
 * @property openLink 打开外部链接
 * @property backToMainScreen 返回主界面
 * @property navigateToWeb 导航到应用内浏览器界面
 * @property checkIfInWebScreen 检查当前是否在浏览器界面中（用于微软登录逻辑判断）
 * @property formatError 格式化异常为本地化字符串
 * @property submitError 提交错误到全局错误展示系统
 */
private data class AccountActions(
    val onIntent: (AccountManageIntent) -> Unit,
    val openLink: (url: String) -> Unit,
    val backToMainScreen: () -> Unit,
    val navigateToWeb: (url: String) -> Unit,
    val checkIfInWebScreen: () -> Boolean,
    val formatError: (Throwable) -> AndroidStringText,
    val submitError: (ErrorViewModel.ThrowableMessage) -> Unit,
)

/**
 * 进入账号管理器时，可附加的打开登录菜单选项
 */
enum class FirstLoginMenu {
    /** 不打开菜单 */
    NONE,
    /** 打开微软登录菜单 */
    MICROSOFT,
    /** 打开总登录菜单 */
    NORMAL
}

/**
 * 账号管理主界面
 *
 * @param backStackViewModel 屏幕堆栈管理器
 * @param backToMainScreen 返回主屏幕的回调
 * @param openLink 外部链接跳转回调
 * @param submitError 全局错误提交回调
 */
@Composable
fun AccountManageScreen(
    key: NestedNavKey.AccountManager,
    backStackViewModel: ScreenBackStackViewModel,
    backToMainScreen: () -> Unit,
    openLink: (url: String) -> Unit,
    submitError: (ErrorViewModel.ThrowableMessage) -> Unit,
    eventViewModel: EventViewModel
) {
    val viewModel: AccountManageViewModel = hiltViewModel { factory: AccountManageViewModel.Factory ->
        factory.create(eventViewModel, submitError)
    }
    val wardrobeViewModel: WardrobeViewModel = hiltViewModel { factory: WardrobeViewModel.Factory ->
        factory.create(eventViewModel, submitError)
    }

    val loginUiState by viewModel.loginUiState.collectAsStateWithLifecycle()
    val profileUiState by viewModel.profileUiState.collectAsStateWithLifecycle()
    val operationUiState by viewModel.operationUiState.collectAsStateWithLifecycle()

    val actions = remember(
        viewModel,
        backToMainScreen,
        openLink,
        backStackViewModel,
        submitError
    ) {
        AccountActions(
            onIntent = viewModel::onIntent,
            openLink = openLink,
            backToMainScreen = backToMainScreen,
            navigateToWeb = { url -> backStackViewModel.mainScreen.backStack.navigateToWeb(url) },
            checkIfInWebScreen = { backStackViewModel.mainScreen.currentKey is NormalNavKey.WebScreen },
            formatError = { th -> viewModel.formatAccountError(th) },
            submitError = submitError,
        )
    }

    LaunchedEffect(Unit) {
        when (key.loginMenu) {
            FirstLoginMenu.NONE -> {}
            FirstLoginMenu.MICROSOFT -> {
                actions.onIntent(AccountManageIntent.UpdateMicrosoftLoginOp(MicrosoftLoginOperation.Tip))
            }
            FirstLoginMenu.NORMAL -> {
                actions.onIntent(AccountManageIntent.UpdateLoginMenuOp(LoginMenuOperation.Login))
            }
        }
    }

    BaseScreen(
        screenKey = key,
        currentKey = backStackViewModel.mainScreen.currentKey
    ) { isVisible ->
        AccountManageContent(
            key = key,
            backStackViewModel = backStackViewModel,
            isVisible = isVisible,
            loginUiState = loginUiState,
            profileUiState = profileUiState,
            operationUiState = operationUiState,
            wardrobeViewModel = wardrobeViewModel,
            actions = actions
        )
    }
}

/**
 * 账号管理界面的实际内容布局
 */
@Composable
private fun AccountManageContent(
    key: NestedNavKey.AccountManager,
    backStackViewModel: ScreenBackStackViewModel,
    isVisible: Boolean,
    loginUiState: AccountManageViewModel.LoginUiState,
    profileUiState: AccountManageViewModel.ProfileUiState,
    operationUiState: AccountManageViewModel.OperationUiState,
    wardrobeViewModel: WardrobeViewModel,
    actions: AccountActions
) {
    val contentKey = key.backStack.lastOrNull()
    val wardrobeShellState by wardrobeViewModel.shellUiState.collectAsStateWithLifecycle()
    val wardrobeSkinState by wardrobeViewModel.skins.uiState.collectAsStateWithLifecycle()
    val wardrobeCapeState by wardrobeViewModel.capes.uiState.collectAsStateWithLifecycle()
    val wardrobeMode = contentKey is NormalNavKey.AccountManager.Wardrobe
    val activeShellState = wardrobeShellState.takeIf { wardrobeMode }
    val activeSkinState = wardrobeSkinState.takeIf { wardrobeMode }
    val activeCapeState = wardrobeCapeState.takeIf { wardrobeMode }

    // 跨域事件：凭据不可恢复时进入微软重新登录流程
    LaunchedEffect(wardrobeViewModel, actions) {
        wardrobeViewModel.events.collect { event ->
            when (event) {
                is WardrobeEvent.ReloginRequired ->
                    actions.onIntent(
                        AccountManageIntent.UpdateAccountOp(AccountOperation.OnRelogin(event.account))
                    )
            }
        }
    }

    val openProjectPage = { projectId: String, platform: Platform ->
        backStackViewModel.mainScreen.removeAndNavigateTo(
            NestedNavKey.AddonInfo::class,
            NestedNavKey.AddonInfo(platform, projectId, PlatformClasses.MOD)
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        if (wide) {
            Row(modifier = Modifier.fillMaxSize()) {
                ActionsLayout(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(all = 12.dp)
                        .weight(3f),
                    isVisible = isVisible,
                    currentAccount = profileUiState.currentAccount,
                    shellState = activeShellState,
                    skinState = activeSkinState,
                    capeState = activeCapeState,
                    onApplyWardrobe = wardrobeViewModel::applyCurrentSelection,
                    actions = actions
                )
                AccountNavigation(
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(7f),
                    key = key,
                    mainScreenKey = backStackViewModel.mainScreen.currentKey,
                    onExit = { onBack(backStackViewModel.mainScreen.backStack) },
                    profileUiState = profileUiState,
                    wardrobeViewModel = wardrobeViewModel,
                    shellState = wardrobeShellState,
                    onOpenProjectPage = openProjectPage,
                    actions = actions
                )
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                ActionsLayout(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(all = 12.dp)
                        .weight(2f),
                    isVisible = isVisible,
                    currentAccount = profileUiState.currentAccount,
                    shellState = activeShellState,
                    skinState = activeSkinState,
                    capeState = activeCapeState,
                    onApplyWardrobe = wardrobeViewModel::applyCurrentSelection,
                    actions = actions
                )
                AccountNavigation(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp)
                        .weight(3f),
                    key = key,
                    mainScreenKey = backStackViewModel.mainScreen.currentKey,
                    onExit = { onBack(backStackViewModel.mainScreen.backStack) },
                    profileUiState = profileUiState,
                    wardrobeViewModel = wardrobeViewModel,
                    shellState = wardrobeShellState,
                    onOpenProjectPage = openProjectPage,
                    actions = actions
                )
            }
        }
    }

    LoginMenuOperation(loginUiState.menuOp, actions, profileUiState.authServers)
    MicrosoftLoginOperation(loginUiState.microsoftOp, actions)
    LocalLoginOperation(loginUiState.localOp, actions)
    OtherLoginOperation(loginUiState.otherOp, actions)
    ServerTypeOperation(operationUiState.serverOp, actions)
    AccountOperation(operationUiState.accountOp, actions)
}

/**
 * 左侧登录方式菜单组件
 */
@Composable
private fun ActionsLayout(
    isVisible: Boolean,
    modifier: Modifier = Modifier,
    currentAccount: Account?,
    shellState: WardrobeShellUiState?,
    skinState: WardrobeSkinUiState?,
    capeState: WardrobeCapeUiState?,
    onApplyWardrobe: () -> Unit,
    actions: AccountActions
) {
    val ctx = rememberAnimatedContext(isVisible = isVisible)
    val context = LocalContext.current
    val account = shellState?.account ?: currentAccount
    val refreshWardrobe by AccountsManager.refreshWardrobe.collectAsStateWithLifecycle()
    val accountSkin by produceState<ResolvedAccountSkin?>(null, account, refreshWardrobe) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                account?.let(AccountSkinStore::currentSkin)
            }.onFailure {
                Logger.error(TAG, "Failed to resolve the account skin", it)
            }.getOrNull()
        }
    }

    Column(
        modifier = modifier
            .animated(ctx, from = AnimatedDirection.Left)
            .fillMaxHeight()
    ) {
        val previewBytes = shellState?.preview?.bytes
        val previewFile = shellState?.preview?.file
        val previewAsset = shellState?.preview?.assetPath

        val skinStamp = previewFile?.lastModified()
        var skinBytes by remember { mutableStateOf<ByteArray?>(null) }
        LaunchedEffect(previewBytes, previewFile, previewAsset, accountSkin, skinStamp) {
            skinBytes = withContext(Dispatchers.IO) {
                when {
                    previewBytes != null -> previewBytes
                    previewAsset != null -> context.assets.open(previewAsset).use { it.readBytes() }
                    previewFile?.isFile == true -> previewFile.readBytes()
                    else -> accountSkin?.bytes
                }
            }
        }

        val previewShowCape = shellState?.preview?.showCape != false
        val previewCapeFile = shellState?.preview?.capeFile
        var capeBytes by remember { mutableStateOf<ByteArray?>(null) }
        LaunchedEffect(account, refreshWardrobe, previewShowCape, previewCapeFile) {
            capeBytes = withContext(Dispatchers.IO) {
                when {
                    !previewShowCape -> null
                    previewCapeFile != null -> previewCapeFile.takeIf { it.isFile }?.readBytes()
                    else -> account?.let {
                        runCatching { AccountCapeStore.currentCape(it)?.bytes }
                            .onFailure { e -> Logger.error(TAG, "Failed to resolve the account cape", e) }
                            .getOrNull()
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val armModel = if (shellState != null) {
                shellState.preview.model.toArmModel()
            } else {
                accountSkin?.model?.toArmModel()
            }

            val previewYaw = if (
                shellState?.cabinet == WardrobeCabinet.CAPE &&
                capeState?.selectedCapeSlot != null
            ) {
                // 首次选中披风槽后转到背后左斜侧身
                Math.toRadians(215.0).toFloat()
            } else {
                // 切换回皮肤库页面时重置视角
                Math.toRadians(35.0).toFloat()
            }

            PetModelView(
                modifier = Modifier.fillMaxSize(),
                skin = skinBytes,
                cape = capeBytes,
                arm = armModel,
                yaw = previewYaw,
                nameTag = if (shellState != null) account?.username else null,
                nameTagClearance = shellState != null
            )
        }

        AnimatedContent(
            targetState = shellState == null,
            modifier = Modifier.fillMaxWidth(),
            label = "AccountWardrobeAction"
        ) { accountMode ->
            if (accountMode) { // “添加账号”
                ScalingActionButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        actions.onIntent(AccountManageIntent.UpdateLoginMenuOp(LoginMenuOperation.Login))
                    }
                ) {
                    MarqueeText(text = stringResource(R.string.account_add_new_account))
                }
            } else if (shellState != null) { // “应用”
                ScalingActionButton(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = when (shellState.cabinet) {
                        // 当前皮肤槽是否可以应用
                        WardrobeCabinet.SKIN -> {
                            skinState?.selectedSlotAllowed == true &&
                                    skinState.selectedSlot?.inUse == false
                        }
                        // 当前披风槽是否可以应用
                        WardrobeCabinet.CAPE -> {
                            capeState?.selectedCapeAllowed == true &&
                                    capeState.selectedCapeSlot?.inUse == false
                        }
                    } && skinState?.applying != true && capeState?.applying != true,
                    onClick = onApplyWardrobe
                ) {
                    val isApplying = (skinState?.applying == true || capeState?.applying == true) &&
                            account?.isMicrosoftAccount() == true
                    AnimatedContent(
                        targetState = isApplying,
                        label = "WardrobeApplyProgress"
                    ) { applying ->
                        if (applying) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            )
                        } else {
                            MarqueeText(text = stringResource(R.string.generic_apply))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LoginMenuOperation(
    operation: LoginMenuOperation,
    actions: AccountActions,
    authServers: List<AuthServer>
) {
    when (operation) {
        LoginMenuOperation.None -> {}
        LoginMenuOperation.Login -> {
            LoginMenuDialog(
                onDismissRequest = {
                    actions.onIntent(
                        AccountManageIntent.UpdateLoginMenuOp(LoginMenuOperation.None)
                    )
                },
                authServers = authServers,
                onMicrosoftLogin = {
                    if (!isMicrosoftLogging()) {
                        actions.onIntent(
                            AccountManageIntent.UpdateMicrosoftLoginOp(
                                MicrosoftLoginOperation.Tip
                            )
                        )
                    }
                },
                onLocalLogin = {
                    actions.onIntent(AccountManageIntent.UpdateLocalLoginOp(LocalLoginOperation.Edit))
                },
                onAuthServerLogin = { server ->
                    actions.onIntent(
                        AccountManageIntent.UpdateOtherLoginOp(
                            OtherLoginOperation.OnLogin(server)
                        )
                    )
                },
                onAddAuthServer = {
                    actions.onIntent(AccountManageIntent.UpdateServerOp(ServerOperation.AddNew))
                },
                onDeleteAuthServer = { server ->
                    actions.onIntent(
                        AccountManageIntent.UpdateServerOp(
                            ServerOperation.Delete(server)
                        )
                    )
                }
            )
        }
    }
}

/**
 * 微软登录相关逻辑处理
 */
@Composable
private fun MicrosoftLoginOperation(
    operation: MicrosoftLoginOperation,
    actions: AccountActions
) {
    when (operation) {
        is MicrosoftLoginOperation.None -> {}
        is MicrosoftLoginOperation.Tip -> {
            MicrosoftLoginTipDialog(
                onDismissRequest = {
                    actions.onIntent(
                        AccountManageIntent.UpdateMicrosoftLoginOp(
                            MicrosoftLoginOperation.None
                        )
                    )
                },
                onConfirm = {
                    actions.onIntent(
                        AccountManageIntent.UpdateMicrosoftLoginOp(
                            MicrosoftLoginOperation.SelectBrowser
                        )
                    )
                },
                openLink = actions.openLink
            )
        }
        is MicrosoftLoginOperation.SelectBrowser -> {
            MicrosoftLoginMethodDialog(
                onDismissRequest = {
                    actions.onIntent(
                        AccountManageIntent.UpdateMicrosoftLoginOp(
                            MicrosoftLoginOperation.None
                        )
                    )
                },
                onSystemBrowser = {
                    actions.onIntent(
                        AccountManageIntent.PerformMicrosoftLogin(
                            useSystemBrowser = true,
                            toWeb = actions.navigateToWeb,
                            toSystemBrowser = actions.openLink,
                            backToMain = actions.backToMainScreen,
                            checkIfInWebScreen = actions.checkIfInWebScreen
                        )
                    )
                },
                onInternalBrowser = {
                    actions.onIntent(
                        AccountManageIntent.PerformMicrosoftLogin(
                            useSystemBrowser = false,
                            toWeb = actions.navigateToWeb,
                            toSystemBrowser = actions.openLink,
                            backToMain = actions.backToMainScreen,
                            checkIfInWebScreen = actions.checkIfInWebScreen
                        )
                    )
                }
            )
        }
    }
}

/**
 * 离线账号登录相关逻辑处理
 */
@Composable
private fun LocalLoginOperation(
    operation: LocalLoginOperation,
    actions: AccountActions
) {
    when (operation) {
        is LocalLoginOperation.None -> {}
        is LocalLoginOperation.Edit -> {
            LocalLoginDialog(
                onDismissRequest = {
                    actions.onIntent(
                        AccountManageIntent.UpdateLocalLoginOp(
                            LocalLoginOperation.None
                        )
                    )
                },
                onConfirm = { isInvalid, name, uuid ->
                    val nextOp = if (isInvalid) LocalLoginOperation.Alert(
                        name,
                        uuid
                    ) else LocalLoginOperation.Create(name, uuid)
                    actions.onIntent(AccountManageIntent.UpdateLocalLoginOp(nextOp))
                },
                openLink = actions.openLink
            )
        }

        is LocalLoginOperation.Create -> {
            LaunchedEffect(operation) {
                actions.onIntent(
                    AccountManageIntent.CreateLocalAccount(
                        operation.userName,
                        operation.userUUID
                    )
                )
            }
        }

        is LocalLoginOperation.Alert -> {
            SimpleAlertDialog(
                title = stringResource(R.string.account_supporting_username_invalid_title),
                text = {
                    Text(text = stringResource(R.string.account_supporting_username_invalid_local_message_hint1))
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.account_supporting_username_invalid_local_message_hint2),
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = stringResource(R.string.account_supporting_username_invalid_local_message_hint3))
                    Text(text = stringResource(R.string.account_supporting_username_invalid_local_message_hint4))
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.account_supporting_username_invalid_local_message_hint5),
                        fontWeight = FontWeight.Bold
                    )
                },
                confirmText = stringResource(R.string.account_supporting_username_invalid_still_use),
                onConfirm = {
                    actions.onIntent(
                        AccountManageIntent.UpdateLocalLoginOp(
                            LocalLoginOperation.Create(operation.userName, operation.userUUID)
                        )
                    )
                },
                onCancel = {
                    actions.onIntent(
                        AccountManageIntent.UpdateLocalLoginOp(
                            LocalLoginOperation.None
                        )
                    )
                }
            )
        }
    }
}

/**
 * 第三方验证服务器登录逻辑处理
 */
@Composable
private fun OtherLoginOperation(
    operation: OtherLoginOperation,
    actions: AccountActions
) {
    when (operation) {
        is OtherLoginOperation.None -> {}
        is OtherLoginOperation.OnLogin -> {
            OtherServerLoginDialog(
                server = operation.server,
                onRegisterClick = { url ->
                    actions.openLink(url)
                    actions.onIntent(AccountManageIntent.UpdateOtherLoginOp(OtherLoginOperation.None))
                },
                onDismissRequest = {
                    actions.onIntent(
                        AccountManageIntent.UpdateOtherLoginOp(
                            OtherLoginOperation.None
                        )
                    )
                },
                onConfirm = { email, password ->
                    actions.onIntent(AccountManageIntent.UpdateOtherLoginOp(OtherLoginOperation.None))
                    actions.onIntent(
                        AccountManageIntent.LoginWithOtherServer(
                            operation.server,
                            email,
                            password
                        )
                    )
                }
            )
        }

        is OtherLoginOperation.OnFailed -> {
            LaunchedEffect(operation) {
                actions.submitError(
                    ErrorViewModel.ThrowableMessage(
                        title = androidText(R.string.account_logging_in_failed),
                        message = actions.formatError(operation.th)
                    )
                )
                actions.onIntent(AccountManageIntent.UpdateOtherLoginOp(OtherLoginOperation.None))
            }
        }

        is OtherLoginOperation.SelectRole -> {
            SimpleListDialog(
                title = stringResource(R.string.account_other_login_select_role),
                items = operation.profiles,
                onItemSelected = { operation.selected(it) },
                onDismissRequest = {
                    actions.onIntent(
                        AccountManageIntent.UpdateOtherLoginOp(
                            OtherLoginOperation.None
                        )
                    )
                },
                itemLayout = { item, isCurrent, onClick ->
                    SimpleListItem(
                        selected = isCurrent,
                        itemName = item.name,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onClick
                    )
                }
            )
        }
    }
}

/**
 * 验证服务器管理操作逻辑处理
 */
@Composable
private fun ServerTypeOperation(
    operation: ServerOperation,
    actions: AccountActions
) {
    when (operation) {
        is ServerOperation.AddNew -> {
            var serverUrl by rememberSaveable { mutableStateOf("") }
            SimpleEditDialog(
                title = stringResource(R.string.account_add_new_server),
                value = serverUrl,
                onValueChange = { serverUrl = it.trim() },
                label = { Text(text = stringResource(R.string.account_label_server_url)) },
                singleLine = true,
                onDismissRequest = {
                    actions.onIntent(
                        AccountManageIntent.UpdateServerOp(
                            ServerOperation.None
                        )
                    )
                },
                onConfirm = {
                    if (serverUrl.isNotEmpty()) {
                        actions.onIntent(AccountManageIntent.AddServer(serverUrl))
                    }
                }
            )
        }

        is ServerOperation.Delete -> {
            SimpleAlertDialog(
                title = stringResource(R.string.account_other_login_delete_server_title),
                text = stringResource(
                    R.string.account_other_login_delete_server_message,
                    operation.server.serverName
                ),
                onDismiss = { actions.onIntent(AccountManageIntent.UpdateServerOp(ServerOperation.None)) },
                onConfirm = { actions.onIntent(AccountManageIntent.DeleteServer(operation.server)) }
            )
        }

        is ServerOperation.OnThrowable -> {
            LaunchedEffect(operation) {
                actions.submitError(
                    ErrorViewModel.ThrowableMessage(
                        title = androidText(R.string.account_other_login_adding_failure),
                        message = actions.formatError(operation.throwable)
                    )
                )
                actions.onIntent(AccountManageIntent.UpdateServerOp(ServerOperation.None))
            }
        }

        is ServerOperation.None -> {}
    }
}

/**
 * 账号列表组件
 */
@Composable
private fun AccountNavigation(
    key: NestedNavKey.AccountManager,
    mainScreenKey: TitledNavKey?,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    profileUiState: AccountManageViewModel.ProfileUiState,
    wardrobeViewModel: WardrobeViewModel,
    shellState: WardrobeShellUiState,
    onOpenProjectPage: (projectId: String, platform: Platform) -> Unit,
    actions: AccountActions
) {
    val context = LocalContext.current
    val backStack = key.backStack
    val stackTopKey = backStack.lastOrNull()
    LaunchedEffect(stackTopKey) {
        key.currentKey = stackTopKey
    }
    LaunchedEffect(stackTopKey, profileUiState.accounts) {
        val wardrobe = stackTopKey as? NormalNavKey.AccountManager.Wardrobe ?: return@LaunchedEffect
        val target = profileUiState.accounts.firstOrNull { it.uniqueUUID == wardrobe.accountId }
        if (target == null) {
            backStack.removeLastOrNull()
        } else if (wardrobeViewModel.wardrobeTarget.value?.uniqueUUID != target.uniqueUUID) {
            // 进程恢复等场景下导航键先于状态存在，以导航键回填目标账号
            wardrobeViewModel.openWardrobe(target)
        }
    }

    if (backStack.isEmpty()) {
        Box(modifier)
        return
    }

    NestedNavDisplay(
        ownerKey = key,
        backStack = backStack,
        modifier = modifier,
        onBack = {
            if (backStack.size > 1) backStack.removeLastOrNull() else onExit()
        },
        transitionSpec = rememberTransitionSpec(),
        popTransitionSpec = rememberTransitionSpec(),
        entryProvider = entryProvider {
            entry<NormalNavKey.AccountManager.AccountList> { childKey ->
                BaseScreen(
                    Triple(key, mainScreenKey, false),
                    Triple(childKey, stackTopKey, false)
                ) { contentVisible ->
                    AccountList(
                        modifier = Modifier.fillMaxSize(),
                        isVisible = contentVisible,
                        accounts = profileUiState.accounts,
                        currentAccount = profileUiState.currentAccount,
                        onSelected = { AccountsManager.setCurrentAccount(it) },
                        onOpenWardrobe = { account ->
                            wardrobeViewModel.openWardrobe(account)
                            backStack.navigateTo(NormalNavKey.AccountManager.Wardrobe(account.uniqueUUID))
                        },
                        onRefresh = { account ->
                            actions.onIntent(AccountManageIntent.RefreshAccount(account))
                        },
                        onCopyUuid = { account ->
                            copyText(COPY_LABEL_ACCOUNT_UUID, account.profileId, context, true)
                        },
                        onDelete = { account ->
                            actions.onIntent(
                                AccountManageIntent.UpdateAccountOp(AccountOperation.Delete(account))
                            )
                        }
                    )
                }
            }
            entry<NormalNavKey.AccountManager.Wardrobe> { childKey ->
                BaseScreen(
                    Triple(key, mainScreenKey, false),
                    Triple(childKey, stackTopKey, false)
                ) { contentVisible ->
                    if (shellState.account != null) {
                        WardrobeContent(
                            modifier = Modifier.fillMaxSize(),
                            isVisible = contentVisible,
                            viewModel = wardrobeViewModel,
                            onOpenProjectPage = onOpenProjectPage
                        )
                    }
                }
            }
        }
    )
}

/**
 * 通用账号管理操作逻辑处理（如删除确认）
 */
@Composable
private fun AccountOperation(
    operation: AccountOperation,
    actions: AccountActions
) {
    when (operation) {
        is AccountOperation.Delete -> {
            SimpleAlertDialog(
                title = stringResource(R.string.account_delete_title),
                text = stringResource(R.string.account_delete_message, operation.account.username),
                onConfirm = { actions.onIntent(AccountManageIntent.DeleteAccount(operation.account)) },
                onDismiss = { actions.onIntent(AccountManageIntent.UpdateAccountOp(AccountOperation.None)) }
            )
        }

        is AccountOperation.OnFailed -> {
            LaunchedEffect(operation) {
                actions.submitError(
                    ErrorViewModel.ThrowableMessage(
                        title = androidText(R.string.account_logging_in_failed),
                        message = actions.formatError(operation.th)
                    )
                )
                actions.onIntent(AccountManageIntent.UpdateAccountOp(AccountOperation.None))
            }
        }

        is AccountOperation.OnRelogin -> {
            if (operation.account.isMicrosoftAccount()) {
                MicrosoftReloginDialog(
                    onDismissRequest = {
                        actions.onIntent(AccountManageIntent.UpdateAccountOp(AccountOperation.None))
                    },
                    onConfirm = {
                        actions.onIntent(AccountManageIntent.UpdateAccountOp(AccountOperation.None))
                        actions.onIntent(
                            AccountManageIntent.UpdateMicrosoftLoginOp(
                                MicrosoftLoginOperation.SelectBrowser
                            )
                        )
                    }
                )
            } else {
                OtherAccountReloginDialog(
                    account = operation.account,
                    logging = operation.logging,
                    error = operation.error,
                    onDismissRequest = {
                        actions.onIntent(AccountManageIntent.UpdateAccountOp(AccountOperation.None))
                    },
                    onConfirm = { password ->
                        actions.onIntent(
                            AccountManageIntent.UpdateAccountOp(
                                AccountOperation.OnRelogin(operation.account, logging = true)
                            )
                        )
                        actions.onIntent(
                            AccountManageIntent.ReloginOtherAccount(
                                account = operation.account,
                                password = password
                            )
                        )
                    }
                )
            }
        }

        is AccountOperation.None -> {}
    }
}
