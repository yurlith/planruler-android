package com.planruler.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.luminance
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.planruler.app.di.AppGraph
import com.planruler.backup.BackupTrashEntry
import com.planruler.backup.EncryptedBackupCodec
import com.planruler.backup.PlanRulerBackupPayload
import com.planruler.designsystem.localization.technicalMessage
import com.planruler.designsystem.theme.PlanRulerTheme
import com.planruler.designsystem.localization.localizedUi
import com.planruler.document.api.BlankDocument
import com.planruler.export.api.ExportFormat
import com.planruler.export.api.ExportPageSelection
import com.planruler.feature.projects.ProjectsScreen
import com.planruler.feature.projects.ProjectsTab
import com.planruler.feature.pipecalculator.PipeCalculatorScreen
import com.planruler.feature.crm.CrmScreen
import com.planruler.feature.settings.SettingsScreen
import com.planruler.feature.workspace.IsometricExportFormat
import com.planruler.feature.workspace.WorkspaceScreen
import com.planruler.feature.workspace.WorkspaceViewModel
import com.planruler.model.AppSettings
import com.planruler.model.IsoOffsetRequest
import com.planruler.model.PlanProject
import com.planruler.model.ProjectId
import com.planruler.project.api.ProjectResult
import com.planruler.project.api.TrashedProject
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
        )
        val graph = (application as PlanRulerApp).graph
        setContent {
            val context = androidx.compose.ui.platform.LocalContext.current
            val store = remember { SettingsStore(context) }
            var settings by remember { mutableStateOf(store.load()) }
            LaunchedEffect(settings.language) {
                Locale.setDefault(settings.language.locale())
            }
            PlanRulerTheme(settings) {
                // The app theme may differ from the phone's: clock and icons follow the app.
                val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                LaunchedEffect(dark) {
                    val transparent = android.graphics.Color.TRANSPARENT
                    val bars = if (dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent)
                    enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
                }
                Surface {
                    PlanRulerRoot(
                        graph = graph,
                        settings = settings,
                        onSettings = { next ->
                            settings = next
                            store.save(next)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PlanRulerRoot(
    graph: AppGraph,
    settings: AppSettings,
    onSettings: (AppSettings) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val preferences = remember {
        context.getSharedPreferences("planruler-ui-state", android.content.Context.MODE_PRIVATE)
    }
    var projectId by remember { mutableStateOf(preferences.getString("project_id", null)) }
    var importUri by remember { mutableStateOf(preferences.getString("import_uri", null)) }
    var importMime by remember { mutableStateOf(preferences.getString("import_mime", null)) }
    // A new drawing starts with a URI and resolves its project ID asynchronously.
    // Retain the original composition key so recreation can restore the open offset form.
    var workspaceKey by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(projectId ?: importUri) }
    // The camera may push the app out of memory, so the target file is kept in the saved state.
    var photoPath by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var photographedUri by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var newPhotoId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var openIsometricInitially by androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf(preferences.getBoolean("isometric_open", false) && (projectId != null || importUri != null))
    }
    var projects by remember { mutableStateOf(emptyList<PlanProject>()) }
    var trash by remember { mutableStateOf(emptyList<TrashedProject>()) }
    var refresh by remember { mutableIntStateOf(0) }
    var projectsInitialTab by remember { mutableStateOf(ProjectsTab.HOME) }
    var pendingOffset by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<IsoOffsetRequest?>(null) }

    fun openNewDrawing(offset: IsoOffsetRequest? = null) {
        val uri = BlankDocument.uri(UUID.randomUUID().toString())
        pendingOffset = offset
        importUri = uri
        importMime = BlankDocument.MIME_TYPE
        workspaceKey = uri
        openIsometricInitially = true
        projectsInitialTab = ProjectsTab.PROJECTS
    }
    var backupStatus by remember { mutableStateOf<String?>(null) }
    var pendingExportPassword by remember { mutableStateOf<CharArray?>(null) }
    var pendingImportPassword by remember { mutableStateOf<CharArray?>(null) }
    val scope = rememberCoroutineScope()

    val backupExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val password = pendingExportPassword
        pendingExportPassword = null
        if (uri == null || password == null) {
            password?.fill('\u0000')
        } else {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val active = (graph.projects.list() as? ProjectResult.Ok)?.value.orEmpty()
                        val deleted = (graph.projects.listTrash() as? ProjectResult.Ok)?.value.orEmpty()
                        val payload = PlanRulerBackupPayload(
                            createdAtEpochMs = System.currentTimeMillis(),
                            appVersion = BuildConfig.VERSION_NAME,
                            activeProjects = active,
                            trash = deleted.map { BackupTrashEntry(it.project, it.deletedAtEpochMs) },
                            crm = graph.crm.exportSnapshot(),
                        )
                        val encoded = EncryptedBackupCodec.encode(payload, password)
                        requireNotNull(context.contentResolver.openOutputStream(uri, "w")) {
                            "Cannot open backup destination"
                        }.use { it.write(encoded) }
                        encoded.fill(0)
                    }
                }.onSuccess {
                    backupStatus = localizedUi(settings.language, "Резервная копия сохранена на устройстве", "Backup saved on device")
                }.onFailure {
                    password.fill('\u0000')
                    backupStatus = localizedUi(settings.language, "Не удалось создать резервную копию", "Backup failed") +
                        technicalMessage(settings.language, it.message)?.let { reason -> ": $reason" }.orEmpty()
                }
            }
        }
    }

    val backupImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val password = pendingImportPassword
        pendingImportPassword = null
        if (uri == null || password == null) {
            password?.fill('\u0000')
        } else {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val bytes = requireNotNull(context.contentResolver.openInputStream(uri)) {
                            "Cannot open backup"
                        }.use { it.readBytes() }
                        val payload = EncryptedBackupCodec.decode(bytes, password)
                        bytes.fill(0)
                        val existing = (graph.projects.list() as? ProjectResult.Ok)?.value.orEmpty()
                        val deleted = (graph.projects.listTrash() as? ProjectResult.Ok)?.value.orEmpty()
                        val usedIds = (existing.map { it.id.value } + deleted.map { it.project.id.value }).toMutableSet()
                        fun unique(project: PlanProject): PlanProject {
                            if (usedIds.add(project.id.value)) return project
                            val id = UUID.randomUUID().toString()
                            usedIds += id
                            return project.copy(
                                id = ProjectId(id),
                                name = "${project.name} (${localizedUi(settings.language, "восстановлено", "restored")})",
                            )
                        }
                        payload.activeProjects.forEach { graph.projects.save(unique(it)) }
                        payload.trash.forEach { entry ->
                            val restoredTrash = unique(entry.project)
                            graph.projects.save(restoredTrash)
                            graph.projects.delete(restoredTrash.id)
                        }
                        graph.crm.importSnapshot(payload.crm)
                    }
                }.onSuccess {
                    refresh++
                    backupStatus = localizedUi(settings.language, "Резервная копия восстановлена", "Backup restored")
                }.onFailure {
                    password.fill('\u0000')
                    backupStatus = localizedUi(settings.language, "Ошибка восстановления", "Restore failed") +
                        technicalMessage(settings.language, it.message)?.let { reason -> ": $reason" }.orEmpty()
                }
            }
        }
    }

    LaunchedEffect(projectId, importUri, importMime) {
        preferences.edit()
            .apply {
                if (projectId == null) remove("project_id") else putString("project_id", projectId)
                if (importUri == null) remove("import_uri") else putString("import_uri", importUri)
                if (importMime == null) remove("import_mime") else putString("import_mime", importMime)
            }
            .apply()
    }

    LaunchedEffect(refresh, projectId) {
        if (projectId == null) {
            projects = (graph.projects.list() as? ProjectResult.Ok)?.value.orEmpty()
            trash = (graph.projects.listTrash() as? ProjectResult.Ok)?.value.orEmpty()
        }
    }

    if (projectId == null && importUri == null) {
        val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        it,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
                importUri = it.toString()
                importMime = thisMimeType(context, it.toString())
                workspaceKey = it.toString()
                projectsInitialTab = ProjectsTab.PROJECTS
            }
        }
        val photographer = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
            val file = photoPath?.let(::File)
            photoPath = null
            if (taken && file != null && file.length() > 0) {
                val uri = android.net.Uri.fromFile(file).toString()
                photographedUri = uri
                importUri = uri
                importMime = "image/jpeg"
                workspaceKey = uri
                projectsInitialTab = ProjectsTab.PROJECTS
            } else {
                file?.delete()
            }
        }
        ProjectsScreen(
            projects = projects,
            trashedProjects = trash,
            settings = settings,
            onSettings = onSettings,
            onImport = { importer.launch(arrayOf("application/pdf", "image/png", "image/jpeg")) },
            onPhotograph = {
                val stamp = java.text.SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.US).format(java.util.Date())
                val file = context.filesDir.resolve("plan-photos/Plan $stamp.jpg")
                file.parentFile?.mkdirs()
                photoPath = file.path
                val target = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.photos", file)
                try {
                    photographer.launch(target)
                } catch (_: android.content.ActivityNotFoundException) {
                    // A tablet without a camera app can still open an existing picture.
                    photoPath = null
                    importer.launch(arrayOf("image/png", "image/jpeg"))
                }
            },
            onNewDrawing = {
                openIsometricInitially = false
                val uri = BlankDocument.uri(UUID.randomUUID().toString())
                importUri = uri
                importMime = BlankDocument.MIME_TYPE
                workspaceKey = uri
                projectsInitialTab = ProjectsTab.PROJECTS
            },
            onNewIsometric = { openNewDrawing() },
            onOpen = {
                openIsometricInitially = BlankDocument.isBlankUri(it.documentUri) && it.isometrics.isNotEmpty()
                projectsInitialTab = ProjectsTab.PROJECTS
                projectId = it.id.value
                workspaceKey = it.id.value
            },
            onRename = { project, name ->
                scope.launch {
                    graph.projects.rename(project.id, name)
                    refresh++
                }
            },
            onDuplicate = { project ->
                scope.launch {
                    graph.projects.duplicate(project.id)
                    refresh++
                }
            },
            onDelete = { project ->
                scope.launch {
                    graph.projects.delete(project.id)
                    refresh++
                }
            },
            onRestore = { project ->
                scope.launch {
                    graph.projects.restore(project.id)
                    refresh++
                }
            },
            onDeletePermanently = { project ->
                scope.launch {
                    graph.projects.deletePermanently(project.id)
                    refresh++
                }
            },
            settingsContent = { modifier ->
                SettingsScreen(
                    settings = settings,
                    onSettings = onSettings,
                    appVersion = BuildConfig.VERSION_NAME,
                    modifier = modifier,
                    backupStatus = backupStatus,
                    onExportBackup = { password ->
                        pendingExportPassword?.fill('\u0000')
                        pendingExportPassword = password.toCharArray()
                        backupExporter.launch("planruler-${System.currentTimeMillis()}.planruler-backup")
                    },
                    onImportBackup = { password ->
                        pendingImportPassword?.fill('\u0000')
                        pendingImportPassword = password.toCharArray()
                        backupImporter.launch(arrayOf("application/octet-stream", "application/json", "*/*"))
                    },
                )
            },
            calculatorContent = { modifier ->
                PipeCalculatorScreen(
                    language = settings.language,
                    fabrication3d = graph.fabrication3d,
                    onDrawOffset = { openNewDrawing(it) },
                    modifier = modifier,
                    projectRepository = graph.projects,
                    onProjectsChanged = { refresh++ },
                    settings = settings,
                    onSettings = onSettings,
                )
            },
            crmContent = { modifier ->
                CrmScreen(
                    repository = graph.crm,
                    language = settings.language,
                    modifier = modifier,
                    projects = graph.projects,
                    onOpenProject = { id -> projectId = id.value; workspaceKey = id.value },
                )
            },
            initialTab = projectsInitialTab,
        )
    } else {
        val key = workspaceKey ?: projectId ?: importUri!!
        val vm: WorkspaceViewModel = viewModel(
            key = "workspace:$key",
            factory = workspaceFactory(graph, projectId?.let(::ProjectId), importUri, importMime, settings),
        )
        var pendingPageSelection by remember { mutableStateOf(ExportPageSelection.CURRENT) }
        var pendingFirstPage by remember { mutableIntStateOf(0) }
        var pendingLastPage by remember { mutableIntStateOf(0) }
        val pdfExporter = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/pdf"),
        ) { uri ->
            uri?.let {
                vm.export(it.toString(), ExportFormat.ANNOTATED_PDF, pendingPageSelection, pendingFirstPage, pendingLastPage)
            }
        }
        val csvExporter = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("text/csv"),
        ) { uri ->
            uri?.let {
                vm.export(it.toString(), ExportFormat.CSV, pendingPageSelection, pendingFirstPage, pendingLastPage)
            }
        }
        val jsonExporter = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/json"),
        ) { uri ->
            uri?.let {
                vm.export(it.toString(), ExportFormat.JSON, pendingPageSelection, pendingFirstPage, pendingLastPage)
            }
        }
        val isoPdfExporter = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/pdf"),
        ) { uri -> uri?.let { vm.exportIsometric(it.toString(), IsometricExportFormat.PDF) } }
        val isoSvgExporter = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("image/svg+xml"),
        ) { uri -> uri?.let { vm.exportIsometric(it.toString(), IsometricExportFormat.SVG) } }
        val isoDxfExporter = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/octet-stream"),
        ) { uri -> uri?.let { vm.exportIsometric(it.toString(), IsometricExportFormat.DXF) } }
        val isoCsvExporter = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("text/csv"),
        ) { uri -> uri?.let { vm.exportIsometric(it.toString(), IsometricExportFormat.CSV) } }
        val revisionImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        it,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
                vm.preparePageRevision(it.toString(), thisMimeType(context, it.toString()))
            }
        }
        val fileLocator = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        it,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
                vm.prepareRelink(it.toString(), thisMimeType(context, it.toString()))
            }
        }
        androidx.compose.runtime.key(key) {
            WorkspaceScreen(
                viewModel = vm,
                openIsometricInitially = openIsometricInitially,
                initialOffset = pendingOffset,
                onOffsetHandled = { pendingOffset = null },
                onInitialIsometricOpened = { openIsometricInitially = false },
                onIsometricVisibilityChanged = { preferences.edit().putBoolean("isometric_open", it).apply() },
                settings = settings,
                onSettings = onSettings,
                onProjectResolved = { id ->
                    if (newPhotoId == id.value) newPhotoId = null
                    if (projectId == null) {
                        projectId = id.value
                        importUri = null
                        importMime = null
                    }
                },
                verifyNewCopy = newPhotoId == key,
                scaleFromPhoto = photographedUri == key,
                onOpenCopy = { id ->
                    newPhotoId = id.value
                    projectId = id.value
                    importUri = null
                    importMime = null
                    workspaceKey = id.value
                },
                onBack = {
                    openIsometricInitially = false
                    pendingOffset = null
                    vm.save()
                    projectId = null
                    importUri = null
                    importMime = null
                    workspaceKey = null
                    refresh++
                },
                onExport = { format, selection, first, last ->
                    pendingPageSelection = selection
                    pendingFirstPage = first
                    pendingLastPage = last
                    when (format) {
                        ExportFormat.ANNOTATED_PDF -> pdfExporter.launch("planruler-annotated.pdf")
                        ExportFormat.CSV -> csvExporter.launch("planruler-measurements.csv")
                        ExportFormat.JSON -> jsonExporter.launch("planruler-project.json")
                    }
                },
                onImportRevision = {
                    revisionImporter.launch(arrayOf("application/pdf", "image/png", "image/jpeg"))
                },
                onLocateFile = {
                    fileLocator.launch(arrayOf("application/pdf", "image/png", "image/jpeg"))
                },
                onCalculateAssembly = {
                    projectsInitialTab = ProjectsTab.WORKSHOP
                    projectId = null
                    importUri = null
                    importMime = null
                    workspaceKey = null
                    refresh++
                },
                onExportIsometric = { format ->
                    val name = vm.isometricExportName(format)
                    when (format) {
                        IsometricExportFormat.PDF -> isoPdfExporter.launch(name)
                        IsometricExportFormat.SVG -> isoSvgExporter.launch(name)
                        IsometricExportFormat.DXF -> isoDxfExporter.launch(name)
                        IsometricExportFormat.CSV -> isoCsvExporter.launch(name)
                    }
                },
            )
        }
    }
}

private fun workspaceFactory(
    graph: AppGraph,
    id: ProjectId?,
    uri: String?,
    mime: String?,
    settings: AppSettings,
) = object : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = WorkspaceViewModel(
        engine = graph.newEngine(),
        snapEngine = graph.newSnapEngine(),
        documents = graph.documents,
        projects = graph.projects,
        exports = graph.exports,
        projectId = id,
        importUri = uri,
        mimeType = mime,
        // A project created right after import must already use the preferred unit.
        initialSettings = settings,
    ) as T
}

/**
 * SAF hands out content:// URIs without file extensions, so the provider is asked first;
 * guessing from the URI string saved every PDF from Downloads as a JPEG.
 */
private fun thisMimeType(context: android.content.Context, uri: String): String {
    val resolved = runCatching { context.contentResolver.getType(android.net.Uri.parse(uri)) }.getOrNull()
    return when {
        !resolved.isNullOrBlank() -> resolved
        uri.endsWith(".pdf", true) -> "application/pdf"
        uri.endsWith(".png", true) -> "image/png"
        uri.endsWith(".jpg", true) || uri.endsWith(".jpeg", true) -> "image/jpeg"
        else -> ""
    }
}

private fun com.planruler.model.AppLanguage.locale(): Locale = when (this) {
    com.planruler.model.AppLanguage.POLISH -> Locale.forLanguageTag("pl-PL")
    com.planruler.model.AppLanguage.ENGLISH -> Locale.forLanguageTag("en-GB")
    com.planruler.model.AppLanguage.GERMAN -> Locale.forLanguageTag("de-CH")
    com.planruler.model.AppLanguage.FRENCH -> Locale.forLanguageTag("fr-CH")
    com.planruler.model.AppLanguage.ITALIAN -> Locale.forLanguageTag("it-CH")
    com.planruler.model.AppLanguage.RUSSIAN -> Locale.forLanguageTag("ru-RU")
}
