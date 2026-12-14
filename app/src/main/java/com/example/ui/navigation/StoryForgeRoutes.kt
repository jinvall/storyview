package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data object SettingsRoute

@Serializable
data class ProjectStoryRoute(val projectId: String)

@Serializable
data class ProjectStoryboardRoute(val projectId: String)

@Serializable
data class ProjectCastRoute(val projectId: String)

@Serializable
data class ProjectTimelineRoute(val projectId: String)

@Serializable
data class ProjectMediaRoute(val projectId: String)

@Serializable
data class ProjectExportRoute(val projectId: String)

@Serializable
data class FrameEditorRoute(val projectId: String, val frameId: String)

@Serializable
data class ProjectWalkthroughRoute(val projectId: String)
