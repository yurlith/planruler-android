package com.planruler.feature.pipecalculator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.planruler.fabrication3d.*
import com.planruler.fabrication3d.catalog.toAssemblyProfile3D
import com.planruler.fabrication3d.catalog.toChainPlan3D
import com.planruler.model.AppLanguage
import com.planruler.pipecalculator.FlangedOffsetAssemblyResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SCENE_HEADER = "SCENE1"
internal data class PipeSceneRecipe(val active: Int, val recipes: List<String>) {
    fun encode(): String = (listOf(SCENE_HEADER, active.toString()) + recipes).joinToString("\n")
    fun replaceActive(recipe: String) = copy(recipes = recipes.mapIndexed { i, old -> if (i == active) recipe else old })
}
internal fun decodePipeScene(value: String): PipeSceneRecipe? {
    val lines = value.lines()
    if (lines.firstOrNull() != SCENE_HEADER || lines.size < 3) return null
    val recipes = lines.drop(2)
    val active = lines[1].toIntOrNull()?.takeIf { it in recipes.indices } ?: return null
    if (recipes.any { it.isBlank() || it == SCENE_HEADER }) return null
    return PipeSceneRecipe(active, recipes)
}
internal fun updateActiveSceneRecipe(previous: String, next: String): String =
    if (decodePipeScene(next) != null) next else decodePipeScene(previous)?.replaceActive(next)?.encode() ?: next

internal data class SceneLayer3D(val index: Int, val assembly: ParametricAssembly3D, val mesh: AssemblyMesh3D)

internal fun mergeSceneAssembly(active: ParametricAssembly3D, activeIndex: Int, others: List<SceneLayer3D>): ParametricAssembly3D {
    fun prefix(index: Int, id: String) = "run$index/$id"
    return active.copy(
        parts = active.parts.map { it.copy(code = "${activeIndex + 1}·${it.code}") } + others.flatMap { layer ->
            layer.assembly.parts.map { it.copy(id = prefix(layer.index, it.id), code = "${layer.index + 1}·${it.code}") }
        },
        connections = active.connections + others.flatMap { layer ->
            layer.assembly.connections.map {
                it.copy(id = prefix(layer.index, it.id),
                    first = it.first.copy(partId = prefix(layer.index, it.first.partId)),
                    second = it.second.copy(partId = prefix(layer.index, it.second.partId)))
            }
        },
    )
}
/** The pipeline being edited, without the others shown beside it, whose ids carry a run prefix. */
internal fun ParametricAssembly3D.activeRun(): ParametricAssembly3D {
    fun other(id: String) = id.startsWith("run") && '/' in id
    if (parts.none { other(it.id) }) return this
    return copy(parts = parts.filterNot { other(it.id) }, connections = connections.filterNot { other(it.id) })
}
internal fun mergeSceneMesh(active: AssemblyMesh3D, others: List<SceneLayer3D>, activeIndex: Int? = null): AssemblyMesh3D {
    if (others.isEmpty() && activeIndex == null) return active
    return AssemblyMesh3D(
        triangles = active.triangles + others.flatMap { layer -> layer.mesh.triangles.map { it.copy(partId = "run${layer.index}/${it.partId}") } },
        polylines = active.polylines + others.flatMap { layer -> layer.mesh.polylines.map { it.copy(ownerId = "run${layer.index}/${it.ownerId}") } },
        labels = active.labels.map { if (activeIndex == null) it else it.copy(text = "${activeIndex + 1}·${it.text}") } + others.flatMap { layer -> layer.mesh.labels.map { it.copy(partId = "run${layer.index}/${it.partId}", text = "${layer.index + 1}·${it.text}") } },
        bounds = Bounds3D.from(listOf(active.bounds.minimum, active.bounds.maximum) +
            others.flatMap { listOf(it.mesh.bounds.minimum, it.mesh.bounds.maximum) }),
    )
}

internal data class SceneLayerResult(val layers: List<SceneLayer3D>?, val loading: Boolean = false)

@Composable
internal fun rememberSceneLayers(scene: PipeSceneRecipe?, result: FlangedOffsetAssemblyResult, engine: Fabrication3DEngine): SceneLayerResult {
    val otherRecipes = scene?.recipes?.mapIndexedNotNull { index, value ->
        if (index == scene.active) null else index to value
    }.orEmpty()
    val layerKey = otherRecipes to result
    val layers by produceState<Pair<Any, List<SceneLayer3D>?>?>(null, layerKey) {
        val builtLayers = if (otherRecipes.isEmpty()) emptyList() else withContext(Dispatchers.Default) {
            val profile = result.toAssemblyProfile3D().let { it.copy(rules = it.rules.copy(maxElbows = engine.limits.maxElbows)) }
            val built = otherRecipes.map { (index, encoded) ->
                val assembly = engine.chains.fromPlan(profile, decodeChainPlan(encoded).withElbowRadiiFitting(profile)).getOrNull()?.assembly
                val mesh = assembly?.let { engine.mesh.build(it, MeshQuality3D.DRAFT).getOrNull() }
                if (assembly != null && mesh != null) SceneLayer3D(index, assembly, mesh) else null
            }
            if (built.any { it == null }) null else built.filterNotNull()
        }
        value = layerKey to builtLayers
    }
    return if (otherRecipes.isEmpty()) SceneLayerResult(emptyList())
    else layers?.takeIf { it.first == layerKey }?.let { SceneLayerResult(it.second) }
        ?: SceneLayerResult(null, loading = true)
}

@Composable
internal fun ParametricAssembly3DCard(
    result: FlangedOffsetAssemblyResult,
    language: AppLanguage,
    engine: Fabrication3DEngine,
    jobKey: String = "temporary",
    initialChainRecipe: String = "",
    onChainRecipeChanged: (String) -> Unit = {},
    installerRequest: InstallerRouteRequest? = null,
    showAdvancedControls: Boolean = true,
    onInstallerAngle: ((Double) -> Unit)? = null,
) {
    fun t(ru: String, en: String, de: String, pl: String, fr: String, it: String) = when (language) {
        AppLanguage.RUSSIAN -> ru
        AppLanguage.ENGLISH -> en
        AppLanguage.GERMAN -> de
        AppLanguage.POLISH -> pl
        AppLanguage.FRENCH -> fr
        AppLanguage.ITALIAN -> it
    }
    var recipe by rememberSaveable(jobKey, installerRequest?.taskType?.name) { mutableStateOf(initialChainRecipe) }
    val scene = remember(recipe) { decodePipeScene(recipe) }
    fun save(next: String) { recipe = next; onChainRecipeChanged(next) }
    fun editableScene(): PipeSceneRecipe = scene ?: PipeSceneRecipe(0, listOf(
        recipe.takeIf { it.isNotBlank() } ?: encodeChainPlan(result.toChainPlan3D()),
    ))
    val layerResult = rememberSceneLayers(scene, result, engine)
    val layers = layerResult.layers
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            scene?.let { current ->
                itemsIndexed(current.recipes) { index, _ ->
                    FilterChip(selected = current.active == index,
                        onClick = { save(current.copy(active = index).encode()) },
                        modifier = Modifier.testTag("pipe-scene-run-$index"),
                        label = { Text(t("Трубопровод", "Pipeline", "Rohrleitung", "Rurociąg", "Conduite", "Tubazione") + " ${index + 1}") })
                }
            }
            if (scene == null) item {
                OutlinedButton(onClick = { save(editableScene().encode()) }, modifier = Modifier.testTag("pipe-scene-edit")) {
                    Text(t("Править пальцами", "Edit with fingers", "Mit den Fingern bearbeiten", "Edytuj palcami", "Modifier avec les doigts", "Modifica con le dita"))
                }
            }
            item {
                OutlinedButton(onClick = {
                    val current = editableScene()
                    val maxY = current.recipes.maxOf { decodeChainPlan(it).start.position.y }
                    val plan = ChainPlan3D(start = ChainStart3D(position = Vec3(0.0, maxY + 600.0, 0.0),
                        terminal = ChainTerminal3D.OPEN_END), steps = listOf(ChainStep3D.Pipe(1000.0)))
                    save(PipeSceneRecipe(current.recipes.size, current.recipes + encodeChainPlan(plan)).encode())
                }, modifier = Modifier.testTag("pipe-scene-add")) {
                    Text(t("+ Трубопровод", "+ Pipeline", "+ Rohrleitung", "+ Rurociąg", "+ Conduite", "+ Tubazione"))
                }
            }
        }
        if (scene != null) Text(t(
            "Выберите трубу и потяните за маркер длины. X / Y / Z двигают весь трубопровод. Кнопки видов показывают все трубопроводы.",
            "Select a pipe, then drag its length handle. X / Y / Z move the whole pipeline. View buttons fit all pipelines.",
            "Rohr auswählen und Längengriff ziehen. X / Y / Z verschieben die ganze Rohrleitung. Ansichtstasten zeigen alle Leitungen.",
            "Wybierz rurę i przeciągnij uchwyt długości. X / Y / Z przesuwają cały rurociąg. Przyciski widoku pokazują całość.",
            "Sélectionnez un tube, puis tirez sa poignée de longueur. X / Y / Z déplacent toute la conduite. Les boutons de vue montrent toutes les conduites.",
            "Seleziona un tubo e trascina la maniglia della lunghezza. X / Y / Z spostano l’intera tubazione. I pulsanti di vista mostrano tutte le tubazioni.",
        ))
        if (layerResult.loading) Text(t("Загрузка трубопроводов…", "Loading pipelines…", "Rohrleitungen werden geladen…", "Wczytywanie rurociągów…", "Chargement des conduites…", "Caricamento delle tubazioni…"))
        else if (layers == null) Text(t(
            "Не удалось показать трубопровод.", "A pipeline could not be rendered.",
            "Eine Rohrleitung konnte nicht dargestellt werden.", "Nie można wyświetlić rurociągu.",
            "Impossible d’afficher une conduite.", "Impossibile visualizzare una tubazione.",
        ))
        key(scene?.active ?: -1) {
            SingleAssembly3DCard(
                result, language, engine,
                jobKey = if (scene == null) jobKey else "$jobKey:run:${scene.active}",
                initialChainRecipe = scene?.let { it.recipes[it.active] } ?: recipe,
                onChainRecipeChanged = { next -> save(scene?.replaceActive(next)?.encode() ?: next) },
                installerRequest = if (scene == null) installerRequest else null,
                showAdvancedControls = if (scene == null) showAdvancedControls else true,
                onInstallerAngle = onInstallerAngle,
                sceneIndex = scene?.active,
                sceneReady = layers != null,
                sceneLayers = layers.orEmpty(),
                onSelectRun = { index -> scene?.let { save(it.copy(active = index).encode()) } },
            )
        }
    }
}

