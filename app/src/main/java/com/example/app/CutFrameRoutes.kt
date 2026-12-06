package com.example.app

import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data class MediaImportRoute(val projectId: String? = null)

@Serializable
data class EditorRoute(val projectId: String)

@Serializable
data class ExportRoute(val projectId: String)

@Serializable
data object SettingsRoute
