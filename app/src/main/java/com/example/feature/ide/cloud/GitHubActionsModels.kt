package com.example.feature.ide.cloud

import java.io.File

data class GitHubAccountInfo(
  val login: String,
  val name: String?,
  val avatarUrl: String?,
  val scopes: String = "",
)

data class GitHubRepoItem(
  val id: Long,
  val fullName: String,
  val name: String,
  val defaultBranch: String,
  val privateRepo: Boolean,
  val updatedAt: String,
)

data class GitHubWorkflowItem(
  val id: Long,
  val name: String,
  val path: String,
  val state: String,
)

data class GitHubActionRun(
  val id: Long,
  val name: String,
  val workflowId: Long,
  val status: String, // queued | in_progress | completed
  val conclusion: String?, // success | failure | cancelled | skipped | null
  val headBranch: String,
  val event: String,
  val runNumber: Int,
  val htmlUrl: String,
  val createdAt: String,
  val updatedAt: String,
)

data class GitHubActionJob(
  val id: Long,
  val name: String,
  val status: String,
  val conclusion: String?,
  val stepsSummary: List<String> = emptyList(),
)

data class GitHubArtifactItem(
  val id: Long,
  val name: String,
  val sizeInBytes: Long,
  val expired: Boolean,
  val archiveDownloadUrl: String,
  val createdAt: String,
)

data class ExtractedBuildArtifact(
  val file: File,
  val fileName: String,
  val sizeBytes: Long,
  val sha256: String,
  val artifactType: String, // APK | AAB | BUNDLE
)
