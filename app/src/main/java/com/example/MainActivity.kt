package com.example

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.SafDiagnostics
import com.example.ui.MainViewModel
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ReorderScreen
import com.example.ui.screens.TagManagerScreen
import com.example.ui.screens.VideoPlayerScreen
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.GoldenAmber
import com.example.ui.theme.LishNameVidioTheme
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavyVoid
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextWhite

private const val ROUTE_HOME = "home"
private const val ROUTE_REORDER = "reorder"
private const val ROUTE_TAGS = "tags"
private const val ARG_VIDEO_URI = "videoUri"
private const val ARG_VIDEO_TITLE = "videoTitle"
private const val ARG_VIDEO_FORMAT = "videoFormat"
private const val ROUTE_PLAYER = "player?$ARG_VIDEO_URI={$ARG_VIDEO_URI}&$ARG_VIDEO_TITLE={$ARG_VIDEO_TITLE}&$ARG_VIDEO_FORMAT={$ARG_VIDEO_FORMAT}"

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    SafDiagnostics.installUncaughtHandler(applicationContext)
    SafDiagnostics.markStage("0_ACTIVITY_ON_CREATE", "savedState=${savedInstanceState != null}")
    enableEdgeToEdge()
    val factory = MainViewModel.provideFactory(application)
    setContent {
      LishNameVidioTheme {
        val viewModel: MainViewModel = viewModel(factory = factory)
        LaunchedEffect(Unit) {
          SafDiagnostics.consumeLastUncaughtCrash(applicationContext)?.let { crashSummary ->
            viewModel.reportLastSessionDiagnosticCrash(crashSummary)
          }
        }
        LishNameVidioApp(viewModel = viewModel)
      }
    }
  }
}

@Composable
fun LishNameVidioApp(
  viewModel: MainViewModel,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val navController = rememberNavController()
  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_HOME
  val showMainNav = currentRoute == ROUTE_HOME || currentRoute == ROUTE_REORDER || currentRoute == ROUTE_TAGS

  // Hoisted scroll states preserve list/grid scroll position across tab switches & player return
  val gridState = rememberLazyGridState()
  val listState = rememberLazyListState()

  var lastPickerLaunchMs by remember { mutableLongStateOf(0L) }

  val folderPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult()
  ) { result ->
    try {
      val resultCode = result.resultCode
      val resultIntent = result.data
      val treeUri = resultIntent?.data
      val grantedFlags = resultIntent?.flags ?: 0
      SafDiagnostics.markStage(
        "2_PICKER_RESULT_RECEIVED",
        "resultCode=$resultCode hasData=${resultIntent != null} uriReceived=${treeUri != null} isEmpty=${treeUri == Uri.EMPTY} flags=0x${grantedFlags.toString(16)} uri=${treeUri ?: "null"}",
      )
      if (resultCode != Activity.RESULT_OK) {
        SafDiagnostics.logWarn("2_PICKER_NOT_OK", "resultCode=$resultCode")
        return@rememberLauncherForActivityResult
      }
      if (treeUri == null || treeUri == Uri.EMPTY || treeUri.toString().isBlank()) {
        val msg = SafDiagnostics.formatDiagnosticError(
          "2_PICKER_URI_NULL_OR_EMPTY",
          "URI folder dari pemilih sistem kosong atau tidak valid.",
        )
        SafDiagnostics.logWarn("2_PICKER_URI_NULL_OR_EMPTY", msg)
        viewModel.reportFolderPickerError(msg)
        return@rememberLauncherForActivityResult
      }
      viewModel.onFolderSelected(treeUri, grantedFlags)
    } catch (t: Throwable) {
      SafDiagnostics.logError("2_PICKER_CALLBACK_EX", "Exception inside ActivityResult callback", t)
      viewModel.reportFolderPickerError(
        SafDiagnostics.formatDiagnosticError(
          "2_PICKER_CALLBACK_EX",
          "Exception pada callback hasil pemilihan folder.",
          t,
        )
      )
    }
  }

  val launchFolderPicker: () -> Unit = {
    val now = SystemClock.elapsedRealtime()
    if (now - lastPickerLaunchMs > 450L) {
      lastPickerLaunchMs = now
      val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
        addFlags(
          Intent.FLAG_GRANT_READ_URI_PERMISSION or
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
            Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
        )
      }
      SafDiagnostics.markStage(
        "1_LAUNCH_OPEN_DOCUMENT_TREE",
        "action=${intent.action} flags=0x${intent.flags.toString(16)}",
      )
      runCatching {
        folderPickerLauncher.launch(intent)
      }.onFailure { err ->
        SafDiagnostics.logError("1_LAUNCH_PICKER_EX", "Failed launching ACTION_OPEN_DOCUMENT_TREE", err)
        viewModel.reportFolderPickerError(
          SafDiagnostics.formatDiagnosticError(
            "1_LAUNCH_PICKER_EX",
            "Pemilih folder sistem gagal dibuka.",
            err,
          )
        )
      }
    }
  }

  val exportTagsLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/json")
  ) { docUri ->
    if (docUri != null) {
      viewModel.exportTagsToSafUri(docUri)
    }
  }

  val importTagsLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { docUri ->
    if (docUri != null) {
      viewModel.inspectImportTagsSafUri(docUri)
    }
  }

  val navigateTopLevel: (String) -> Unit = { destination ->
    navController.navigate(destination) {
      popUpTo(navController.graph.findStartDestination().id) {
        saveState = true
      }
      launchSingleTop = true
      restoreState = true
    }
  }

  val navigateToPlayer: (com.example.model.VideoItem) -> Unit = { video ->
    val encodedUri = encodePlayerNavArg(video.uriString)
    val encodedTitle = encodePlayerNavArg(video.name)
    val encodedFormat = encodePlayerNavArg(video.formatLabel)
    navController.navigate(
      "player?$ARG_VIDEO_URI=$encodedUri&$ARG_VIDEO_TITLE=$encodedTitle&$ARG_VIDEO_FORMAT=$encodedFormat"
    )
  }

  BoxWithConstraints(
    modifier = Modifier
      .fillMaxSize()
      .background(NavyVoid),
  ) {
    val useNavigationRail = maxWidth >= 700.dp

    Scaffold(
      modifier = Modifier.fillMaxSize(),
      containerColor = NavyVoid,
      contentWindowInsets = if (showMainNav) WindowInsets.safeDrawing else WindowInsets(0, 0, 0, 0),
      bottomBar = {
        if (showMainNav && !useNavigationRail) {
          LishBottomNavigationBar(
            currentRoute = currentRoute,
            tagCount = uiState.allTags.size,
            onNavigate = navigateTopLevel,
          )
        }
      },
    ) { innerPadding ->
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
      ) {
        if (showMainNav && useNavigationRail) {
          LishNavigationRail(
            currentRoute = currentRoute,
            tagCount = uiState.allTags.size,
            onNavigate = navigateTopLevel,
          )
        }

        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
          NavHost(
            navController = navController,
            startDestination = ROUTE_HOME,
          ) {
            composable(route = ROUTE_HOME) {
              HomeScreen(
                uiState = uiState,
                thumbnailLoader = viewModel.thumbnailLoader,
                gridState = gridState,
                listState = listState,
                onPickFolder = launchFolderPicker,
                onRefreshFolder = { viewModel.rescanCurrentFolder() },
                onSearchQueryChanged = viewModel::onSearchQueryChanged,
                onSortFieldSelected = viewModel::onSortFieldSelected,
                onViewModeSelected = viewModel::onViewModeSelected,
                onPlayVideo = { video ->
                  viewModel.requestOpenPlayer(video) { validatedVideo ->
                    navigateToPlayer(validatedVideo)
                  }
                },
                onToggleLocalStatus = { video ->
                  viewModel.toggleLocalProcessedStatus(video.uriString)
                },
                onToggleVideoSelection = { video ->
                  viewModel.toggleVideoSelection(video.uriString)
                },
                onSelectAllVideos = viewModel::selectAllDisplayedVideos,
                onClearVideoSelection = viewModel::clearVideoSelection,
                onApplyTagToVideos = viewModel::applyTagToVideos,
                onRemoveTagFromVideos = viewModel::removeTagFromVideos,
                onPrepareRenameWithTag = viewModel::prepareRenameWithTag,
                onConfirmRename = viewModel::confirmAndExecuteRename,
                onDismissRenameFlow = viewModel::dismissRenameFlow,
                onCreateTag = viewModel::createTag,
                onSelectNumberingMode = viewModel::setNumberingMode,
                onOpenReorderForTag = { tagId ->
                  viewModel.selectReorderTag(tagId)
                  navigateTopLevel(ROUTE_REORDER)
                },
                onDismissGapPrompt = viewModel::dismissSequentialGapPrompt,
                onClearCache = viewModel::clearThumbnailAndDurationCache,
                onResetLocalStatus = viewModel::resetLocalProcessedStatuses,
                onDismissBanner = viewModel::dismissBanner,
                onPreviewVideo = viewModel::setHomePreviewVideo,
                onClearHomePreview = { viewModel.setHomePreviewVideo(null) },
                onSelectGroupFilter = viewModel::setGroupFilter,
                onSelectAllInGroup = viewModel::selectAllVideosInGroup,
                onOpenIndividualRename = viewModel::openIndividualRename,
                onExecuteIndividualRename = viewModel::executeIndividualRename,
                onDismissIndividualRename = viewModel::dismissIndividualRename,
                onOpenBulkRenameSelection = viewModel::openBulkRenameForVideos,
                onOpenBulkRenameForGroup = viewModel::openBulkRenameForGroup,
                onSelectBulkRenameSourceTag = viewModel::selectBulkRenameSourceTag,
                onUpdateBulkRenameConfig = viewModel::updateBulkRenameConfig,
                onPrepareBulkRenamePreview = viewModel::prepareBulkRenamePreview,
                onBackToBulkRenameConfig = viewModel::backToBulkRenameConfig,
                onConfirmBulkRename = viewModel::confirmBulkRename,
                onDismissBulkRenameFlow = viewModel::dismissBulkRenameFlow,
                onRequestDeleteVideos = viewModel::requestDeleteVideos,
                onConfirmDeleteVideos = viewModel::confirmDeleteVideos,
                onDismissDeleteFlow = viewModel::dismissDeleteFlow,
                onSelectAllFolderVideos = viewModel::selectAllFolderVideos,
                onBulkRenameCurrentSelection = { viewModel.openBulkRenameForCurrentSelection() },
                onDeleteCurrentSelection = viewModel::requestDeleteCurrentSelection,
              )
            }

            composable(route = ROUTE_REORDER) {
              ReorderScreen(
                uiState = uiState,
                thumbnailLoader = viewModel.thumbnailLoader,
                onSelectTag = viewModel::selectReorderTag,
                onSelectNumberingMode = viewModel::setNumberingMode,
                onSelectSortOption = viewModel::selectReorderSortOption,
                onMoveItem = viewModel::moveReorderItem,
                onResetToInitial = viewModel::resetReorderToInitial,
                onSaveOrder = viewModel::saveCurrentReorder,
                onPrepareSequentialRenumber = viewModel::prepareSequentialRenumberPreview,
                onConfirmSequentialRenumber = viewModel::confirmAndExecuteSequentialRenumber,
                onDismissRenumberFlow = viewModel::dismissRenumberFlow,
                onPickFolder = launchFolderPicker,
                onPlayVideo = { video ->
                  viewModel.requestOpenPlayer(video) { validatedVideo ->
                    navigateToPlayer(validatedVideo)
                  }
                },
                onGoToTagsTab = { navigateTopLevel(ROUTE_TAGS) },
                onGoToVideosTab = { navigateTopLevel(ROUTE_HOME) },
                onDismissBanner = viewModel::dismissBanner,
                onSetPreviewVideo = viewModel::setReorderPreviewVideo,
              )
            }

            composable(route = ROUTE_TAGS) {
              TagManagerScreen(
                uiState = uiState,
                onTagSearchQueryChanged = viewModel::onTagSearchQueryChanged,
                onSelectTag = { tag -> viewModel.toggleActiveTagSelection(tag.id) },
                onCreateTag = viewModel::createTag,
                onRenameTag = viewModel::renameTag,
                onDeleteTag = viewModel::deleteTag,
                onClearInspectionAssignment = viewModel::clearMissingInspectionAssignment,
                onUseTagOnVideos = { tag ->
                  viewModel.setActiveTagId(tag.id)
                  navigateTopLevel(ROUTE_HOME)
                },
                onDismissBanner = viewModel::dismissBanner,
                onExportTagsClick = {
                  exportTagsLauncher.launch("lish_name_vidio_tags_backup.json")
                },
                onImportTagsClick = {
                  importTagsLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                },
                onSelectTagImportPolicy = viewModel::setTagImportDuplicatePolicy,
                onConfirmTagImport = viewModel::confirmTagImport,
                onDismissTagBackupFlow = viewModel::dismissTagBackupFlow,
              )
            }

            composable(
              route = ROUTE_PLAYER,
              arguments = listOf(
                navArgument(ARG_VIDEO_URI) { type = NavType.StringType; defaultValue = "" },
                navArgument(ARG_VIDEO_TITLE) { type = NavType.StringType; defaultValue = "" },
                navArgument(ARG_VIDEO_FORMAT) { type = NavType.StringType; defaultValue = "" },
              ),
            ) { backStackEntry ->
              val videoUri = decodePlayerNavArg(backStackEntry.arguments?.getString(ARG_VIDEO_URI).orEmpty())
              val videoTitle = decodePlayerNavArg(backStackEntry.arguments?.getString(ARG_VIDEO_TITLE).orEmpty())
                .ifBlank { "Video" }
              val videoFormat = decodePlayerNavArg(backStackEntry.arguments?.getString(ARG_VIDEO_FORMAT).orEmpty())
                .ifBlank { "MP4" }

              VideoPlayerScreen(
                videoUriString = videoUri,
                videoTitle = videoTitle,
                videoFormat = videoFormat,
                onBack = { navController.popBackStack() },
                activeFolderTreeUriString = uiState.folderInfo?.treeUriString,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun LishBottomNavigationBar(
  currentRoute: String,
  tagCount: Int,
  onNavigate: (String) -> Unit,
) {
  NavigationBar(
    containerColor = NavySurface,
    contentColor = TextWhite,
  ) {
    NavigationBarItem(
      selected = currentRoute == ROUTE_HOME,
      onClick = { onNavigate(ROUTE_HOME) },
      modifier = Modifier.testTag("nav_videos"),
      icon = {
        Icon(
          imageVector = if (currentRoute == ROUTE_HOME) {
            Icons.Filled.VideoLibrary
          } else {
            Icons.Outlined.VideoLibrary
          },
          contentDescription = stringResource(R.string.nav_videos),
        )
      },
      label = {
        Text(
          text = stringResource(R.string.nav_videos),
          style = MaterialTheme.typography.labelMedium,
        )
      },
      colors = NavigationBarItemDefaults.colors(
        selectedIconColor = GoldenAmber,
        selectedTextColor = TextWhite,
        indicatorColor = ElectricBlueContainer,
        unselectedIconColor = TextSecondary,
        unselectedTextColor = TextSecondary,
      ),
    )

    NavigationBarItem(
      selected = currentRoute == ROUTE_REORDER,
      onClick = { onNavigate(ROUTE_REORDER) },
      modifier = Modifier.testTag("nav_reorder"),
      icon = {
        Icon(
          imageVector = if (currentRoute == ROUTE_REORDER) {
            Icons.Filled.SwapVert
          } else {
            Icons.Outlined.SwapVert
          },
          contentDescription = stringResource(R.string.nav_reorder),
        )
      },
      label = {
        Text(
          text = stringResource(R.string.nav_reorder),
          style = MaterialTheme.typography.labelMedium,
        )
      },
      colors = NavigationBarItemDefaults.colors(
        selectedIconColor = GoldenAmber,
        selectedTextColor = TextWhite,
        indicatorColor = ElectricBlueContainer,
        unselectedIconColor = TextSecondary,
        unselectedTextColor = TextSecondary,
      ),
    )

    NavigationBarItem(
      selected = currentRoute == ROUTE_TAGS,
      onClick = { onNavigate(ROUTE_TAGS) },
      modifier = Modifier.testTag("nav_tag_manager"),
      icon = {
        BadgedBox(
          badge = {
            if (tagCount > 0) {
              Badge(
                containerColor = ElectricBlue,
                contentColor = TextWhite,
              ) {
                Text(tagCount.toString())
              }
            }
          }
        ) {
          Icon(
            imageVector = if (currentRoute == ROUTE_TAGS) {
              Icons.AutoMirrored.Filled.Label
            } else {
              Icons.AutoMirrored.Outlined.Label
            },
            contentDescription = stringResource(R.string.nav_tag_manager),
          )
        }
      },
      label = {
        Text(
          text = stringResource(R.string.nav_tag_manager),
          style = MaterialTheme.typography.labelMedium,
        )
      },
      colors = NavigationBarItemDefaults.colors(
        selectedIconColor = GoldenAmber,
        selectedTextColor = TextWhite,
        indicatorColor = ElectricBlueContainer,
        unselectedIconColor = TextSecondary,
        unselectedTextColor = TextSecondary,
      ),
    )
  }
}

@Composable
private fun LishNavigationRail(
  currentRoute: String,
  tagCount: Int,
  onNavigate: (String) -> Unit,
) {
  NavigationRail(
    containerColor = NavySurface,
    contentColor = TextWhite,
  ) {
    NavigationRailItem(
      selected = currentRoute == ROUTE_HOME,
      onClick = { onNavigate(ROUTE_HOME) },
      modifier = Modifier.testTag("nav_videos"),
      icon = {
        Icon(
          imageVector = if (currentRoute == ROUTE_HOME) {
            Icons.Filled.VideoLibrary
          } else {
            Icons.Outlined.VideoLibrary
          },
          contentDescription = stringResource(R.string.nav_videos),
        )
      },
      label = { Text(stringResource(R.string.nav_videos)) },
      colors = NavigationRailItemDefaults.colors(
        selectedIconColor = GoldenAmber,
        selectedTextColor = TextWhite,
        indicatorColor = ElectricBlueContainer,
        unselectedIconColor = TextSecondary,
        unselectedTextColor = TextSecondary,
      ),
    )

    NavigationRailItem(
      selected = currentRoute == ROUTE_REORDER,
      onClick = { onNavigate(ROUTE_REORDER) },
      modifier = Modifier.testTag("nav_reorder"),
      icon = {
        Icon(
          imageVector = if (currentRoute == ROUTE_REORDER) {
            Icons.Filled.SwapVert
          } else {
            Icons.Outlined.SwapVert
          },
          contentDescription = stringResource(R.string.nav_reorder),
        )
      },
      label = { Text(stringResource(R.string.nav_reorder)) },
      colors = NavigationRailItemDefaults.colors(
        selectedIconColor = GoldenAmber,
        selectedTextColor = TextWhite,
        indicatorColor = ElectricBlueContainer,
        unselectedIconColor = TextSecondary,
        unselectedTextColor = TextSecondary,
      ),
    )

    NavigationRailItem(
      selected = currentRoute == ROUTE_TAGS,
      onClick = { onNavigate(ROUTE_TAGS) },
      modifier = Modifier.testTag("nav_tag_manager"),
      icon = {
        BadgedBox(
          badge = {
            if (tagCount > 0) {
              Badge(containerColor = ElectricBlue, contentColor = TextWhite) {
                Text(tagCount.toString())
              }
            }
          }
        ) {
          Icon(
            imageVector = if (currentRoute == ROUTE_TAGS) {
              Icons.AutoMirrored.Filled.Label
            } else {
              Icons.AutoMirrored.Outlined.Label
            },
            contentDescription = stringResource(R.string.nav_tag_manager),
          )
        }
      },
      label = { Text(stringResource(R.string.nav_tag_manager)) },
      colors = NavigationRailItemDefaults.colors(
        selectedIconColor = GoldenAmber,
        selectedTextColor = TextWhite,
        indicatorColor = ElectricBlueContainer,
        unselectedIconColor = TextSecondary,
        unselectedTextColor = TextSecondary,
      ),
    )
  }
}

private fun encodePlayerNavArg(value: String): String {
  if (value.isEmpty()) return ""
  return Base64.encodeToString(
    value.toByteArray(Charsets.UTF_8),
    Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
  )
}

private fun decodePlayerNavArg(encoded: String): String {
  if (encoded.isBlank()) return ""
  if (encoded.startsWith("content://") || encoded.startsWith("file://")) return encoded
  return runCatching {
    String(
      Base64.decode(
        encoded,
        Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
      ),
      Charsets.UTF_8,
    )
  }.getOrDefault(encoded)
}
