package com.example.cad.engine

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.cad.io.CadTemplatePreset
import com.example.cad.io.SampleDrawings
import com.example.cad.model.CadSourceFormat
import com.example.cad.model.CadUnits
import com.example.data.CadDatabase
import com.example.data.CadFileRepository
import com.example.data.CadImportOutcome
import com.example.data.RecentDrawingEntity
import com.example.data.UserPreferences
import com.example.data.UserPreferencesRepository
import com.example.data.WorkspaceViewMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val db = CadDatabase.getInstance(application)
    private val fileRepo = CadFileRepository(application, db.recentDrawingDao())
    private val prefsRepo = UserPreferencesRepository(application)

    val recentDrawings: StateFlow<List<RecentDrawingEntity>> = fileRepo.recentDrawings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    private val _pendingRecovery = MutableStateFlow<RecentDrawingEntity?>(null)
    val pendingRecovery: StateFlow<RecentDrawingEntity?> = _pendingRecovery.asStateFlow()

    private val _backupIds = MutableStateFlow<Set<String>>(emptySet())
    val backupIds: StateFlow<Set<String>> = _backupIds.asStateFlow()

    private val _importError = MutableStateFlow<Pair<String, String>?>(null)
    val importError: StateFlow<Pair<String, String>?> = _importError.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    init {
        viewModelScope.launch {
            runCatching { fileRepo.seedInitialSamplesIfEmpty() }
            refreshHomeDiagnostics()
        }
    }

    fun refreshRecoveryStatus() {
        viewModelScope.launch {
            refreshHomeDiagnostics()
        }
    }

    private suspend fun refreshHomeDiagnostics() {
        _pendingRecovery.value = runCatching { fileRepo.getPendingRecovery() }.getOrNull()
        _backupIds.value = runCatching { fileRepo.listBackupIds() }.getOrDefault(emptySet())
    }

    fun discardRecovery(id: String) {
        viewModelScope.launch {
            fileRepo.discardRecovery(id)
            _pendingRecovery.value = null
        }
    }

    fun createNewDrawing(
        name: String,
        projectGroup: String,
        units: CadUnits,
        sourceFormat: CadSourceFormat = CadSourceFormat.DWG,
        template: CadTemplatePreset = CadTemplatePreset.BLANK,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val doc = SampleDrawings.instantiateTemplate(
                    preset = template,
                    name = name.trim().ifEmpty { "Drawing_${System.currentTimeMillis() % 1000}" },
                    projectGroup = projectGroup.trim().ifEmpty { "Default Project" },
                    units = units,
                    sourceFormat = sourceFormat
                )
                val saved = fileRepo.saveDrawingInternal(doc, clearRecovery = true)
                refreshHomeDiagnostics()
                onCreated(saved.id)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun importFile(uri: Uri, onImported: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                when (val res = fileRepo.importFromUri(uri)) {
                    is CadImportOutcome.Success -> {
                        refreshHomeDiagnostics()
                        onImported(res.document.id)
                    }
                    is CadImportOutcome.Error -> _importError.value = res.title to res.message
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun duplicateDrawing(id: String) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val copy = fileRepo.duplicateDrawing(id)
                refreshHomeDiagnostics()
                _statusMessage.value = if (copy != null) {
                    "Duplicated as '${copy.name}'"
                } else {
                    "Could not duplicate drawing."
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun restoreBackup(id: String) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val restored = fileRepo.restoreFromBackup(id)
                refreshHomeDiagnostics()
                _statusMessage.value = if (restored != null) {
                    "Restored '${restored.name}' from .bak snapshot (${restored.entities.size} entities)"
                } else {
                    "No backup snapshot available for this drawing."
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun renameDrawing(id: String, newName: String) {
        viewModelScope.launch {
            if (newName.isNotBlank()) fileRepo.renameDrawing(id, newName)
        }
    }

    fun deleteDrawing(id: String) {
        viewModelScope.launch {
            fileRepo.deleteDrawing(id)
            refreshHomeDiagnostics()
        }
    }

    fun dismissImportError() {
        _importError.value = null
    }

    fun dismissStatusMessage() {
        _statusMessage.value = null
    }

    fun setWorkspaceViewMode(mode: WorkspaceViewMode) {
        viewModelScope.launch { prefsRepo.updateWorkspaceViewMode(mode) }
    }

    fun setComputerMode(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateComputerMode(enabled) }
    }
}
