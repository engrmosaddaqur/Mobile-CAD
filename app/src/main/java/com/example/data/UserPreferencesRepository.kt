package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.cad.model.CadAngleFormat
import com.example.cad.model.CadGridStyle
import com.example.cad.model.CadUnitFormat
import com.example.cad.model.CadUnits
import com.example.cad.model.CanvasBackgroundTheme
import com.example.cad.model.WorkspaceCustomizationConfig
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cadPrefsDataStore by preferencesDataStore(name = "mobile_cad_prefs")

enum class WorkspaceViewMode(val label: String, val shortLabel: String) {
    MOBILE("Mobile Mode", "Mobile"),
    TABLET("Tablet Mode", "Tablet"),
    DESKTOP("Desktop Mode", "Desktop")
}

data class UserPreferences(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val canvasTheme: CanvasBackgroundTheme = CanvasBackgroundTheme.CAD_BLACK,
    val defaultUnits: CadUnits = CadUnits.MILLIMETERS,
    val unitFormat: CadUnitFormat = CadUnitFormat.DECIMAL,
    val angleFormat: CadAngleFormat = CadAngleFormat.DECIMAL_DEGREES,
    val decimalPrecision: Int = 2,
    val autoSaveEnabled: Boolean = true,
    val autoSaveIntervalSec: Int = 20,
    val gridSpacing: Double = 10.0,
    val gridStyle: CadGridStyle = CadGridStyle.LINES,
    val majorLineEvery: Int = 5,
    val snapAperturePx: Float = 24f,
    val polarIncrementDeg: Double = 45.0,
    val showCrosshairCoords: Boolean = true,
    val workspaceViewMode: WorkspaceViewMode = WorkspaceViewMode.MOBILE,
    val computerModeScale: Float = 0.62f,
    val customization: WorkspaceCustomizationConfig = WorkspaceCustomizationConfig()
) {
    val computerModeEnabled: Boolean
        get() = workspaceViewMode == WorkspaceViewMode.DESKTOP
}

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val CANVAS_THEME = stringPreferencesKey("canvas_theme")
        val DEFAULT_UNITS = stringPreferencesKey("default_units")
        val UNIT_FORMAT = stringPreferencesKey("unit_format")
        val ANGLE_FORMAT = stringPreferencesKey("angle_format")
        val PRECISION = intPreferencesKey("decimal_precision")
        val AUTOSAVE_ENABLED = booleanPreferencesKey("autosave_enabled")
        val AUTOSAVE_INTERVAL = intPreferencesKey("autosave_interval_sec")
        val GRID_SPACING = doublePreferencesKey("grid_spacing")
        val GRID_STYLE = stringPreferencesKey("grid_style")
        val MAJOR_LINE_EVERY = intPreferencesKey("major_line_every")
        val SNAP_APERTURE_PX = floatPreferencesKey("snap_aperture_px")
        val POLAR_INC = doublePreferencesKey("polar_increment_deg")
        val SHOW_COORDS = booleanPreferencesKey("show_crosshair_coords")
        val WORKSPACE_VIEW_MODE = stringPreferencesKey("workspace_view_mode")
        val COMPUTER_MODE = booleanPreferencesKey("computer_mode_enabled")
        val COMPUTER_MODE_SCALE = floatPreferencesKey("computer_mode_scale")
        val CUSTOMIZATION = stringPreferencesKey("workspace_customization_v1")
    }

    val preferencesFlow: Flow<UserPreferences> = context.cadPrefsDataStore.data.map { prefs ->
        val migratedViewMode = prefs[Keys.WORKSPACE_VIEW_MODE]?.let {
            runCatching { WorkspaceViewMode.valueOf(it) }.getOrNull()
        } ?: if (prefs[Keys.COMPUTER_MODE] == true) WorkspaceViewMode.DESKTOP else WorkspaceViewMode.MOBILE
        UserPreferences(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() } ?: AppThemeMode.DARK,
            canvasTheme = prefs[Keys.CANVAS_THEME]?.let { runCatching { CanvasBackgroundTheme.valueOf(it) }.getOrNull() } ?: CanvasBackgroundTheme.CAD_BLACK,
            defaultUnits = prefs[Keys.DEFAULT_UNITS]?.let { runCatching { CadUnits.valueOf(it) }.getOrNull() } ?: CadUnits.MILLIMETERS,
            unitFormat = prefs[Keys.UNIT_FORMAT]?.let { runCatching { CadUnitFormat.valueOf(it) }.getOrNull() } ?: CadUnitFormat.DECIMAL,
            angleFormat = prefs[Keys.ANGLE_FORMAT]?.let { runCatching { CadAngleFormat.valueOf(it) }.getOrNull() } ?: CadAngleFormat.DECIMAL_DEGREES,
            decimalPrecision = prefs[Keys.PRECISION] ?: 2,
            autoSaveEnabled = prefs[Keys.AUTOSAVE_ENABLED] ?: true,
            autoSaveIntervalSec = prefs[Keys.AUTOSAVE_INTERVAL] ?: 20,
            gridSpacing = prefs[Keys.GRID_SPACING] ?: 10.0,
            gridStyle = prefs[Keys.GRID_STYLE]?.let { runCatching { CadGridStyle.valueOf(it) }.getOrNull() } ?: CadGridStyle.LINES,
            majorLineEvery = prefs[Keys.MAJOR_LINE_EVERY] ?: 5,
            snapAperturePx = prefs[Keys.SNAP_APERTURE_PX] ?: 24f,
            polarIncrementDeg = prefs[Keys.POLAR_INC] ?: 45.0,
            showCrosshairCoords = prefs[Keys.SHOW_COORDS] ?: true,
            workspaceViewMode = migratedViewMode,
            computerModeScale = (prefs[Keys.COMPUTER_MODE_SCALE] ?: 0.62f).coerceIn(0.50f, 1.0f),
            customization = WorkspaceCustomizationConfig.decode(prefs[Keys.CUSTOMIZATION])
        )
    }

    suspend fun updateThemeMode(mode: AppThemeMode) {
        context.cadPrefsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun updateCanvasTheme(theme: CanvasBackgroundTheme) {
        context.cadPrefsDataStore.edit { it[Keys.CANVAS_THEME] = theme.name }
    }

    suspend fun updateDefaultUnits(units: CadUnits) {
        context.cadPrefsDataStore.edit { it[Keys.DEFAULT_UNITS] = units.name }
    }

    suspend fun updateUnitFormat(format: CadUnitFormat) {
        context.cadPrefsDataStore.edit { it[Keys.UNIT_FORMAT] = format.name }
    }

    suspend fun updateAngleFormat(format: CadAngleFormat) {
        context.cadPrefsDataStore.edit { it[Keys.ANGLE_FORMAT] = format.name }
    }

    suspend fun updateDecimalPrecision(precision: Int) {
        context.cadPrefsDataStore.edit { it[Keys.PRECISION] = precision.coerceIn(0, 4) }
    }

    suspend fun updateAutoSave(enabled: Boolean, intervalSec: Int) {
        context.cadPrefsDataStore.edit {
            it[Keys.AUTOSAVE_ENABLED] = enabled
            it[Keys.AUTOSAVE_INTERVAL] = intervalSec.coerceIn(5, 120)
        }
    }

    suspend fun updateGridSpacing(spacing: Double) {
        context.cadPrefsDataStore.edit { it[Keys.GRID_SPACING] = spacing.coerceIn(0.5, 500.0) }
    }

    suspend fun updateGridStyle(style: CadGridStyle) {
        context.cadPrefsDataStore.edit { it[Keys.GRID_STYLE] = style.name }
    }

    suspend fun updateMajorLineEvery(every: Int) {
        context.cadPrefsDataStore.edit { it[Keys.MAJOR_LINE_EVERY] = every.coerceIn(2, 20) }
    }

    suspend fun updateSnapAperturePx(aperturePx: Float) {
        context.cadPrefsDataStore.edit { it[Keys.SNAP_APERTURE_PX] = aperturePx.coerceIn(10f, 60f) }
    }

    suspend fun updatePolarIncrement(deg: Double) {
        context.cadPrefsDataStore.edit { it[Keys.POLAR_INC] = deg }
    }

    suspend fun updateCustomization(config: WorkspaceCustomizationConfig) {
        context.cadPrefsDataStore.edit { it[Keys.CUSTOMIZATION] = config.encode() }
    }

    suspend fun updateWorkspaceViewMode(mode: WorkspaceViewMode) {
        context.cadPrefsDataStore.edit {
            it[Keys.WORKSPACE_VIEW_MODE] = mode.name
            it[Keys.COMPUTER_MODE] = mode == WorkspaceViewMode.DESKTOP
        }
    }

    suspend fun updateComputerMode(enabled: Boolean) {
        updateWorkspaceViewMode(if (enabled) WorkspaceViewMode.DESKTOP else WorkspaceViewMode.MOBILE)
    }

    suspend fun updateComputerModeScale(scale: Float) {
        context.cadPrefsDataStore.edit { it[Keys.COMPUTER_MODE_SCALE] = scale.coerceIn(0.50f, 1.0f) }
    }
}
