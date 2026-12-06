package com.example.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.DevSphereChip
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.PrimaryActionButton
import com.example.ui.theme.DevSphereTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
  viewModel: OnboardingViewModel,
  onCompleted: () -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val colors = DevSphereTheme.colors

  val stepTitles = listOf(
    "What do you build?",
    "Your core technologies",
    "Experience level",
    "Topics you follow",
    "What brings you here?",
    "Developer identity",
    "Ready to launch",
  )

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground)
      .statusBarsPadding()
      .navigationBarsPadding()
      .imePadding(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier
        .widthIn(max = 600.dp)
        .fillMaxSize()
        .padding(horizontal = 20.dp),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (state.currentStepIndex > 0) {
          IconButton(
            onClick = viewModel::previousStep,
            modifier = Modifier.testTag("onboarding_back_button"),
          ) {
            Icon(
              imageVector = LucideIcons.ArrowLeft,
              contentDescription = "Previous step",
              tint = colors.colorTextPrimary,
            )
          }
        }
        Text(
          text = "Step ${state.currentStepIndex + 1} of 7",
          style = MaterialTheme.typography.labelLarge,
          color = colors.colorTextSecondary,
          modifier = Modifier.weight(1f),
        )
        if (state.currentStepIndex in 1..5) {
          TextButton(
            onClick = { viewModel.skipStep(onCompleted) },
            modifier = Modifier.testTag("onboarding_skip_button"),
          ) {
            Text("Skip", color = colors.colorAccent)
          }
        }
      }

      LinearProgressIndicator(
        progress = { (state.currentStepIndex + 1) / 7f },
        color = colors.colorAccent,
        trackColor = colors.colorSurfaceElevated,
        modifier = Modifier
          .fillMaxWidth()
          .height(6.dp)
          .clip(RoundedCornerShape(3.dp)),
      )

      Spacer(modifier = Modifier.height(20.dp))

      Text(
        text = stepTitles[state.currentStepIndex],
        style = MaterialTheme.typography.headlineMedium,
        color = colors.colorTextPrimary,
      )
      Spacer(modifier = Modifier.height(16.dp))

      if (!state.errorMessage.isNullOrBlank()) {
        Surface(
          color = colors.colorError.copy(alpha = 0.12f),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        ) {
          Text(
            text = state.errorMessage!!,
            style = MaterialTheme.typography.bodySmall,
            color = colors.colorError,
            modifier = Modifier.padding(12.dp),
          )
        }
      }

      Column(
        modifier = Modifier
          .weight(1f)
          .verticalScroll(rememberScrollState()),
      ) {
        when (state.currentStepIndex) {
          0 -> {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              state.specializationsCatalog.forEach { item ->
                DevSphereChip(
                  label = item.label,
                  selected = item.id in state.selectedSpecializations,
                  onClick = { viewModel.toggleSpecialization(item.id) },
                )
              }
            }
          }

          1 -> {
            OutlinedTextField(
              value = state.technologyQuery,
              onValueChange = viewModel::updateTechnologyQuery,
              placeholder = { Text("Filter technologies") },
              leadingIcon = { Icon(LucideIcons.Search, contentDescription = null) },
              singleLine = true,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              state.technologiesCatalog.forEach { tech ->
                DevSphereChip(
                  label = tech.label,
                  selected = tech.id in state.selectedTechnologies,
                  onClick = { viewModel.toggleTechnology(tech.id) },
                )
              }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
              OutlinedTextField(
                value = state.customTechnologyInput,
                onValueChange = viewModel::updateCustomTechnologyInput,
                placeholder = { Text("Add custom stack tag") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f),
              )
              Spacer(modifier = Modifier.width(8.dp))
              IconButton(onClick = viewModel::addCustomTechnology) {
                Icon(LucideIcons.Plus, contentDescription = "Add technology", tint = colors.colorAccent)
              }
            }
            if (state.customTechnologies.isNotEmpty()) {
              Spacer(modifier = Modifier.height(8.dp))
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                state.customTechnologies.forEach { tag ->
                  DevSphereChip(label = tag, selected = true)
                }
              }
            }
          }

          2 -> {
            Text(
              text = "Self-declared experience helps tailor project recommendations.",
              style = MaterialTheme.typography.bodySmall,
              color = colors.colorTextSecondary,
              modifier = Modifier.padding(bottom = 12.dp),
            )
            state.experienceCatalog.forEach { level ->
              DevSphereCard(
                onClick = { viewModel.setExperienceLevel(level.id) },
                modifier = Modifier.padding(bottom = 10.dp),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  RadioButton(
                    selected = state.experienceLevel == level.id,
                    onClick = { viewModel.setExperienceLevel(level.id) },
                    colors = RadioButtonDefaults.colors(selectedColor = colors.colorAccent),
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    text = level.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.colorTextPrimary,
                  )
                }
              }
            }
          }

          3 -> {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              state.interestsCatalog.forEach { item ->
                DevSphereChip(
                  label = item.label,
                  selected = item.id in state.selectedInterests,
                  onClick = { viewModel.toggleInterest(item.id) },
                )
              }
            }
          }

          4 -> {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              viewModel.goalOptions.forEach { (id, label) ->
                DevSphereChip(
                  label = label,
                  selected = id in state.selectedGoals,
                  onClick = { viewModel.toggleGoal(id) },
                )
              }
            }
          }

          5 -> {
            OutlinedTextField(
              value = state.bio,
              onValueChange = viewModel::updateBio,
              label = { Text("Short developer bio (${state.bio.length}/300)") },
              minLines = 3,
              maxLines = 4,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              OutlinedTextField(
                value = state.countryCode,
                onValueChange = viewModel::updateCountryCode,
                label = { Text("Country (e.g. ZM)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(0.4f),
              )
              OutlinedTextField(
                value = state.city,
                onValueChange = viewModel::updateCity,
                label = { Text("City") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(0.6f),
              )
            }
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
              value = state.githubUrl,
              onValueChange = viewModel::updateGithub,
              label = { Text("GitHub URL (optional)") },
              singleLine = true,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
              value = state.portfolioUrl,
              onValueChange = viewModel::updatePortfolio,
              label = { Text("Portfolio URL (optional)") },
              singleLine = true,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth(),
            )
          }

          6 -> {
            DevSphereCard {
              Column(modifier = Modifier.padding(18.dp)) {
                Text(
                  text = "Developer Identity Preview",
                  style = MaterialTheme.typography.titleMedium,
                  color = colors.colorTextPrimary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                  text = state.bio.ifBlank { "No bio added yet — you can update this anytime in Profile." },
                  style = MaterialTheme.typography.bodyMedium,
                  color = colors.colorTextSecondary,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                  text = "Experience: ${state.experienceLevel.replaceFirstChar { it.uppercase() }}",
                  style = MaterialTheme.typography.labelLarge,
                  color = colors.colorAccent,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                  text = "${state.selectedSpecializations.size} specializations · ${state.selectedTechnologies.size + state.customTechnologies.size} technologies · ${state.selectedInterests.size} interests",
                  style = MaterialTheme.typography.bodySmall,
                  color = colors.colorTextSecondary,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                  text = "Your DevSphere feed will adapt automatically as you follow builders, explore projects, and join communities.",
                  style = MaterialTheme.typography.bodySmall,
                  color = colors.colorTextTertiary,
                )
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(20.dp))
      }

      PrimaryActionButton(
        text = if (state.currentStepIndex == 6) "Launch DevSphere" else "Continue",
        loading = state.saving,
        onClick = { viewModel.saveAndNext(onCompleted) },
        modifier = Modifier
          .fillMaxWidth()
          .padding(vertical = 16.dp)
          .testTag("onboarding_continue_button"),
      )
    }
  }
}
