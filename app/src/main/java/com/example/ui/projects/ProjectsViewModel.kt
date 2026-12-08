package com.example.ui.projects

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.CanvasPreset
import com.example.data.local.ProjectWithStats
import com.example.data.local.StudioRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProjectsViewModel(private val repository: StudioRepository) : ViewModel() {

  val projects: StateFlow<List<ProjectWithStats>> =
    repository
      .observeProjectsWithStats()
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList(),
      )

  fun createProject(
    title: String,
    fps: Int,
    preset: CanvasPreset,
    backgroundArgb: Long,
    onCreated: (String) -> Unit,
  ) {
    viewModelScope.launch {
      val id = repository.createProject(title, fps, preset, backgroundArgb)
      onCreated(id)
    }
  }

  fun deleteProject(projectId: String) {
    viewModelScope.launch { repository.deleteProject(projectId) }
  }

  companion object {
    fun provideFactory(repository: StudioRepository): ViewModelProvider.Factory = viewModelFactory {
      initializer { ProjectsViewModel(repository) }
    }
  }
}
